package com.auth.nagarsetu.ai;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

/**
 * Offline roadside garbage object detector powered by MIRA-AI EXP-019 (YOLO11n INT8 LiteRT).
 * Input:  [1, 3, 640, 640] float32 (NCHW, RGB normalized [0, 1], 114-padded letterbox).
 * Output: [1, 9, 8400] float32 (cx, cy, w, h + 5 class scores: Glass, Metal, Paper, Plastic, Trash).
 */
public class OfflineGarbageDetector {

    public static final String TAG = "NagarSetuGarbageAI";
    public static final String MODEL_ASSET_NAME = "mira_exp019_int8_640.tflite";
    public static final String MODEL_NAME = "mira_exp019_int8_640";
    public static final int INPUT_SIZE = 640;

    private static final String[] CLASSES = {"Glass", "Metal", "Paper", "Plastic", "Trash"};
    private static final float CONF_THRESHOLD = 0.45f;
    private static final float NMS_IOU_THRESHOLD = 0.45f;
    private static final int NUM_ANCHORS = 8400;
    private static final int NUM_CHANNELS = 9;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    @Nullable
    private Interpreter interpreter;

    public static final class Detection {
        private final String label;
        private final float confidence;
        private final float left;
        private final float top;
        private final float right;
        private final float bottom;

        public Detection(@NonNull String label, float confidence,
                         float left, float top, float right, float bottom) {
            this.label = label;
            this.confidence = confidence;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        @NonNull
        public String getLabel() {
            return label;
        }

        public float getConfidence() {
            return confidence;
        }

        public float getLeft() {
            return left;
        }

        public float getTop() {
            return top;
        }

        public float getRight() {
            return right;
        }

        public float getBottom() {
            return bottom;
        }
    }

    public static final class DetectionResult {
        private final List<Detection> detections;
        private final boolean garbageDetected;
        private final String topLabel;
        private final float topConfidence;
        private final long preprocessTimeMs;
        private final long inferenceTimeMs;
        private final long totalTimeMs;

        public DetectionResult(@NonNull List<Detection> detections,
                               long preprocessTimeMs,
                               long inferenceTimeMs,
                               long totalTimeMs) {
            this.detections = Collections.unmodifiableList(detections);
            this.garbageDetected = !detections.isEmpty();
            this.topLabel = detections.isEmpty() ? "" : detections.get(0).getLabel();
            this.topConfidence = detections.isEmpty() ? 0f : detections.get(0).getConfidence();
            this.preprocessTimeMs = preprocessTimeMs;
            this.inferenceTimeMs = inferenceTimeMs;
            this.totalTimeMs = totalTimeMs;
        }

        @NonNull
        public List<Detection> getDetections() {
            return detections;
        }

        public boolean isGarbageDetected() {
            return garbageDetected;
        }

        @NonNull
        public String getTopLabel() {
            return topLabel;
        }

        public float getTopConfidence() {
            return topConfidence;
        }

        public long getPreprocessTimeMs() {
            return preprocessTimeMs;
        }

        public long getInferenceTimeMs() {
            return inferenceTimeMs;
        }

        public long getTotalTimeMs() {
            return totalTimeMs;
        }
    }

    public interface DetectionCallback {
        void onSuccess(@NonNull DetectionResult result);

        void onError(@NonNull String errorMessage);
    }

    public OfflineGarbageDetector(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    public void detectAsync(@NonNull Uri imageUri,
                            @NonNull ExecutorService executor,
                            @NonNull DetectionCallback callback) {
        executor.execute(() -> {
            try {
                DetectionResult result = detectSync(imageUri);
                mainHandler.post(() -> callback.onSuccess(result));
            } catch (Exception e) {
                Log.e(TAG, "Offline garbage detection failed", e);
                String msg = e.getLocalizedMessage() != null
                        ? e.getLocalizedMessage()
                        : "Offline garbage detection failed.";
                mainHandler.post(() -> callback.onError(msg));
            }
        });
    }

    @NonNull
    public DetectionResult detectSync(@NonNull Uri imageUri) throws IOException {
        long totalStart = SystemClock.elapsedRealtime();
        Interpreter tflite = getOrCreateInterpreter();

        long prepStart = SystemClock.elapsedRealtime();
        Bitmap letterboxed = decodeAndLetterbox(imageUri);
        if (letterboxed == null) {
            throw new IOException("Could not decode image for offline garbage detection.");
        }
        ByteBuffer inputBuffer = bitmapToNchwFloatBuffer(letterboxed);
        letterboxed.recycle();
        long preprocessMs = SystemClock.elapsedRealtime() - prepStart;

        float[][][] output = new float[1][NUM_CHANNELS][NUM_ANCHORS];
        long inferStart = SystemClock.elapsedRealtime();
        synchronized (lock) {
            tflite.run(inputBuffer, output);
        }
        long inferenceMs = SystemClock.elapsedRealtime() - inferStart;

        List<Detection> detections = decodeYoloOutput(output[0]);
        long totalMs = SystemClock.elapsedRealtime() - totalStart;

        Log.d(TAG, String.format(
                Locale.US,
                "Garbage TFLite: count=%d top=%s(%.3f) prep=%d ms infer=%d ms total=%d ms",
                detections.size(),
                detections.isEmpty() ? "none" : detections.get(0).getLabel(),
                detections.isEmpty() ? 0f : detections.get(0).getConfidence(),
                preprocessMs,
                inferenceMs,
                totalMs
        ));

        return new DetectionResult(detections, preprocessMs, inferenceMs, totalMs);
    }

    @NonNull
    private Interpreter getOrCreateInterpreter() throws IOException {
        synchronized (lock) {
            if (interpreter == null) {
                MappedByteBuffer modelBuffer = loadModelFile();
                Interpreter.Options options = new Interpreter.Options();
                options.setNumThreads(4);
                interpreter = new Interpreter(modelBuffer, options);
                Log.d(TAG, "Initialized TFLite Interpreter for " + MODEL_ASSET_NAME);
            }
            return interpreter;
        }
    }

    @NonNull
    private MappedByteBuffer loadModelFile() throws IOException {
        try (AssetFileDescriptor afd = appContext.getAssets().openFd(MODEL_ASSET_NAME);
             FileInputStream fis = new FileInputStream(afd.getFileDescriptor())) {
            FileChannel fileChannel = fis.getChannel();
            return fileChannel.map(
                    FileChannel.MapMode.READ_ONLY,
                    afd.getStartOffset(),
                    afd.getDeclaredLength()
            );
        }
    }

    @Nullable
    private Bitmap decodeAndLetterbox(@NonNull Uri uri) {
        Bitmap decoded = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = appContext.getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }

            int sampleSize = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / (sampleSize * 2) >= INPUT_SIZE) {
                sampleSize *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream is = appContext.getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) {
                return null;
            }

            int rotation = readExifRotation(uri);
            if (rotation != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(rotation);
                Bitmap rotated = Bitmap.createBitmap(
                        decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), matrix, true
                );
                if (rotated != decoded) {
                    decoded.recycle();
                }
                decoded = rotated;
            }

            int w = decoded.getWidth();
            int h = decoded.getHeight();
            float scale = Math.min((float) INPUT_SIZE / w, (float) INPUT_SIZE / h);
            int nw = Math.max(1, Math.round(w * scale));
            int nh = Math.max(1, Math.round(h * scale));
            Bitmap resized = Bitmap.createScaledBitmap(decoded, nw, nh, true);
            if (resized != decoded) {
                decoded.recycle();
            }
            decoded = resized;

            Bitmap canvasBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(canvasBitmap);
            canvas.drawColor(Color.rgb(114, 114, 114));
            int padX = (INPUT_SIZE - nw) / 2;
            int padY = (INPUT_SIZE - nh) / 2;
            canvas.drawBitmap(decoded, padX, padY, null);
            decoded.recycle();
            decoded = null;
            return canvasBitmap;
        } catch (Exception e) {
            Log.e(TAG, "Failed to decode/letterbox bitmap", e);
            return null;
        } finally {
            if (decoded != null && !decoded.isRecycled()) {
                decoded.recycle();
            }
        }
    }

    private int readExifRotation(@NonNull Uri uri) {
        try (InputStream is = appContext.getContentResolver().openInputStream(uri)) {
            if (is == null) {
                return 0;
            }
            ExifInterface exif = new ExifInterface(is);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception ignored) {
            return 0;
        }
    }

    /**
     * Converts a 640x640 Bitmap into NCHW float32 ByteBuffer [1, 3, 640, 640] normalized to [0, 1].
     */
    @NonNull
    private ByteBuffer bitmapToNchwFloatBuffer(@NonNull Bitmap bitmap) {
        int planeSize = INPUT_SIZE * INPUT_SIZE;
        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * 3 * planeSize);
        buffer.order(ByteOrder.nativeOrder());

        int[] pixels = new int[planeSize];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        float[] nchw = new float[3 * planeSize];
        for (int i = 0; i < planeSize; i++) {
            int p = pixels[i];
            nchw[i] = ((p >> 16) & 0xFF) / 255.0f;
            nchw[planeSize + i] = ((p >> 8) & 0xFF) / 255.0f;
            nchw[2 * planeSize + i] = (p & 0xFF) / 255.0f;
        }
        buffer.asFloatBuffer().put(nchw);
        buffer.rewind();
        return buffer;
    }

    @NonNull
    private List<Detection> decodeYoloOutput(@NonNull float[][] channels) {
        List<List<Detection>> perClass = new ArrayList<>(CLASSES.length);
        for (int c = 0; c < CLASSES.length; c++) {
            perClass.add(new ArrayList<>());
        }

        for (int a = 0; a < NUM_ANCHORS; a++) {
            int bestCls = -1;
            float bestScore = CONF_THRESHOLD;
            for (int c = 0; c < CLASSES.length; c++) {
                float score = channels[4 + c][a];
                if (score >= bestScore) {
                    bestScore = score;
                    bestCls = c;
                }
            }
            if (bestCls >= 0) {
                float cx = channels[0][a];
                float cy = channels[1][a];
                float bw = channels[2][a];
                float bh = channels[3][a];
                perClass.get(bestCls).add(new Detection(
                        CLASSES[bestCls],
                        bestScore,
                        cx - bw / 2f,
                        cy - bh / 2f,
                        cx + bw / 2f,
                        cy + bh / 2f
                ));
            }
        }

        List<Detection> kept = new ArrayList<>();
        for (int c = 0; c < CLASSES.length; c++) {
            kept.addAll(applyNms(perClass.get(c)));
        }
        kept.sort((a, b) -> Float.compare(b.getConfidence(), a.getConfidence()));
        return kept;
    }

    @NonNull
    private List<Detection> applyNms(@NonNull List<Detection> candidates) {
        if (candidates.isEmpty()) {
            return candidates;
        }
        candidates.sort((a, b) -> Float.compare(b.getConfidence(), a.getConfidence()));
        List<Detection> result = new ArrayList<>();
        boolean[] suppressed = new boolean[candidates.size()];

        for (int i = 0; i < candidates.size(); i++) {
            if (suppressed[i]) {
                continue;
            }
            Detection a = candidates.get(i);
            result.add(a);
            for (int j = i + 1; j < candidates.size(); j++) {
                if (!suppressed[j] && computeIoU(a, candidates.get(j)) > NMS_IOU_THRESHOLD) {
                    suppressed[j] = true;
                }
            }
        }
        return result;
    }

    private float computeIoU(@NonNull Detection a, @NonNull Detection b) {
        float x1 = Math.max(a.getLeft(), b.getLeft());
        float y1 = Math.max(a.getTop(), b.getTop());
        float x2 = Math.min(a.getRight(), b.getRight());
        float y2 = Math.min(a.getBottom(), b.getBottom());
        float inter = Math.max(0f, x2 - x1) * Math.max(0f, y2 - y1);
        if (inter <= 0f) {
            return 0f;
        }
        float areaA = Math.max(0f, a.getRight() - a.getLeft()) * Math.max(0f, a.getBottom() - a.getTop());
        float areaB = Math.max(0f, b.getRight() - b.getLeft()) * Math.max(0f, b.getBottom() - b.getTop());
        float union = areaA + areaB - inter;
        return union > 0f ? inter / union : 0f;
    }

    public void close() {
        synchronized (lock) {
            if (interpreter != null) {
                interpreter.close();
                interpreter = null;
            }
        }
    }
}

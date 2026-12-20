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
 * Offline traffic sign condition detector exported from Erpix3lt/traffic-sign-detection (YOLO26n).
 * Input:  [1, 640, 640, 3] float32 (NHWC, RGB normalized [0, 1], 114-padded letterbox).
 * Output: [1, 7, 8400] float32 (cx, cy, w, h + 3 class scores: Bad, Good, Moderate).
 * Only "Bad" and "Moderate" detections represent damaged/deteriorated signboards.
 */
public class OfflineTrafficSignConditionDetector {

    public static final String TAG = "NagarSetuTrafficSignAI";
    public static final String MODEL_ASSET_NAME = "traffic_sign_condition.tflite";
    public static final String MODEL_NAME = "traffic_sign_condition_yolo26n";
    public static final int INPUT_SIZE = 640;

    private static final String[] CLASSES = {"Bad", "Good", "Moderate"};
    private static final float CONF_THRESHOLD = 0.35f;
    private static final float NMS_IOU_THRESHOLD = 0.45f;
    private static final int NUM_ANCHORS = 8400;
    private static final int NUM_CHANNELS = 7;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    @Nullable
    private Interpreter interpreter;

    public static final class SignDetection {
        private final String condition;
        private final float confidence;
        private final float left;
        private final float top;
        private final float right;
        private final float bottom;

        public SignDetection(@NonNull String condition, float confidence,
                             float left, float top, float right, float bottom) {
            this.condition = condition;
            this.confidence = confidence;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        @NonNull
        public String getCondition() {
            return condition;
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

        public boolean isDamagedOrDeteriorated() {
            return "Bad".equalsIgnoreCase(condition) || "Moderate".equalsIgnoreCase(condition);
        }
    }

    public static final class DetectionResult {
        private final List<SignDetection> detections;
        private final boolean damagedSignDetected;
        private final boolean goodSignOnly;
        private final String topCondition;
        private final float topConfidence;
        private final long preprocessTimeMs;
        private final long inferenceTimeMs;
        private final long totalTimeMs;

        public DetectionResult(@NonNull List<SignDetection> detections,
                               long preprocessTimeMs,
                               long inferenceTimeMs,
                               long totalTimeMs) {
            this.detections = Collections.unmodifiableList(detections);
            SignDetection topDamaged = null;
            for (SignDetection d : detections) {
                if (d.isDamagedOrDeteriorated()) {
                    topDamaged = d;
                    break;
                }
            }
            this.damagedSignDetected = topDamaged != null;
            this.goodSignOnly = !detections.isEmpty() && topDamaged == null;
            if (topDamaged != null) {
                this.topCondition = topDamaged.getCondition();
                this.topConfidence = topDamaged.getConfidence();
            } else if (!detections.isEmpty()) {
                this.topCondition = detections.get(0).getCondition();
                this.topConfidence = detections.get(0).getConfidence();
            } else {
                this.topCondition = "";
                this.topConfidence = 0f;
            }
            this.preprocessTimeMs = preprocessTimeMs;
            this.inferenceTimeMs = inferenceTimeMs;
            this.totalTimeMs = totalTimeMs;
        }

        @NonNull
        public List<SignDetection> getDetections() {
            return detections;
        }

        public boolean isDamagedSignDetected() {
            return damagedSignDetected;
        }

        public boolean isGoodSignOnly() {
            return goodSignOnly;
        }

        @NonNull
        public String getTopCondition() {
            return topCondition;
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

    public OfflineTrafficSignConditionDetector(@NonNull Context context) {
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
                Log.e(TAG, "Offline traffic sign detection failed", e);
                String msg = e.getLocalizedMessage() != null
                        ? e.getLocalizedMessage()
                        : "Offline traffic sign detection failed.";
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
            throw new IOException("Could not decode image for offline traffic sign detection.");
        }
        ByteBuffer inputBuffer = bitmapToNhwcFloatBuffer(letterboxed);
        letterboxed.recycle();
        long preprocessMs = SystemClock.elapsedRealtime() - prepStart;

        float[][][] output = new float[1][NUM_CHANNELS][NUM_ANCHORS];
        long inferStart = SystemClock.elapsedRealtime();
        synchronized (lock) {
            tflite.run(inputBuffer, output);
        }
        long inferenceMs = SystemClock.elapsedRealtime() - inferStart;

        List<SignDetection> detections = decodeYoloOutput(output[0]);
        long totalMs = SystemClock.elapsedRealtime() - totalStart;

        Log.d(TAG, String.format(
                Locale.US,
                "TrafficSign TFLite: count=%d damaged=%s top=%s(%.3f) prep=%d ms infer=%d ms total=%d ms",
                detections.size(),
                !detections.isEmpty() && detections.get(0).isDamagedOrDeteriorated(),
                detections.isEmpty() ? "none" : detections.get(0).getCondition(),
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
     * Converts a 640x640 Bitmap into NHWC float32 ByteBuffer [1, 640, 640, 3] normalized to [0, 1].
     */
    @NonNull
    private ByteBuffer bitmapToNhwcFloatBuffer(@NonNull Bitmap bitmap) {
        int pixelCount = INPUT_SIZE * INPUT_SIZE;
        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * pixelCount * 3);
        buffer.order(ByteOrder.nativeOrder());

        int[] pixels = new int[pixelCount];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        float[] nhwc = new float[pixelCount * 3];
        for (int i = 0; i < pixelCount; i++) {
            int p = pixels[i];
            int base = i * 3;
            nhwc[base] = ((p >> 16) & 0xFF) / 255.0f;
            nhwc[base + 1] = ((p >> 8) & 0xFF) / 255.0f;
            nhwc[base + 2] = (p & 0xFF) / 255.0f;
        }
        buffer.asFloatBuffer().put(nhwc);
        buffer.rewind();
        return buffer;
    }

    @NonNull
    private List<SignDetection> decodeYoloOutput(@NonNull float[][] channels) {
        List<List<SignDetection>> perClass = new ArrayList<>(CLASSES.length);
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
                perClass.get(bestCls).add(new SignDetection(
                        CLASSES[bestCls],
                        bestScore,
                        cx - bw / 2f,
                        cy - bh / 2f,
                        cx + bw / 2f,
                        cy + bh / 2f
                ));
            }
        }

        List<SignDetection> kept = new ArrayList<>();
        for (int c = 0; c < CLASSES.length; c++) {
            kept.addAll(applyNms(perClass.get(c)));
        }
        kept.sort((a, b) -> Float.compare(b.getConfidence(), a.getConfidence()));
        return kept;
    }

    @NonNull
    private List<SignDetection> applyNms(@NonNull List<SignDetection> candidates) {
        if (candidates.isEmpty()) {
            return candidates;
        }
        candidates.sort((a, b) -> Float.compare(b.getConfidence(), a.getConfidence()));
        List<SignDetection> result = new ArrayList<>();
        boolean[] suppressed = new boolean[candidates.size()];

        for (int i = 0; i < candidates.size(); i++) {
            if (suppressed[i]) {
                continue;
            }
            SignDetection a = candidates.get(i);
            result.add(a);
            for (int j = i + 1; j < candidates.size(); j++) {
                if (!suppressed[j] && computeIoU(a, candidates.get(j)) > NMS_IOU_THRESHOLD) {
                    suppressed[j] = true;
                }
            }
        }
        return result;
    }

    private float computeIoU(@NonNull SignDetection a, @NonNull SignDetection b) {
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

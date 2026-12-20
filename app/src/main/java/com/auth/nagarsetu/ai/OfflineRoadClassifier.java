package com.auth.nagarsetu.ai;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import android.media.ExifInterface;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.concurrent.ExecutorService;

/**
 * Phase 1 offline road-damage image classifier powered by TensorFlow Lite.
 * Converted from persuasivepost/roadpulse-pothole-classifier (MobileNetV3-Small, MIT License).
 * Supports binary classification only: "normal" vs "pothole".
 */
public class OfflineRoadClassifier {

    public static final String TAG = "NagarSetuOfflineAI";
    public static final String MODEL_ASSET_NAME = "road_classifier.tflite";
    public static final String MODEL_NAME = "roadpulse-pothole-classifier-tflite";
    public static final int INPUT_SIZE = 224;

    private static final float[] IMAGENET_MEAN = {0.485f, 0.456f, 0.406f};
    private static final float IMAGENET_STD = 0.226f;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    @Nullable
    private Interpreter interpreter;

    public static class ClassificationResult {
        private final String label;
        private final float normalProbability;
        private final float potholeProbability;
        private final float confidence;
        private final boolean pothole;
        private final long inferenceTimeMs;
        private final long totalTimeMs;

        public ClassificationResult(
                @NonNull String label,
                float normalProbability,
                float potholeProbability,
                long inferenceTimeMs,
                long totalTimeMs
        ) {
            this.label = label;
            this.normalProbability = normalProbability;
            this.potholeProbability = potholeProbability;
            this.pothole = "pothole".equals(label);
            this.confidence = Math.max(normalProbability, potholeProbability);
            this.inferenceTimeMs = inferenceTimeMs;
            this.totalTimeMs = totalTimeMs;
        }

        @NonNull
        public String getLabel() {
            return label;
        }

        public float getNormalProbability() {
            return normalProbability;
        }

        public float getPotholeProbability() {
            return potholeProbability;
        }

        public float getConfidence() {
            return confidence;
        }

        public boolean isPothole() {
            return pothole;
        }

        public long getInferenceTimeMs() {
            return inferenceTimeMs;
        }

        public long getTotalTimeMs() {
            return totalTimeMs;
        }
    }

    public interface ClassificationCallback {
        void onSuccess(@NonNull ClassificationResult result);

        void onError(@NonNull String errorMessage);
    }

    public OfflineRoadClassifier(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    public void classifyImageAsync(
            @NonNull Uri imageUri,
            @NonNull ExecutorService executor,
            @NonNull ClassificationCallback callback
    ) {
        executor.execute(() -> {
            long totalStartMs = SystemClock.elapsedRealtime();
            try {
                Interpreter tflite = getOrCreateInterpreter();
                Bitmap bitmap = decodeAndNormalizeBitmap(imageUri);
                if (bitmap == null) {
                    postError(callback, "Could not decode the selected image for offline classification.");
                    return;
                }

                ByteBuffer inputBuffer = bitmapToNormalizedBuffer(bitmap);
                bitmap.recycle();

                float[][] outputProbs = new float[1][2];
                long inferStartMs = SystemClock.elapsedRealtime();
                synchronized (lock) {
                    tflite.run(inputBuffer, outputProbs);
                }
                long inferEndMs = SystemClock.elapsedRealtime();
                long totalEndMs = SystemClock.elapsedRealtime();

                float normalProb = outputProbs[0][0];
                float potholeProb = outputProbs[0][1];
                String label = potholeProb >= normalProb ? "pothole" : "normal";
                long inferDuration = inferEndMs - inferStartMs;
                long totalDuration = totalEndMs - totalStartMs;

                Log.d(TAG, "Offline TFLite label=" + label
                        + " normal=" + normalProb
                        + " pothole=" + potholeProb
                        + " inferMs=" + inferDuration
                        + " totalMs=" + totalDuration);

                ClassificationResult result = new ClassificationResult(
                        label,
                        normalProb,
                        potholeProb,
                        inferDuration,
                        totalDuration
                );
                mainHandler.post(() -> callback.onSuccess(result));
            } catch (Exception e) {
                Log.e(TAG, "Offline classification failed", e);
                String msg = e.getLocalizedMessage() != null
                        ? e.getLocalizedMessage()
                        : "Offline TFLite classification failed.";
                postError(callback, msg);
            }
        });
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
    private Bitmap decodeAndNormalizeBitmap(@NonNull Uri uri) {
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
            int minDim = Math.min(bounds.outWidth, bounds.outHeight);
            while (minDim / (sampleSize * 2) >= INPUT_SIZE) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;

            Bitmap decoded;
            try (InputStream is = appContext.getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(is, null, decodeOpts);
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

            if (decoded.getWidth() != INPUT_SIZE || decoded.getHeight() != INPUT_SIZE) {
                Bitmap resized = Bitmap.createScaledBitmap(decoded, INPUT_SIZE, INPUT_SIZE, true);
                if (resized != decoded) {
                    decoded.recycle();
                }
                decoded = resized;
            }

            return decoded;
        } catch (Exception e) {
            Log.e(TAG, "Failed to decode bitmap for offline classifier", e);
            return null;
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

    @NonNull
    private ByteBuffer bitmapToNormalizedBuffer(@NonNull Bitmap bitmap) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3);
        buffer.order(ByteOrder.nativeOrder());

        int[] pixels = new int[INPUT_SIZE * INPUT_SIZE];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        for (int pixel : pixels) {
            float r = ((pixel >> 16) & 0xFF) / 255.0f;
            float g = ((pixel >> 8) & 0xFF) / 255.0f;
            float b = (pixel & 0xFF) / 255.0f;

            buffer.putFloat((r - IMAGENET_MEAN[0]) / IMAGENET_STD);
            buffer.putFloat((g - IMAGENET_MEAN[1]) / IMAGENET_STD);
            buffer.putFloat((b - IMAGENET_MEAN[2]) / IMAGENET_STD);
        }
        buffer.rewind();
        return buffer;
    }

    private void postError(@NonNull ClassificationCallback callback, @NonNull String message) {
        mainHandler.post(() -> callback.onError(message));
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

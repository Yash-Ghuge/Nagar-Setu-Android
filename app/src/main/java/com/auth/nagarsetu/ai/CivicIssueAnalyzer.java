package com.auth.nagarsetu.ai;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.type.ThinkingConfig;
import com.google.firebase.ai.type.ThinkingLevel;
import com.google.firebase.appcheck.FirebaseAppCheck;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Optional online civic-issue verifier using Firebase AI Logic (Gemini Developer API).
 * Optimized for low latency with gemini-3.5-flash-lite, MINIMAL thinking, 512px JPEG input,
 * compact JSON output, detailed timing logs, and a 15-second timeout.
 */
public class CivicIssueAnalyzer {

    public static final String MODEL_NAME = "gemini-3.5-flash-lite";
    private static final String TAG = "NagarSetuAI";
    private static final int MAX_ANALYSIS_DIMENSION = 512;
    private static final int JPEG_QUALITY = 80;
    private static final int MAX_OUTPUT_TOKENS = 150;
    private static final long REQUEST_TIMEOUT_MS = 15_000L;

    private static final String ANALYSIS_PROMPT =
            "Inspect this image for civic/road issues (potholes, cracks, damaged road, "
            + "waterlogging, broken manhole, road sign, fallen tree, streetlight, drainage, garbage). "
            + "If unclear or unrelated, return issue_detected=false. "
            + "Return compact valid JSON only with these exact keys:\n"
            + "{\"issue_detected\":boolean,\"issue_type\":string,"
            + "\"suggested_category\":\"Potholes|Damaged Roads|Waterlogging|Broken Streetlights|Drainage|Garbage\","
            + "\"description\":\"<=12 words\",\"recommended_department\":string}";

    /**
     * Validated structured output from Gemini civic issue verification.
     */
    public static final class AnalysisResult {
        private final boolean issueDetected;
        private final String issueType;
        private final String suggestedCategory;
        private final String description;
        private final String recommendedDepartment;

        public AnalysisResult(boolean issueDetected,
                              @NonNull String issueType,
                              @NonNull String suggestedCategory,
                              @NonNull String description,
                              @NonNull String recommendedDepartment) {
            this.issueDetected = issueDetected;
            this.issueType = issueType;
            this.suggestedCategory = suggestedCategory;
            this.description = description;
            this.recommendedDepartment = recommendedDepartment;
        }

        public boolean isIssueDetected() {
            return issueDetected;
        }

        @NonNull
        public String getIssueType() {
            return issueType;
        }

        @NonNull
        public String getSuggestedCategory() {
            return suggestedCategory;
        }

        @NonNull
        public String getDescription() {
            return description;
        }

        @NonNull
        public String getRecommendedDepartment() {
            return recommendedDepartment;
        }
    }

    /**
     * Callback delivering AI verification results on the Android main thread.
     */
    public interface AnalysisCallback {
        void onSuccess(@NonNull AnalysisResult result);

        void onError(@NonNull String errorMessage);
    }

    private static volatile GenerativeModelFutures sharedModelFutures;
    private static final Object MODEL_LOCK = new Object();

    private final GenerativeModelFutures modelFutures;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile String inFlightUriKey = null;

    public CivicIssueAnalyzer() {
        this.modelFutures = getOrCreateModelFutures();
    }

    @NonNull
    private static GenerativeModelFutures getOrCreateModelFutures() {
        GenerativeModelFutures existing = sharedModelFutures;
        if (existing != null) {
            return existing;
        }
        synchronized (MODEL_LOCK) {
            if (sharedModelFutures == null) {
                ThinkingConfig thinkingConfig = new ThinkingConfig.Builder()
                        .setThinkingLevel(ThinkingLevel.MINIMAL)
                        .build();

                GenerationConfig config = new GenerationConfig.Builder()
                        .setResponseMimeType("application/json")
                        .setMaxOutputTokens(MAX_OUTPUT_TOKENS)
                        .setThinkingConfig(thinkingConfig)
                        .build();

                GenerativeModel model = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                        .generativeModel(MODEL_NAME, config);
                sharedModelFutures = GenerativeModelFutures.from(model);
            }
            return sharedModelFutures;
        }
    }

    /**
     * Decodes, resizes (max 512px), compresses to JPEG, acquires App Check token,
     * and sends to Gemini asynchronously with a 15-second hard timeout.
     */
    public void analyzeImageAsync(@NonNull Context context,
                                  @NonNull Uri imageUri,
                                  @NonNull ExecutorService executor,
                                  @NonNull AnalysisCallback callback) {
        final String uriKey = imageUri.toString();
        if (uriKey.equals(inFlightUriKey)) {
            Log.d(TAG, "Skipping duplicate in-flight Gemini request for URI: " + uriKey);
            return;
        }
        inFlightUriKey = uriKey;

        final Context appContext = context.getApplicationContext();
        final long totalStartMs = SystemClock.elapsedRealtime();
        final AtomicBoolean completed = new AtomicBoolean(false);

        executor.execute(() -> {
            long decodeStartMs = SystemClock.elapsedRealtime();
            byte[] jpegBytes = decodeResizeAndCompressJpeg(appContext, imageUri);
            long decodeDurationMs = SystemClock.elapsedRealtime() - decodeStartMs;

            if (jpegBytes == null || jpegBytes.length == 0) {
                if (completed.compareAndSet(false, true)) {
                    clearInFlight(uriKey);
                    Log.w(TAG, "Image preprocessing failed after " + decodeDurationMs + " ms");
                    mainHandler.post(() -> callback.onError("Could not decode the selected image."));
                }
                return;
            }

            Log.d(TAG, String.format(
                    Locale.US,
                    "Image decoding & preprocessing: %d ms (%d bytes JPEG, max %dpx)",
                    decodeDurationMs,
                    jpegBytes.length,
                    MAX_ANALYSIS_DIMENSION
            ));

            final long appCheckStartMs = SystemClock.elapsedRealtime();
            FirebaseAppCheck.getInstance()
                    .getAppCheckToken(false)
                    .addOnCompleteListener(executor, tokenTask -> {
                        long appCheckDurationMs = SystemClock.elapsedRealtime() - appCheckStartMs;
                        if (tokenTask.isSuccessful() && tokenTask.getResult() != null) {
                            Log.d(TAG, "App Check token acquisition: " + appCheckDurationMs + " ms (success)");
                        } else {
                            Log.w(TAG, "App Check token acquisition: " + appCheckDurationMs + " ms (failed/skipped)",
                                    tokenTask.getException());
                        }

                        if (completed.get()) {
                            return;
                        }

                        Content content = new Content.Builder()
                                .addInlineData(jpegBytes, "image/jpeg")
                                .addText(ANALYSIS_PROMPT)
                                .build();

                        final long requestStartMs = SystemClock.elapsedRealtime();
                        Log.d(TAG, "Gemini request start (model=" + MODEL_NAME + ", thinking=MINIMAL)");

                        final ListenableFuture<GenerateContentResponse> future = modelFutures.generateContent(content);

                        final Runnable timeoutRunnable = () -> {
                            if (completed.compareAndSet(false, true)) {
                                long elapsedMs = SystemClock.elapsedRealtime() - totalStartMs;
                                Log.w(TAG, String.format(
                                        Locale.US,
                                        "Gemini request timed out after %d ms (limit=%d ms, decode=%d ms, appCheck=%d ms)",
                                        elapsedMs,
                                        REQUEST_TIMEOUT_MS,
                                        decodeDurationMs,
                                        appCheckDurationMs
                                ));
                                future.cancel(true);
                                clearInFlight(uriKey);
                                callback.onError("AI detection timed out after 15 seconds. You can retry or submit manually.");
                            }
                        };
                        mainHandler.postDelayed(timeoutRunnable, REQUEST_TIMEOUT_MS);

                        Futures.addCallback(future, new FutureCallback<GenerateContentResponse>() {
                            @Override
                            public void onSuccess(@Nullable GenerateContentResponse response) {
                                mainHandler.removeCallbacks(timeoutRunnable);
                                if (!completed.compareAndSet(false, true)) {
                                    return;
                                }

                                long responseReceivedMs = SystemClock.elapsedRealtime();
                                long geminiDurationMs = responseReceivedMs - requestStartMs;
                                Log.d(TAG, "Gemini response received: " + geminiDurationMs + " ms");
                                clearInFlight(uriKey);

                                if (response == null || response.getText() == null) {
                                    long totalMs = SystemClock.elapsedRealtime() - totalStartMs;
                                    Log.w(TAG, "Empty Gemini response; total elapsed time: " + totalMs + " ms");
                                    mainHandler.post(() -> callback.onError("Empty response from AI detection."));
                                    return;
                                }

                                try {
                                    long parseStartMs = SystemClock.elapsedRealtime();
                                    AnalysisResult parsed = parseAndValidateJson(response.getText());
                                    long parseDurationMs = SystemClock.elapsedRealtime() - parseStartMs;
                                    long totalDurationMs = SystemClock.elapsedRealtime() - totalStartMs;

                                    Log.d(TAG, "JSON parsing: " + parseDurationMs + " ms");
                                    Log.d(TAG, String.format(
                                            Locale.US,
                                            "Total elapsed time: %d ms (decode=%d ms, appCheck=%d ms, gemini=%d ms, parse=%d ms)",
                                            totalDurationMs,
                                            decodeDurationMs,
                                            appCheckDurationMs,
                                            geminiDurationMs,
                                            parseDurationMs
                                    ));

                                    mainHandler.post(() -> callback.onSuccess(parsed));
                                } catch (JSONException | IllegalArgumentException e) {
                                    Log.e(TAG, "JSON parsing failed after "
                                            + (SystemClock.elapsedRealtime() - totalStartMs) + " ms", e);
                                    mainHandler.post(() -> callback.onError(
                                            "Received an invalid AI response format. You can retry or report manually."
                                    ));
                                }
                            }

                            @Override
                            public void onFailure(@NonNull Throwable t) {
                                mainHandler.removeCallbacks(timeoutRunnable);
                                if (!completed.compareAndSet(false, true)) {
                                    return;
                                }

                                long failDurationMs = SystemClock.elapsedRealtime() - requestStartMs;
                                long totalDurationMs = SystemClock.elapsedRealtime() - totalStartMs;
                                Log.e(TAG, String.format(
                                        Locale.US,
                                        "Gemini request failed in %d ms (total=%d ms, decode=%d ms, appCheck=%d ms)",
                                        failDurationMs,
                                        totalDurationMs,
                                        decodeDurationMs,
                                        appCheckDurationMs
                                ), t);
                                clearInFlight(uriKey);

                                String message = mapFriendlyError(t);
                                mainHandler.post(() -> callback.onError(message));
                            }
                        }, executor);
                    });
        });
    }

    private void clearInFlight(@NonNull String uriKey) {
        if (uriKey.equals(inFlightUriKey)) {
            inFlightUriKey = null;
        }
    }

    @NonNull
    private AnalysisResult parseAndValidateJson(@NonNull String rawText) throws JSONException {
        String cleaned = rawText.trim();
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            int lastFence = cleaned.lastIndexOf("```");
            if (firstNewline >= 0 && lastFence > firstNewline) {
                cleaned = cleaned.substring(firstNewline + 1, lastFence).trim();
            }
        }

        JSONObject obj = new JSONObject(cleaned);
        if (!obj.has("issue_detected")) {
            throw new IllegalArgumentException("Missing issue_detected field");
        }

        boolean issueDetected = obj.getBoolean("issue_detected");
        String issueType = obj.optString("issue_type", issueDetected ? "Civic Infrastructure Issue" : "None").trim();
        String suggestedCategory = obj.optString("suggested_category", "Damaged Roads").trim();
        String description = obj.optString("description", "").trim();
        String department = obj.optString("recommended_department", "Municipal Public Works").trim();

        if (issueType.isEmpty()) {
            issueType = issueDetected ? "Civic Infrastructure Issue" : "None";
        }
        if (suggestedCategory.isEmpty()) {
            suggestedCategory = "Damaged Roads";
        }
        if (department.isEmpty()) {
            department = "Municipal Public Works";
        }

        return new AnalysisResult(
                issueDetected,
                issueType,
                suggestedCategory,
                description,
                department
        );
    }

    @NonNull
    private String mapFriendlyError(@NonNull Throwable t) {
        String raw = t.getMessage() != null ? t.getMessage().toLowerCase(Locale.ROOT) : "";
        if (raw.contains("network") || raw.contains("unable to resolve host") || raw.contains("timeout")) {
            return "Network unavailable. Check your internet connection and tap Retry, or submit manually.";
        }
        if (raw.contains("app check") || raw.contains("permission") || raw.contains("403")) {
            return "Firebase AI authorization failed (check App Check debug token or AI Logic setup). You can still submit manually.";
        }
        if (raw.contains("quota") || raw.contains("429")) {
            return "AI request limit reached temporarily. Please retry shortly or submit manually.";
        }
        return "Could not analyze image with AI. You can retry or continue with manual reporting.";
    }

    @Nullable
    private byte[] decodeResizeAndCompressJpeg(@NonNull Context context, @NonNull Uri uri) {
        Bitmap bitmap = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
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
            while (longest / sampleSize > MAX_ANALYSIS_DIMENSION) {
                sampleSize *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            Bitmap decoded;
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) {
                return null;
            }

            int rotation = readExifRotation(context, uri);
            int w = decoded.getWidth();
            int h = decoded.getHeight();
            int currentLongest = Math.max(w, h);
            boolean needsScale = currentLongest > MAX_ANALYSIS_DIMENSION;

            if (rotation == 0 && !needsScale) {
                bitmap = decoded;
            } else {
                Matrix matrix = new Matrix();
                if (rotation != 0) {
                    matrix.postRotate(rotation);
                }
                if (needsScale) {
                    float scale = (float) MAX_ANALYSIS_DIMENSION / currentLongest;
                    matrix.postScale(scale, scale);
                }
                bitmap = Bitmap.createBitmap(decoded, 0, 0, w, h, matrix, true);
                if (bitmap != decoded && !decoded.isRecycled()) {
                    decoded.recycle();
                }
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos);
            return baos.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    private int readExifRotation(@NonNull Context context, @NonNull Uri uri) {
        try (InputStream is = context.getContentResolver().openInputStream(uri)) {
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
        } catch (Exception e) {
            return 0;
        }
    }
}

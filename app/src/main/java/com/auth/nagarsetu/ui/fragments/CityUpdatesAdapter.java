package com.auth.nagarsetu.ui.fragments;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.model.CityUpdate;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.storage.FirebaseStorage;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * RecyclerView adapter displaying compact municipal {@link CityUpdate} cards with short thumbnail photos.
 */
public class CityUpdatesAdapter extends RecyclerView.Adapter<CityUpdatesAdapter.UpdateViewHolder> {

    public interface OnCityUpdateClickListener {
        void onUpdateClick(@NonNull CityUpdate update);
    }

    public interface OnBitmapLoadedListener {
        void onBitmapLoaded(@Nullable Bitmap bitmap);
    }

    private static final String TAG = "CityUpdatesAdapter";
    private static final int CARD_IMAGE_MAX_DIM = 480;
    private static final int DETAIL_IMAGE_MAX_DIM = 1440;
    private static final long MAX_STORAGE_BYTES = 8L * 1024L * 1024L;
    private static final int CACHE_BYTES = 10 * 1024 * 1024;
    private static final LruCache<String, Bitmap> BITMAP_CACHE = new LruCache<String, Bitmap>(CACHE_BYTES) {
        @Override
        protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final Map<String, CityUpdate> DETAIL_CACHE = new ConcurrentHashMap<>();
    private static final ExecutorService IMAGE_EXECUTOR = Executors.newFixedThreadPool(3);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private final List<CityUpdate> items = new ArrayList<>();
    private final OnCityUpdateClickListener clickListener;

    public CityUpdatesAdapter(@NonNull OnCityUpdateClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void submitList(@NonNull List<CityUpdate> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    public static void cacheUpdateForDetail(@NonNull CityUpdate update) {
        if (!update.getDocumentId().isEmpty()) {
            DETAIL_CACHE.put(update.getDocumentId(), update);
        }
    }

    @Nullable
    public static CityUpdate getCachedUpdate(@NonNull String documentId) {
        return DETAIL_CACHE.get(documentId);
    }

    @NonNull
    @Override
    public UpdateViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_city_update, parent, false);
        return new UpdateViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull UpdateViewHolder holder, int position) {
        bindItemView(holder.itemView, items.get(position), clickListener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static void bindItemView(@NonNull View view,
                                    @NonNull CityUpdate update,
                                    @NonNull OnCityUpdateClickListener listener) {
        cacheUpdateForDetail(update);

        TextView tvDept = view.findViewById(R.id.tvUpdateDept);
        TextView tvPriority = view.findViewById(R.id.tvUpdatePriority);
        TextView tvDate = view.findViewById(R.id.tvUpdateDate);
        TextView tvTitle = view.findViewById(R.id.tvUpdateTitle);
        TextView tvMessage = view.findViewById(R.id.tvUpdateMessage);
        TextView tvArea = view.findViewById(R.id.tvUpdateArea);
        View cardPhoto = view.findViewById(R.id.cardUpdatePhoto);
        ImageView ivPhoto = view.findViewById(R.id.ivUpdatePhoto);

        tvDept.setText(update.getDepartment());
        tvTitle.setText(update.getTitle());
        tvMessage.setText(update.getMessage());

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM", Locale.getDefault());
        tvDate.setText(update.getCreatedAtMs() > 0
                ? fmt.format(new Date(update.getCreatedAtMs()))
                : "Today");

        bindPriorityBadge(tvPriority, update.getPriority());

        if (!update.getArea().isEmpty()) {
            tvArea.setVisibility(View.VISIBLE);
            tvArea.setText(update.getArea());
        } else {
            tvArea.setVisibility(View.GONE);
        }

        if (cardPhoto != null && ivPhoto != null) {
            loadUpdateBitmapAsync(update, cardPhoto, ivPhoto, CARD_IMAGE_MAX_DIM, null);
        }

        view.setOnClickListener(v -> listener.onUpdateClick(update));
    }

    public static void bindPriorityBadge(@NonNull TextView tvPriority, @NonNull String rawPriority) {
        String priority = rawPriority.trim();
        if ("Urgent".equalsIgnoreCase(priority)) {
            tvPriority.setVisibility(View.VISIBLE);
            tvPriority.setText("Urgent");
            tvPriority.setBackgroundTintList(ColorStateList.valueOf(0xFFFEE2E2));
            tvPriority.setTextColor(0xFFDC2626);
        } else if ("Important".equalsIgnoreCase(priority)) {
            tvPriority.setVisibility(View.VISIBLE);
            tvPriority.setText("Important");
            tvPriority.setBackgroundTintList(ColorStateList.valueOf(0xFFFEF3C7));
            tvPriority.setTextColor(0xFFD97706);
        } else {
            tvPriority.setVisibility(View.GONE);
        }
    }

    public static void loadDetailBitmapAsync(@NonNull CityUpdate update,
                                             @NonNull View photoContainer,
                                             @NonNull ImageView target,
                                             @Nullable OnBitmapLoadedListener callback) {
        loadUpdateBitmapAsync(update, photoContainer, target, DETAIL_IMAGE_MAX_DIM, callback);
    }

    public static void loadUpdateBitmapAsync(@NonNull CityUpdate update,
                                             @NonNull View photoContainer,
                                             @NonNull ImageView target,
                                             int maxDim,
                                             @Nullable OnBitmapLoadedListener callback) {
        String sourceKey = resolveSourceKey(update);
        if (sourceKey.isEmpty()) {
            target.setTag(null);
            target.setImageDrawable(null);
            photoContainer.setVisibility(View.GONE);
            if (callback != null) {
                callback.onBitmapLoaded(null);
            }
            return;
        }

        String cacheKey = update.getDocumentId() + "_" + maxDim + "_" + sourceKey.hashCode();
        target.setTag(cacheKey);
        Bitmap cached = BITMAP_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            photoContainer.setVisibility(View.VISIBLE);
            if (callback != null) {
                callback.onBitmapLoaded(cached);
            }
            return;
        }

        target.setImageDrawable(null);
        photoContainer.setVisibility(View.VISIBLE);

        String base64 = update.getImageBase64();
        String url = update.getImageUrl();
        IMAGE_EXECUTOR.execute(() -> {
            Bitmap loaded = null;
            if (!base64.isEmpty()) {
                loaded = base64.startsWith("http://") || base64.startsWith("https://") || base64.startsWith("gs://")
                        ? downloadBitmapWithStorageFallback(base64, maxDim)
                        : decodeBase64Bitmap(base64, maxDim);
            }
            if (loaded == null && !url.isEmpty()) {
                loaded = url.startsWith("http://") || url.startsWith("https://") || url.startsWith("gs://")
                        ? downloadBitmapWithStorageFallback(url, maxDim)
                        : decodeBase64Bitmap(url, maxDim);
            }
            Bitmap finalBitmap = loaded;
            if (finalBitmap != null) {
                BITMAP_CACHE.put(cacheKey, finalBitmap);
            }
            MAIN_HANDLER.post(() -> {
                if (!cacheKey.equals(target.getTag())) {
                    return;
                }
                if (finalBitmap != null) {
                    target.setImageBitmap(finalBitmap);
                    photoContainer.setVisibility(View.VISIBLE);
                } else {
                    target.setImageDrawable(null);
                    photoContainer.setVisibility(View.GONE);
                }
                if (callback != null) {
                    callback.onBitmapLoaded(finalBitmap);
                }
            });
        });
    }

    @NonNull
    private static String resolveSourceKey(@NonNull CityUpdate update) {
        if (!update.getImageBase64().isEmpty()) {
            return update.getImageBase64();
        }
        return update.getImageUrl();
    }

    @Nullable
    private static Bitmap decodeBase64Bitmap(@NonNull String rawBase64, int maxDim) {
        try {
            String cleaned = rawBase64.trim();
            if (cleaned.startsWith("data:")) {
                int commaIdx = cleaned.indexOf(',');
                if (commaIdx >= 0 && commaIdx + 1 < cleaned.length()) {
                    cleaned = cleaned.substring(commaIdx + 1);
                }
            }
            byte[] bytes;
            try {
                bytes = Base64.decode(cleaned, Base64.DEFAULT);
            } catch (IllegalArgumentException urlSafeFallback) {
                bytes = Base64.decode(cleaned, Base64.URL_SAFE | Base64.NO_WRAP);
            }
            Bitmap bmp = decodeSampledBytes(bytes, maxDim);
            if (bmp == null) {
                Log.w(TAG, "Base64 decoded " + bytes.length + " bytes but BitmapFactory returned null");
            }
            return bmp;
        } catch (Exception e) {
            Log.w(TAG, "Failed to decode Base64 city update image", e);
            return null;
        }
    }

    @Nullable
    private static Bitmap downloadBitmapWithStorageFallback(@NonNull String urlString, int maxDim) {
        if (urlString.startsWith("gs://")) {
            return downloadViaFirebaseStorage(urlString, maxDim);
        }
        Bitmap httpBmp = downloadViaHttp(urlString, maxDim);
        if (httpBmp != null) {
            return httpBmp;
        }
        if (urlString.contains("firebasestorage.googleapis.com")
                || urlString.contains("storage.googleapis.com")
                || urlString.contains(".firebasestorage.app")) {
            return downloadViaFirebaseStorage(urlString, maxDim);
        }
        return null;
    }

    @Nullable
    private static Bitmap downloadViaHttp(@NonNull String urlString, int maxDim) {
        HttpURLConnection conn = null;
        try {
            String currentUrl = urlString;
            for (int redirect = 0; redirect < 4; redirect++) {
                URL url = new URL(currentUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "NagarSetu-Android");
                conn.setRequestProperty("Accept", "image/*,*/*;q=0.8");
                conn.connect();

                int code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_MOVED_PERM
                        || code == HttpURLConnection.HTTP_MOVED_TEMP
                        || code == HttpURLConnection.HTTP_SEE_OTHER
                        || code == 307
                        || code == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (location == null || location.trim().isEmpty()) {
                        return null;
                    }
                    currentUrl = new URL(url, location).toString();
                    continue;
                }
                if (code < 200 || code >= 300) {
                    Log.w(TAG, "HTTP " + code + " downloading city update image: " + currentUrl);
                    return null;
                }
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = is.read(chunk)) != -1) {
                        buffer.write(chunk, 0, read);
                    }
                    Bitmap bmp = decodeSampledBytes(buffer.toByteArray(), maxDim);
                    if (bmp == null) {
                        Log.w(TAG, "Downloaded " + buffer.size() + " bytes but BitmapFactory returned null: " + currentUrl);
                    }
                    return bmp;
                }
            }
            return null;
        } catch (Exception e) {
            Log.w(TAG, "HTTP download failed for city update image: " + urlString, e);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @Nullable
    private static Bitmap downloadViaFirebaseStorage(@NonNull String urlString, int maxDim) {
        try {
            byte[] bytes = Tasks.await(
                    FirebaseStorage.getInstance()
                            .getReferenceFromUrl(urlString)
                            .getBytes(MAX_STORAGE_BYTES),
                    15,
                    TimeUnit.SECONDS
            );
            Bitmap bmp = decodeSampledBytes(bytes, maxDim);
            if (bmp == null) {
                Log.w(TAG, "FirebaseStorage returned bytes that could not decode: " + urlString);
            }
            return bmp;
        } catch (Exception e) {
            Log.w(TAG, "FirebaseStorage fallback failed for: " + urlString, e);
            return null;
        }
    }

    @Nullable
    private static Bitmap decodeSampledBytes(@NonNull byte[] bytes, int targetMaxDim) {
        if (bytes.length == 0) {
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (opts.outWidth / sample > targetMaxDim * 2 || opts.outHeight / sample > targetMaxDim * 2) {
            sample *= 2;
        }
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    static class UpdateViewHolder extends RecyclerView.ViewHolder {
        UpdateViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}

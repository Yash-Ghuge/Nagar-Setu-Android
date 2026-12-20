package com.auth.nagarsetu.ui.fragments;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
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
import com.auth.nagarsetu.ui.model.CitizenIssue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * RecyclerView adapter displaying big community complaint cards
 * with photo, uploader name, and Submitted - In Progress - Resolved tracking strip.
 */
public class ExploreIssuesAdapter extends RecyclerView.Adapter<ExploreIssuesAdapter.ExploreViewHolder> {

    public interface OnExploreIssueClickListener {
        void onIssueClick(@NonNull CitizenIssue issue);
    }

    private static final int COLOR_BLUE = 0xFF2563EB;
    private static final int COLOR_GREEN = 0xFF16A34A;
    private static final int COLOR_RED = 0xFFDC2626;
    private static final int COLOR_DARK = 0xFF0F172A;
    private static final int COLOR_SLATE = 0xFFCBD5E1;
    private static final int COLOR_MUTED = 0xFF94A3B8;

    private final List<CitizenIssue> items = new ArrayList<>();
    private final OnExploreIssueClickListener clickListener;
    private final String currentUserId;
    private final ExecutorService imageExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> bitmapCache = new LruCache<>(32);

    public ExploreIssuesAdapter(@NonNull String currentUserId,
                                @NonNull OnExploreIssueClickListener clickListener) {
        this.currentUserId = currentUserId;
        this.clickListener = clickListener;
    }

    public void submitList(@NonNull List<CitizenIssue> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    public void loadIssueBitmapAsync(@NonNull CitizenIssue issue, @NonNull ImageView target) {
        String cacheKey = issue.getDocumentId();
        target.setTag(cacheKey);
        Bitmap cached = bitmapCache.get(cacheKey);
        if (cached != null) {
            target.setPadding(0, 0, 0, 0);
            target.setScaleType(ImageView.ScaleType.CENTER_CROP);
            target.setImageBitmap(cached);
            return;
        }

        if (!issue.getMediaBase64().isEmpty()) {
            target.setPadding(0, 0, 0, 0);
            target.setScaleType(ImageView.ScaleType.CENTER_CROP);
            target.setImageDrawable(null);
            imageExecutor.execute(() -> {
                Bitmap decoded = decodeBase64(issue.getMediaBase64());
                if (decoded != null) {
                    bitmapCache.put(cacheKey, decoded);
                    mainHandler.post(() -> {
                        if (cacheKey.equals(target.getTag())) {
                            target.setPadding(0, 0, 0, 0);
                            target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            target.setImageBitmap(decoded);
                        }
                    });
                }
            });
            return;
        }

        boolean isVideo = "video".equalsIgnoreCase(issue.getMediaType());
        if (!isVideo && !issue.getMediaUrl().isEmpty()) {
            setFallbackIcon(target, false);
            imageExecutor.execute(() -> {
                Bitmap fetched = downloadBitmap(issue.getMediaUrl());
                if (fetched != null) {
                    bitmapCache.put(cacheKey, fetched);
                    mainHandler.post(() -> {
                        if (cacheKey.equals(target.getTag())) {
                            target.setPadding(0, 0, 0, 0);
                            target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            target.setImageBitmap(fetched);
                        }
                    });
                }
            });
            return;
        }

        setFallbackIcon(target, isVideo);
    }

    public void shutdown() {
        imageExecutor.shutdownNow();
    }

    @NonNull
    @Override
    public ExploreViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_explore_issue, parent, false);
        return new ExploreViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ExploreViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class ExploreViewHolder extends RecyclerView.ViewHolder {

        private final ImageView ivThumb;
        private final TextView tvMediaTag;
        private final TextView tvPhotoCount;
        private final TextView tvCategory;
        private final TextView tvDate;
        private final TextView tvReporter;
        private final TextView tvLocation;

        private final View dotStepSubmitted;
        private final View lineStep1;
        private final View dotStepProgress;
        private final TextView tvStepProgress;
        private final View lineStep2;
        private final View dotStepResolved;
        private final TextView tvStepResolved;

        ExploreViewHolder(@NonNull View itemView) {
            super(itemView);
            ivThumb = itemView.findViewById(R.id.ivExploreThumb);
            tvMediaTag = itemView.findViewById(R.id.tvExploreMediaTag);
            tvPhotoCount = itemView.findViewById(R.id.tvExplorePhotoCount);
            tvCategory = itemView.findViewById(R.id.tvExploreCategory);
            tvDate = itemView.findViewById(R.id.tvExploreDate);
            tvReporter = itemView.findViewById(R.id.tvExploreReporter);
            tvLocation = itemView.findViewById(R.id.tvExploreLocation);

            dotStepSubmitted = itemView.findViewById(R.id.dotStepSubmitted);
            lineStep1 = itemView.findViewById(R.id.lineStep1);
            dotStepProgress = itemView.findViewById(R.id.dotStepProgress);
            tvStepProgress = itemView.findViewById(R.id.tvStepProgress);
            lineStep2 = itemView.findViewById(R.id.lineStep2);
            dotStepResolved = itemView.findViewById(R.id.dotStepResolved);
            tvStepResolved = itemView.findViewById(R.id.tvStepResolved);
        }

        void bind(@NonNull CitizenIssue issue) {
            tvCategory.setText(issue.getCategory());

            SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM", Locale.getDefault());
            tvDate.setText(issue.getCreatedAtMs() > 0
                    ? dateFmt.format(new Date(issue.getCreatedAtMs()))
                    : "Today");

            boolean isOwn = !currentUserId.isEmpty() && currentUserId.equals(issue.getUserId());
            String uploader = issue.getReporterLabel();
            tvReporter.setText(isOwn ? uploader + " (You)" : uploader);

            String locationOrDesc = !issue.getAddress().isEmpty()
                    ? issue.getAddress()
                    : issue.getDescription();
            tvLocation.setText(locationOrDesc);

            boolean isVideo = "video".equalsIgnoreCase(issue.getMediaType());
            tvMediaTag.setVisibility(isVideo ? View.VISIBLE : View.GONE);

            int photoCount = Math.max(issue.getMediaUrls().size(), issue.getMediaBase64List().size());
            if (!isVideo && photoCount > 1) {
                tvPhotoCount.setVisibility(View.VISIBLE);
                tvPhotoCount.setText(photoCount + " photos");
            } else {
                tvPhotoCount.setVisibility(View.GONE);
            }

            loadIssueBitmapAsync(issue, ivThumb);
            bindStepper(issue.getStatus());

            itemView.setOnClickListener(v -> clickListener.onIssueClick(issue));
        }

        private void bindStepper(@NonNull String status) {
            String normalized = status.trim().toLowerCase(Locale.ROOT);
            dotStepSubmitted.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));

            if ("resolved".equals(normalized)) {
                lineStep1.setBackgroundColor(COLOR_BLUE);
                dotStepProgress.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));
                tvStepProgress.setTextColor(COLOR_DARK);
                tvStepProgress.setTypeface(null, Typeface.BOLD);

                lineStep2.setBackgroundColor(COLOR_GREEN);
                dotStepResolved.setBackgroundTintList(ColorStateList.valueOf(COLOR_GREEN));
                tvStepResolved.setText("Resolved");
                tvStepResolved.setTextColor(COLOR_GREEN);
                tvStepResolved.setTypeface(null, Typeface.BOLD);
            } else if ("in progress".equals(normalized) || "in_progress".equals(normalized)) {
                lineStep1.setBackgroundColor(COLOR_BLUE);
                dotStepProgress.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));
                tvStepProgress.setTextColor(COLOR_BLUE);
                tvStepProgress.setTypeface(null, Typeface.BOLD);

                lineStep2.setBackgroundColor(COLOR_SLATE);
                dotStepResolved.setBackgroundTintList(ColorStateList.valueOf(COLOR_SLATE));
                tvStepResolved.setText("Resolved");
                tvStepResolved.setTextColor(COLOR_MUTED);
                tvStepResolved.setTypeface(null, Typeface.NORMAL);
            } else if ("rejected".equals(normalized)) {
                lineStep1.setBackgroundColor(COLOR_BLUE);
                dotStepProgress.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));
                tvStepProgress.setTextColor(COLOR_DARK);
                tvStepProgress.setTypeface(null, Typeface.NORMAL);

                lineStep2.setBackgroundColor(COLOR_RED);
                dotStepResolved.setBackgroundTintList(ColorStateList.valueOf(COLOR_RED));
                tvStepResolved.setText("Rejected");
                tvStepResolved.setTextColor(COLOR_RED);
                tvStepResolved.setTypeface(null, Typeface.BOLD);
            } else {
                lineStep1.setBackgroundColor(COLOR_SLATE);
                dotStepProgress.setBackgroundTintList(ColorStateList.valueOf(COLOR_SLATE));
                tvStepProgress.setTextColor(COLOR_MUTED);
                tvStepProgress.setTypeface(null, Typeface.NORMAL);

                lineStep2.setBackgroundColor(COLOR_SLATE);
                dotStepResolved.setBackgroundTintList(ColorStateList.valueOf(COLOR_SLATE));
                tvStepResolved.setText("Resolved");
                tvStepResolved.setTextColor(COLOR_MUTED);
                tvStepResolved.setTypeface(null, Typeface.NORMAL);
            }
        }
    }

    private static void setFallbackIcon(@NonNull ImageView target, boolean isVideo) {
        int pad = Math.round(24 * target.getResources().getDisplayMetrics().density);
        target.setPadding(pad, pad, pad, pad);
        target.setScaleType(ImageView.ScaleType.FIT_CENTER);
        target.setImageResource(isVideo ? R.drawable.ic_video_outline : R.drawable.ic_cat_road);
    }

    @Nullable
    private static Bitmap decodeBase64(@NonNull String base64) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            return decodeSampledBytes(bytes, 640);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private static Bitmap decodeSampledBytes(@NonNull byte[] bytes, int targetMaxDim) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        int sample = 1;
        while (opts.outWidth / sample > targetMaxDim * 2 || opts.outHeight / sample > targetMaxDim * 2) {
            sample *= 2;
        }
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    @Nullable
    private static Bitmap downloadBitmap(@NonNull String urlString) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.connect();
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192];
                int read;
                while ((read = is.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                return decodeSampledBytes(buffer.toByteArray(), 640);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}

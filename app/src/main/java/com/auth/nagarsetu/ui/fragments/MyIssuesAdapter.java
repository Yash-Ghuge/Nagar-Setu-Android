package com.auth.nagarsetu.ui.fragments;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import androidx.recyclerview.widget.RecyclerView;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.model.CitizenIssue;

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
 * RecyclerView adapter displaying complaints submitted by the current citizen.
 */
public class MyIssuesAdapter extends RecyclerView.Adapter<MyIssuesAdapter.IssueViewHolder> {

    public interface OnIssueClickListener {
        void onIssueClick(@NonNull CitizenIssue issue);
    }

    private final List<CitizenIssue> items = new ArrayList<>();
    private final OnIssueClickListener clickListener;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
    private final ExecutorService imageExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> bitmapCache = new LruCache<>(32);

    public MyIssuesAdapter(@NonNull OnIssueClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void submitList(@NonNull List<CitizenIssue> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    public void shutdown() {
        imageExecutor.shutdownNow();
    }

    @NonNull
    @Override
    public IssueViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_my_issue, parent, false);
        return new IssueViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull IssueViewHolder holder, int position) {
        CitizenIssue issue = items.get(position);
        holder.bind(issue);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class IssueViewHolder extends RecyclerView.ViewHolder {

        private final ImageView ivThumb;
        private final TextView tvMediaTag;
        private final TextView tvCategory;
        private final TextView tvStatus;
        private final TextView tvIssueId;
        private final TextView tvDescription;
        private final TextView tvLocation;
        private final TextView tvDate;

        IssueViewHolder(@NonNull View itemView) {
            super(itemView);
            ivThumb = itemView.findViewById(R.id.ivIssueThumb);
            tvMediaTag = itemView.findViewById(R.id.tvIssueMediaTag);
            tvCategory = itemView.findViewById(R.id.tvIssueCategory);
            tvStatus = itemView.findViewById(R.id.tvIssueStatus);
            tvIssueId = itemView.findViewById(R.id.tvIssueId);
            tvDescription = itemView.findViewById(R.id.tvIssueDescription);
            tvLocation = itemView.findViewById(R.id.tvIssueLocation);
            tvDate = itemView.findViewById(R.id.tvIssueDate);
        }

        void bind(@NonNull CitizenIssue issue) {
            tvCategory.setText(issue.getCategory());
            tvIssueId.setText(issue.getComplaintId());
            tvDescription.setText(issue.getDescription());

            String locationText = !issue.getAddress().isEmpty()
                    ? issue.getAddress()
                    : String.format(Locale.US, "%.4f, %.4f", issue.getLatitude(), issue.getLongitude());
            tvLocation.setText(locationText);

            tvDate.setText(issue.getCreatedAtMs() > 0
                    ? dateFormat.format(new Date(issue.getCreatedAtMs()))
                    : "Just now");

            bindStatusStyle(issue.getStatus());
            bindThumbnail(issue);

            itemView.setOnClickListener(v -> clickListener.onIssueClick(issue));
        }

        private void bindStatusStyle(@NonNull String status) {
            tvStatus.setText(status);
            String normalized = status.trim().toLowerCase(Locale.ROOT);
            int bgColor;
            int textColor;
            if ("resolved".equals(normalized)) {
                bgColor = 0xFFDCFCE7;
                textColor = 0xFF15803D;
            } else if ("in progress".equals(normalized)) {
                bgColor = 0xFFDBEAFE;
                textColor = 0xFF1D4ED8;
            } else if ("rejected".equals(normalized)) {
                bgColor = 0xFFFEE2E2;
                textColor = 0xFFB91C1C;
            } else {
                bgColor = 0xFFFEF3C7;
                textColor = 0xFFB45309;
            }
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(bgColor));
            tvStatus.setTextColor(textColor);
        }

        private void bindThumbnail(@NonNull CitizenIssue issue) {
            boolean isVideo = "video".equalsIgnoreCase(issue.getMediaType());
            tvMediaTag.setVisibility(isVideo ? View.VISIBLE : View.GONE);

            String cacheKey = issue.getDocumentId();
            ivThumb.setTag(cacheKey);

            Bitmap cached = bitmapCache.get(cacheKey);
            if (cached != null) {
                ivThumb.setPadding(0, 0, 0, 0);
                ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                ivThumb.setImageBitmap(cached);
                return;
            }

            if (!issue.getMediaBase64().isEmpty()) {
                int pad = 0;
                ivThumb.setPadding(pad, pad, pad, pad);
                ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                imageExecutor.execute(() -> {
                    Bitmap decoded = decodeBase64(issue.getMediaBase64());
                    if (decoded != null) {
                        bitmapCache.put(cacheKey, decoded);
                        mainHandler.post(() -> {
                            if (cacheKey.equals(ivThumb.getTag())) {
                                ivThumb.setImageBitmap(decoded);
                            }
                        });
                    }
                });
                return;
            }

            if (!isVideo && !issue.getMediaUrl().isEmpty()) {
                setFallbackIcon(false);
                imageExecutor.execute(() -> {
                    Bitmap fetched = downloadBitmap(issue.getMediaUrl());
                    if (fetched != null) {
                        bitmapCache.put(cacheKey, fetched);
                        mainHandler.post(() -> {
                            if (cacheKey.equals(ivThumb.getTag())) {
                                ivThumb.setPadding(0, 0, 0, 0);
                                ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                                ivThumb.setImageBitmap(fetched);
                            }
                        });
                    }
                });
                return;
            }

            setFallbackIcon(isVideo);
        }

        private void setFallbackIcon(boolean isVideo) {
            int pad = Math.round(22 * itemView.getResources().getDisplayMetrics().density);
            ivThumb.setPadding(pad, pad, pad, pad);
            ivThumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivThumb.setImageResource(isVideo ? R.drawable.ic_video_outline : R.drawable.ic_cat_road);
        }

        private Bitmap decodeBase64(@NonNull String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                return decodeSampledBytes(bytes, 240);
            } catch (Exception e) {
                return null;
            }
        }

        private Bitmap decodeSampledBytes(@NonNull byte[] bytes, int targetMaxDim) {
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

        private Bitmap downloadBitmap(@NonNull String urlString) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlString);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.connect();
                try (InputStream is = conn.getInputStream();
                     java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream()) {
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = is.read(chunk)) != -1) {
                        buffer.write(chunk, 0, read);
                    }
                    return decodeSampledBytes(buffer.toByteArray(), 240);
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
}

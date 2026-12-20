package com.auth.nagarsetu.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.fragments.CityUpdatesAdapter;
import com.auth.nagarsetu.ui.model.CityUpdate;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Full-screen detail view for a municipal {@link CityUpdate}, displaying the large
 * authority-uploaded photo and complete notice details.
 */
public class CityUpdateDetailActivity extends AppCompatActivity {

    public static final String EXTRA_UPDATE_ID = "extra_update_id";
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_MESSAGE = "extra_message";
    public static final String EXTRA_DEPARTMENT = "extra_department";
    public static final String EXTRA_DEPARTMENT_ID = "extra_department_id";
    public static final String EXTRA_AREA = "extra_area";
    public static final String EXTRA_PRIORITY = "extra_priority";
    public static final String EXTRA_CREATED_BY = "extra_created_by";
    public static final String EXTRA_CREATED_AT_MS = "extra_created_at_ms";
    public static final String EXTRA_IMAGE_URL = "extra_image_url";

    private View cardPhoto;
    private ImageView ivPhoto;
    private ProgressBar progressPhoto;
    private TextView tvTapToEnlarge;
    private TextView tvPriority;
    private TextView tvDept;
    private TextView tvDateShort;
    private TextView tvTitle;
    private View rowArea;
    private TextView tvArea;
    private View rowPostedBy;
    private TextView tvPostedBy;
    private TextView tvPublishedAt;
    private TextView tvMessage;

    @Nullable
    private Bitmap loadedFullBitmap;

    public static void start(@NonNull Context context, @NonNull CityUpdate update) {
        CityUpdatesAdapter.cacheUpdateForDetail(update);
        Intent intent = new Intent(context, CityUpdateDetailActivity.class);
        intent.putExtra(EXTRA_UPDATE_ID, update.getDocumentId());
        intent.putExtra(EXTRA_TITLE, update.getTitle());
        intent.putExtra(EXTRA_MESSAGE, update.getMessage());
        intent.putExtra(EXTRA_DEPARTMENT, update.getDepartment());
        intent.putExtra(EXTRA_DEPARTMENT_ID, update.getDepartmentId());
        intent.putExtra(EXTRA_AREA, update.getArea());
        intent.putExtra(EXTRA_PRIORITY, update.getPriority());
        intent.putExtra(EXTRA_CREATED_BY, update.getCreatedByName());
        intent.putExtra(EXTRA_CREATED_AT_MS, update.getCreatedAtMs());
        intent.putExtra(EXTRA_IMAGE_URL, update.getImageUrl());
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        setContentView(R.layout.activity_city_update_detail);
        hideSystemNavigationBar();

        View root = findViewById(R.id.cityUpdateDetailRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });

        findViewById(R.id.btnUpdateDetailBack).setOnClickListener(v -> finish());
        cardPhoto = findViewById(R.id.cardUpdateDetailPhoto);
        ivPhoto = findViewById(R.id.ivUpdateDetailPhoto);
        progressPhoto = findViewById(R.id.progressUpdateDetailPhoto);
        tvTapToEnlarge = findViewById(R.id.tvTapToEnlarge);
        tvPriority = findViewById(R.id.tvUpdateDetailPriority);
        tvDept = findViewById(R.id.tvUpdateDetailDept);
        tvDateShort = findViewById(R.id.tvUpdateDetailDateShort);
        tvTitle = findViewById(R.id.tvUpdateDetailTitle);
        rowArea = findViewById(R.id.rowDetailArea);
        tvArea = findViewById(R.id.tvUpdateDetailArea);
        rowPostedBy = findViewById(R.id.rowDetailPostedBy);
        tvPostedBy = findViewById(R.id.tvUpdateDetailPostedBy);
        tvPublishedAt = findViewById(R.id.tvUpdateDetailPublishedAt);
        tvMessage = findViewById(R.id.tvUpdateDetailMessage);

        cardPhoto.setOnClickListener(v -> showFullScreenPhoto());

        String updateId = safeExtra(EXTRA_UPDATE_ID);
        CityUpdate cached = !updateId.isEmpty() ? CityUpdatesAdapter.getCachedUpdate(updateId) : null;
        if (cached != null) {
            bindUpdate(cached);
        } else {
            CityUpdate fallback = new CityUpdate(
                    updateId,
                    safeExtraOr(EXTRA_TITLE, "Municipal Update"),
                    safeExtra(EXTRA_MESSAGE),
                    safeExtraOr(EXTRA_DEPARTMENT, "Municipal Authority"),
                    safeExtra(EXTRA_DEPARTMENT_ID),
                    safeExtra(EXTRA_AREA),
                    safeExtraOr(EXTRA_PRIORITY, "Normal"),
                    safeExtra(EXTRA_CREATED_BY),
                    safeExtra(EXTRA_IMAGE_URL),
                    "",
                    getIntent().getLongExtra(EXTRA_CREATED_AT_MS, 0L)
            );
            bindUpdate(fallback);
            if (!updateId.isEmpty()) {
                refreshFromFirestore(updateId);
            }
        }
    }

    private void refreshFromFirestore(@NonNull String updateId) {
        FirebaseFirestore.getInstance()
                .collection("city_updates")
                .document(updateId)
                .get()
                .addOnSuccessListener(doc -> {
                    if (!isFinishing() && !isDestroyed() && doc != null && doc.exists()) {
                        CityUpdate fresh = CityUpdatesActivity.parseUpdate(doc);
                        CityUpdatesAdapter.cacheUpdateForDetail(fresh);
                        bindUpdate(fresh);
                    }
                });
    }

    private void bindUpdate(@NonNull CityUpdate update) {
        tvDept.setText(update.getDepartment());
        CityUpdatesAdapter.bindPriorityBadge(tvPriority, update.getPriority());
        tvTitle.setText(update.getTitle());
        tvMessage.setText(update.getMessage());

        if (update.getCreatedAtMs() > 0) {
            Date date = new Date(update.getCreatedAtMs());
            tvDateShort.setText(new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(date));
            tvPublishedAt.setText(new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date));
        } else {
            tvDateShort.setText("Today");
            tvPublishedAt.setText("Just now");
        }

        if (!update.getArea().isEmpty()) {
            rowArea.setVisibility(View.VISIBLE);
            tvArea.setText(update.getArea());
        } else {
            rowArea.setVisibility(View.GONE);
        }

        if (!update.getCreatedByName().isEmpty()) {
            rowPostedBy.setVisibility(View.VISIBLE);
            tvPostedBy.setText(update.getCreatedByName());
        } else {
            rowPostedBy.setVisibility(View.GONE);
        }

        if (!update.hasImage()) {
            loadedFullBitmap = null;
            cardPhoto.setVisibility(View.GONE);
            progressPhoto.setVisibility(View.GONE);
            tvTapToEnlarge.setVisibility(View.GONE);
            return;
        }

        cardPhoto.setVisibility(View.VISIBLE);
        progressPhoto.setVisibility(View.VISIBLE);
        tvTapToEnlarge.setVisibility(View.GONE);

        CityUpdatesAdapter.loadDetailBitmapAsync(update, cardPhoto, ivPhoto, bitmap -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            progressPhoto.setVisibility(View.GONE);
            if (bitmap != null) {
                loadedFullBitmap = bitmap;
                tvTapToEnlarge.setVisibility(View.VISIBLE);
                ivPhoto.requestLayout();
            } else {
                loadedFullBitmap = null;
                tvTapToEnlarge.setVisibility(View.GONE);
                cardPhoto.setVisibility(View.GONE);
            }
        });
    }

    private void showFullScreenPhoto() {
        if (loadedFullBitmap == null || loadedFullBitmap.isRecycled()) {
            return;
        }
        Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        }

        FrameLayout container = new FrameLayout(this);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        container.setBackgroundColor(Color.BLACK);

        ImageView fullView = new ImageView(this);
        fullView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        fullView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fullView.setImageBitmap(loadedFullBitmap);
        fullView.setOnClickListener(v -> dialog.dismiss());
        container.addView(fullView);

        dialog.setContentView(container);
        dialog.show();
    }

    @NonNull
    private String safeExtra(@NonNull String key) {
        String val = getIntent().getStringExtra(key);
        return val != null ? val.trim() : "";
    }

    @NonNull
    private String safeExtraOr(@NonNull String key, @NonNull String fallback) {
        String val = safeExtra(key);
        return !val.isEmpty() ? val : fallback;
    }

    private void hideSystemNavigationBar() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        );
        controller.hide(WindowInsetsCompat.Type.navigationBars());
    }
}

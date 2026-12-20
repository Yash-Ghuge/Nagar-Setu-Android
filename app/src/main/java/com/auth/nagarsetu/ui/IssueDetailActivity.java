package com.auth.nagarsetu.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.storage.FirebaseStorage;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen complaint detail view showing all photos, uploader info,
 * step-by-step repair tracking timeline, location, and owner delete option.
 */
public class IssueDetailActivity extends AppCompatActivity {

    public static final String EXTRA_DOC_ID = "extra_doc_id";
    public static final String EXTRA_COMPLAINT_ID = "extra_complaint_id";
    public static final String EXTRA_CATEGORY = "extra_category";
    public static final String EXTRA_STATUS = "extra_status";
    public static final String EXTRA_REPORTER = "extra_reporter";

    private static final int COLOR_BLUE = 0xFF2563EB;
    private static final int COLOR_GREEN = 0xFF16A34A;
    private static final int COLOR_RED = 0xFFDC2626;
    private static final int COLOR_SLATE = 0xFFCBD5E1;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private FirebaseFirestore firestore;
    private FirebaseAuth firebaseAuth;
    private ListenerRegistration issueListener;

    private String docId;
    private String primaryMediaUrl = "";
    private final List<String> mediaUrls = new ArrayList<>();

    private ProgressBar progressDetail;
    private TextView tvDetailTitle;
    private TextView tvDetailComplaintId;
    private TextView tvDetailStatus;
    private View cardDetailMedia;
    private ImageView ivDetailMedia;
    private View tvDetailVideoBadge;
    private View hsvDetailExtraPhotos;
    private LinearLayout layoutDetailExtraThumbs;
    private TextView tvDetailCategory;
    private TextView tvDetailUploader;
    private TextView tvDetailTimestamps;
    private TextView tvDetailDepartment;
    private View detailDot1;
    private View detailLine1;
    private View detailDot2;
    private View detailLine2;
    private View detailDot3;
    private TextView tvDetailStep1Sub;
    private TextView tvDetailStep2Title;
    private TextView tvDetailStep2Sub;
    private TextView tvDetailStep3Title;
    private TextView tvDetailStep3Sub;
    private View cardDetailTrackingNote;
    private TextView tvDetailTrackingNote;
    private TextView tvDetailDescription;
    private TextView tvDetailAddress;
    private TextView tvDetailCoords;
    private MaterialButton btnDetailOpenMap;
    private MaterialButton btnDetailDelete;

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
        setContentView(R.layout.activity_issue_detail);
        hideSystemNavigationBar();

        View root = findViewById(R.id.issueDetailRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });

        docId = getIntent().getStringExtra(EXTRA_DOC_ID);
        if (docId == null || docId.trim().isEmpty()) {
            finish();
            return;
        }

        firestore = FirebaseFirestore.getInstance();
        firebaseAuth = FirebaseAuth.getInstance();

        bindViews();
        applyInitialIntentHints();
        subscribeToIssue();
    }

    private void bindViews() {
        findViewById(R.id.btnDetailBack).setOnClickListener(v -> finish());
        progressDetail = findViewById(R.id.progressDetail);
        tvDetailTitle = findViewById(R.id.tvDetailTitle);
        tvDetailComplaintId = findViewById(R.id.tvDetailComplaintId);
        tvDetailStatus = findViewById(R.id.tvDetailStatus);
        cardDetailMedia = findViewById(R.id.cardDetailMedia);
        ivDetailMedia = findViewById(R.id.ivDetailMedia);
        tvDetailVideoBadge = findViewById(R.id.tvDetailVideoBadge);
        hsvDetailExtraPhotos = findViewById(R.id.hsvDetailExtraPhotos);
        layoutDetailExtraThumbs = findViewById(R.id.layoutDetailExtraThumbs);
        tvDetailCategory = findViewById(R.id.tvDetailCategory);
        tvDetailUploader = findViewById(R.id.tvDetailUploader);
        tvDetailTimestamps = findViewById(R.id.tvDetailTimestamps);
        tvDetailDepartment = findViewById(R.id.tvDetailDepartment);
        detailDot1 = findViewById(R.id.detailDot1);
        detailLine1 = findViewById(R.id.detailLine1);
        detailDot2 = findViewById(R.id.detailDot2);
        detailLine2 = findViewById(R.id.detailLine2);
        detailDot3 = findViewById(R.id.detailDot3);
        tvDetailStep1Sub = findViewById(R.id.tvDetailStep1Sub);
        tvDetailStep2Title = findViewById(R.id.tvDetailStep2Title);
        tvDetailStep2Sub = findViewById(R.id.tvDetailStep2Sub);
        tvDetailStep3Title = findViewById(R.id.tvDetailStep3Title);
        tvDetailStep3Sub = findViewById(R.id.tvDetailStep3Sub);
        cardDetailTrackingNote = findViewById(R.id.cardDetailTrackingNote);
        tvDetailTrackingNote = findViewById(R.id.tvDetailTrackingNote);
        tvDetailDescription = findViewById(R.id.tvDetailDescription);
        tvDetailAddress = findViewById(R.id.tvDetailAddress);
        tvDetailCoords = findViewById(R.id.tvDetailCoords);
        btnDetailOpenMap = findViewById(R.id.btnDetailOpenMap);
        btnDetailDelete = findViewById(R.id.btnDetailDelete);
    }

    private void applyInitialIntentHints() {
        String complaintId = getIntent().getStringExtra(EXTRA_COMPLAINT_ID);
        String category = getIntent().getStringExtra(EXTRA_CATEGORY);
        String status = getIntent().getStringExtra(EXTRA_STATUS);
        String reporter = getIntent().getStringExtra(EXTRA_REPORTER);

        if (complaintId != null) {
            tvDetailComplaintId.setText(complaintId);
        }
        if (category != null) {
            tvDetailTitle.setText(category);
            tvDetailCategory.setText(category);
        }
        if (status != null) {
            tvDetailStatus.setText(status);
        }
        if (reporter != null) {
            tvDetailUploader.setText("Uploaded by " + reporter);
        }
    }

    private void subscribeToIssue() {
        progressDetail.setVisibility(View.VISIBLE);
        issueListener = firestore.collection("issues")
                .document(docId)
                .addSnapshotListener((doc, error) -> {
                    progressDetail.setVisibility(View.GONE);
                    if (error != null) {
                        Toast.makeText(this, "Could not load complaint details", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (doc == null || !doc.exists()) {
                        Toast.makeText(this, "This report is no longer available", Toast.LENGTH_SHORT).show();
                        finish();
                        return;
                    }
                    bindDocument(doc);
                });
    }

    private void bindDocument(@NonNull DocumentSnapshot doc) {
        String complaintId = safeString(doc.getString("complaintId"), doc.getId());
        String category = safeString(doc.getString("category"), "Civic Issue");
        String description = safeString(doc.getString("description"), "No description provided");
        String status = normalizeStatus(safeString(doc.getString("status"), "Pending"));
        String address = safeString(doc.getString("address"), "");
        String userId = safeString(doc.getString("userId"), "");
        String uploader = resolveUploaderName(doc);
        String department = resolveDepartment(doc, category);
        String mediaType = safeString(doc.getString("mediaType"), "image");
        primaryMediaUrl = safeString(doc.getString("mediaUrl"), "");
        String mediaBase64 = safeString(doc.getString("mediaBase64"), "");

        mediaUrls.clear();
        mediaUrls.addAll(extractStringList(doc.get("mediaUrls")));
        List<String> mediaBase64List = extractStringList(doc.get("mediaBase64List"));

        Double latObj = doc.getDouble("latitude");
        Double lngObj = doc.getDouble("longitude");
        double lat = latObj != null ? latObj : 0.0;
        double lng = lngObj != null ? lngObj : 0.0;

        Timestamp createdTs = doc.getTimestamp("createdAt");
        long createdMs = createdTs != null ? createdTs.toDate().getTime() : 0L;
        Timestamp updatedTs = doc.getTimestamp("updatedAt");
        long updatedMs = updatedTs != null ? updatedTs.toDate().getTime() : 0L;

        String trackingNote = firstNonEmpty(
                doc.getString("remarks"),
                doc.getString("adminRemarks"),
                doc.getString("officerRemarks"),
                doc.getString("resolutionNote"),
                doc.getString("statusNote"),
                doc.getString("notes")
        );
        String deadline = resolveDeadline(doc);

        tvDetailTitle.setText(category);
        tvDetailComplaintId.setText(complaintId);
        tvDetailCategory.setText(category);
        tvDetailUploader.setText("Uploaded by " + uploader);
        tvDetailDepartment.setText(department);
        tvDetailDescription.setText(description);

        SimpleDateFormat fullFmt = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String createdStr = createdMs > 0 ? fullFmt.format(new Date(createdMs)) : "Just now";
        String updatedStr = updatedMs > 0 ? fullFmt.format(new Date(updatedMs)) : "";
        tvDetailTimestamps.setText(updatedStr.isEmpty()
                ? "Submitted: " + createdStr
                : "Submitted: " + createdStr + "\nUpdated: " + updatedStr);

        bindMediaAndGallery(mediaType, primaryMediaUrl, mediaBase64, mediaUrls, mediaBase64List);
        bindTrackingTimeline(status, createdStr, updatedStr, department, trackingNote, deadline);

        tvDetailAddress.setText(address.isEmpty() ? "Street address not recorded" : address);
        tvDetailCoords.setText(String.format(Locale.US, "GPS: %.5f, %.5f", lat, lng));
        boolean hasValidCoords = !(Math.abs(lat) < 0.0001 && Math.abs(lng) < 0.0001);
        btnDetailOpenMap.setVisibility(hasValidCoords ? View.VISIBLE : View.GONE);
        btnDetailOpenMap.setOnClickListener(v -> openMaps(lat, lng, category));

        FirebaseUser currentUser = firebaseAuth.getCurrentUser();
        boolean isOwner = currentUser != null && !userId.isEmpty() && currentUser.getUid().equals(userId);
        btnDetailDelete.setVisibility(isOwner ? View.VISIBLE : View.GONE);
        btnDetailDelete.setOnClickListener(v -> confirmDelete(complaintId));
    }

    private void bindMediaAndGallery(@NonNull String mediaType,
                                     @NonNull String url,
                                     @NonNull String b64,
                                     @NonNull List<String> urls,
                                     @NonNull List<String> b64List) {
        boolean isVideo = "video".equalsIgnoreCase(mediaType);
        tvDetailVideoBadge.setVisibility(isVideo ? View.VISIBLE : View.GONE);

        if (url.isEmpty() && b64.isEmpty() && urls.isEmpty() && b64List.isEmpty()) {
            cardDetailMedia.setVisibility(View.GONE);
            hsvDetailExtraPhotos.setVisibility(View.GONE);
            return;
        }
        cardDetailMedia.setVisibility(View.VISIBLE);

        String mainUrl = !urls.isEmpty() ? urls.get(0) : url;
        String mainB64 = !b64List.isEmpty() ? b64List.get(0) : b64;
        if (isVideo) {
            int pad = Math.round(64 * getResources().getDisplayMetrics().density);
            ivDetailMedia.setPadding(pad, pad, pad, pad);
            ivDetailMedia.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivDetailMedia.setImageResource(R.drawable.ic_video_outline);
            hsvDetailExtraPhotos.setVisibility(View.GONE);
            return;
        }

        loadMediaIntoView("main_" + docId, mainUrl, mainB64, ivDetailMedia, 1024);

        int count = Math.max(urls.size(), b64List.size());
        if (count <= 1) {
            hsvDetailExtraPhotos.setVisibility(View.GONE);
            return;
        }

        hsvDetailExtraPhotos.setVisibility(View.VISIBLE);
        layoutDetailExtraThumbs.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int sizePx = Math.round(68 * density);
        int gapPx = Math.round(8 * density);
        int cornerPx = Math.round(12 * density);

        for (int i = 0; i < count; i++) {
            final String itemUrl = i < urls.size() ? urls.get(i) : "";
            final String itemB64 = i < b64List.size() ? b64List.get(i) : "";
            final String key = docId + "_detail_thumb_" + i;

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sizePx, sizePx);
            lp.setMarginEnd(gapPx);
            card.setLayoutParams(lp);
            card.setRadius(cornerPx);
            card.setCardElevation(0f);
            card.setStrokeWidth(Math.round(density));
            card.setStrokeColor(0xFFE2E8F0);

            ImageView thumb = new ImageView(this);
            thumb.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            loadMediaIntoView(key, itemUrl, itemB64, thumb, 220);

            card.setOnClickListener(v -> loadMediaIntoView(key + "_hero", itemUrl, itemB64, ivDetailMedia, 1024));
            card.addView(thumb);
            layoutDetailExtraThumbs.addView(card);
        }
    }

    private void bindTrackingTimeline(@NonNull String status,
                                      @NonNull String createdStr,
                                      @NonNull String updatedStr,
                                      @NonNull String department,
                                      @NonNull String trackingNote,
                                      @NonNull String deadline) {
        tvDetailStatus.setText(status);
        tvDetailStep1Sub.setText(createdStr);
        detailDot1.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));

        String normalized = status.trim().toLowerCase(Locale.ROOT);
        if ("resolved".equals(normalized)) {
            tvDetailStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFDCFCE7));
            tvDetailStatus.setTextColor(0xFF15803D);

            detailLine1.setBackgroundColor(COLOR_BLUE);
            detailDot2.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));
            tvDetailStep2Title.setText("Reviewed & Assigned");
            tvDetailStep2Sub.setText("Handled by " + department);

            detailLine2.setBackgroundColor(COLOR_GREEN);
            detailDot3.setBackgroundTintList(ColorStateList.valueOf(COLOR_GREEN));
            tvDetailStep3Title.setText("Resolved");
            tvDetailStep3Sub.setText(!updatedStr.isEmpty()
                    ? "Verified completed • " + updatedStr
                    : "Marked resolved by municipal authority");
        } else if ("in progress".equals(normalized)) {
            tvDetailStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFDBEAFE));
            tvDetailStatus.setTextColor(0xFF1D4ED8);

            detailLine1.setBackgroundColor(COLOR_BLUE);
            detailDot2.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));
            tvDetailStep2Title.setText("In Progress");
            tvDetailStep2Sub.setText("Assigned to " + department
                    + (!updatedStr.isEmpty() ? " • " + updatedStr : ""));

            detailLine2.setBackgroundColor(COLOR_SLATE);
            detailDot3.setBackgroundTintList(ColorStateList.valueOf(COLOR_SLATE));
            tvDetailStep3Title.setText("Resolved");
            tvDetailStep3Sub.setText(!deadline.isEmpty()
                    ? "Target deadline: " + deadline
                    : "Pending final authority verification");
        } else if ("rejected".equals(normalized)) {
            tvDetailStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFFEE2E2));
            tvDetailStatus.setTextColor(0xFFB91C1C);

            detailLine1.setBackgroundColor(COLOR_BLUE);
            detailDot2.setBackgroundTintList(ColorStateList.valueOf(COLOR_BLUE));
            tvDetailStep2Title.setText("Reviewed by Department");
            tvDetailStep2Sub.setText(department);

            detailLine2.setBackgroundColor(COLOR_RED);
            detailDot3.setBackgroundTintList(ColorStateList.valueOf(COLOR_RED));
            tvDetailStep3Title.setText("Rejected");
            tvDetailStep3Sub.setText(!updatedStr.isEmpty()
                    ? "Closed • " + updatedStr
                    : "Closed by municipal authority");
        } else {
            tvDetailStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFFEF3C7));
            tvDetailStatus.setTextColor(0xFFB45309);

            detailLine1.setBackgroundColor(COLOR_SLATE);
            detailDot2.setBackgroundTintList(ColorStateList.valueOf(COLOR_SLATE));
            tvDetailStep2Title.setText("In Progress");
            tvDetailStep2Sub.setText("Routed to " + department);

            detailLine2.setBackgroundColor(COLOR_SLATE);
            detailDot3.setBackgroundTintList(ColorStateList.valueOf(COLOR_SLATE));
            tvDetailStep3Title.setText("Resolved");
            tvDetailStep3Sub.setText("Awaiting field assignment");
        }

        if (!trackingNote.isEmpty() || !deadline.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            if (!trackingNote.isEmpty()) {
                sb.append("Authority Note: ").append(trackingNote);
            }
            if (!deadline.isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("Target Completion: ").append(deadline);
            }
            tvDetailTrackingNote.setText(sb.toString());
            cardDetailTrackingNote.setVisibility(View.VISIBLE);
        } else {
            cardDetailTrackingNote.setVisibility(View.GONE);
        }
    }

    private void confirmDelete(@NonNull String complaintId) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Request?")
                .setMessage("Are you sure you want to permanently delete complaint "
                        + complaintId
                        + "? This action cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> deleteComplaint())
                .show();
    }

    private void deleteComplaint() {
        progressDetail.setVisibility(View.VISIBLE);
        btnDetailDelete.setEnabled(false);
        firestore.collection("issues")
                .document(docId)
                .delete()
                .addOnSuccessListener(unused -> {
                    deleteStorageBestEffort();
                    Toast.makeText(this, "Complaint deleted", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    progressDetail.setVisibility(View.GONE);
                    btnDetailDelete.setEnabled(true);
                    String msg = e.getLocalizedMessage() != null
                            ? e.getLocalizedMessage()
                            : "Could not delete complaint";
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                });
    }

    private void deleteStorageBestEffort() {
        Set<String> urls = new LinkedHashSet<>(mediaUrls);
        if (!primaryMediaUrl.isEmpty()) {
            urls.add(primaryMediaUrl);
        }
        FirebaseStorage storage = FirebaseStorage.getInstance();
        for (String url : urls) {
            if (url.startsWith("http")) {
                try {
                    storage.getReferenceFromUrl(url).delete();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void openMaps(double lat, double lng, @NonNull String label) {
        String uri = String.format(
                Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                lat, lng, lat, lng, Uri.encode(label)
        );
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        if (intent.resolveActivity(getPackageManager()) != null) {
            startActivity(intent);
        } else {
            Toast.makeText(this, "No maps app installed", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadMediaIntoView(@NonNull String key,
                                   @Nullable String url,
                                   @Nullable String base64,
                                   @NonNull ImageView target,
                                   int maxDim) {
        target.setTag(key);
        if (base64 != null && !base64.isEmpty()) {
            executor.execute(() -> {
                Bitmap bmp = decodeBase64(base64, maxDim);
                if (bmp != null) {
                    mainHandler.post(() -> {
                        if (key.equals(target.getTag())) {
                            target.setPadding(0, 0, 0, 0);
                            target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            target.setImageBitmap(bmp);
                        }
                    });
                }
            });
            return;
        }
        if (url != null && !url.isEmpty()) {
            executor.execute(() -> {
                Bitmap bmp = downloadBitmap(url, maxDim);
                if (bmp != null) {
                    mainHandler.post(() -> {
                        if (key.equals(target.getTag())) {
                            target.setPadding(0, 0, 0, 0);
                            target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            target.setImageBitmap(bmp);
                        }
                    });
                }
            });
        }
    }

    @Nullable
    private static Bitmap decodeBase64(@NonNull String base64, int maxDim) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            return decodeSampledBytes(bytes, maxDim);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private static Bitmap downloadBitmap(@NonNull String urlString, int maxDim) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.connect();
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192];
                int n;
                while ((n = is.read(chunk)) != -1) {
                    buf.write(chunk, 0, n);
                }
                return decodeSampledBytes(buf.toByteArray(), maxDim);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    @Nullable
    private static Bitmap decodeSampledBytes(@NonNull byte[] bytes, int maxDim) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        int sample = 1;
        while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) {
            sample *= 2;
        }
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    @NonNull
    private static String resolveUploaderName(@NonNull DocumentSnapshot doc) {
        String name = firstNonEmpty(
                doc.getString("userName"),
                doc.getString("reporterName"),
                doc.getString("reporterLabel")
        );
        if (!name.isEmpty()) {
            return name;
        }
        String email = safeString(doc.getString("userEmail"), "");
        if (!email.isEmpty()) {
            int at = email.indexOf('@');
            if (at > 0) {
                return email.substring(0, at);
            }
        }
        return "Citizen";
    }

    @NonNull
    private static String resolveDepartment(@NonNull DocumentSnapshot doc, @NonNull String category) {
        String dept = firstNonEmpty(
                doc.getString("assignedDepartment"),
                doc.getString("departmentName"),
                doc.getString("department"),
                doc.getString("departmentId")
        );
        if (!dept.isEmpty()) return dept;
        Object aiObj = doc.get("aiAnalysis");
        if (aiObj instanceof Map<?, ?>) {
            Object rec = ((Map<?, ?>) aiObj).get("recommendedDepartment");
            if (rec instanceof String && !((String) rec).trim().isEmpty()) {
                return ((String) rec).trim();
            }
        }
        String lower = category.toLowerCase(Locale.ROOT);
        if (lower.contains("water") || lower.contains("drain")) return "Storm Water & Drainage Dept";
        if (lower.contains("light")) return "Street Lighting Dept";
        if (lower.contains("garbage")) return "Solid Waste Management Dept";
        return "Roads & Public Works Dept";
    }

    @NonNull
    private static String resolveDeadline(@NonNull DocumentSnapshot doc) {
        Object raw = doc.get("deadline");
        if (raw == null) raw = doc.get("repairDeadline");
        if (raw instanceof Timestamp) {
            return new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(((Timestamp) raw).toDate());
        }
        if (raw instanceof String) return ((String) raw).trim();
        return "";
    }

    @NonNull
    private static String normalizeStatus(@NonNull String rawStatus) {
        String lower = rawStatus.trim().toLowerCase(Locale.ROOT);
        if ("in_progress".equals(lower) || "in progress".equals(lower)) return "In Progress";
        if ("resolved".equals(lower) || "completed".equals(lower) || "closed".equals(lower)) return "Resolved";
        if ("rejected".equals(lower)) return "Rejected";
        return "Pending";
    }

    @NonNull
    private static List<String> extractStringList(@Nullable Object raw) {
        List<String> list = new ArrayList<>();
        if (raw instanceof List<?>) {
            for (Object item : (List<?>) raw) {
                if (item instanceof String && !((String) item).trim().isEmpty()) {
                    list.add(((String) item).trim());
                }
            }
        }
        return list;
    }

    @NonNull
    private static String safeString(@Nullable String v, @NonNull String fallback) {
        return v != null && !v.trim().isEmpty() ? v.trim() : fallback;
    }

    @NonNull
    private static String firstNonEmpty(@Nullable String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.trim().isEmpty()) return c.trim();
        }
        return "";
    }

    private void hideSystemNavigationBar() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        );
        controller.hide(WindowInsetsCompat.Type.navigationBars());
    }

    @Override
    protected void onDestroy() {
        if (issueListener != null) {
            issueListener.remove();
            issueListener = null;
        }
        executor.shutdownNow();
        super.onDestroy();
    }
}

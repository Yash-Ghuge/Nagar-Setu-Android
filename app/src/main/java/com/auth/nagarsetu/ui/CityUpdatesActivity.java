package com.auth.nagarsetu.ui;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.fragments.CityUpdatesAdapter;
import com.auth.nagarsetu.ui.model.CityUpdate;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen City Updates feed displaying all municipal announcements published by departments.
 */
public class CityUpdatesActivity extends AppCompatActivity {

    private TextView tvCountBadge;
    private ChipGroup cgFilter;
    private RecyclerView rvUpdates;
    private ProgressBar progressUpdates;
    private View layoutEmpty;
    private TextView tvEmptyTitle;
    private TextView tvEmptySubtitle;

    private CityUpdatesAdapter adapter;
    private final List<CityUpdate> allUpdates = new ArrayList<>();
    private String selectedDeptFilter = "All";

    private FirebaseFirestore firestore;
    private ListenerRegistration listener;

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
        setContentView(R.layout.activity_city_updates);
        hideSystemNavigationBar();

        View root = findViewById(R.id.cityUpdatesRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });

        findViewById(R.id.btnUpdatesBack).setOnClickListener(v -> finish());
        tvCountBadge = findViewById(R.id.tvUpdatesCountBadge);
        cgFilter = findViewById(R.id.cgUpdatesFilter);
        rvUpdates = findViewById(R.id.rvCityUpdates);
        progressUpdates = findViewById(R.id.progressCityUpdates);
        layoutEmpty = findViewById(R.id.layoutUpdatesEmpty);
        tvEmptyTitle = findViewById(R.id.tvUpdatesEmptyTitle);
        tvEmptySubtitle = findViewById(R.id.tvUpdatesEmptySubtitle);

        adapter = new CityUpdatesAdapter(update -> CityUpdateDetailActivity.start(this, update));
        rvUpdates.setLayoutManager(new LinearLayoutManager(this));
        rvUpdates.setItemViewCacheSize(12);
        rvUpdates.setAdapter(adapter);

        cgFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                selectedDeptFilter = "All";
            } else {
                Chip chip = group.findViewById(checkedIds.get(0));
                selectedDeptFilter = chip != null ? chip.getText().toString().trim() : "All";
            }
            applyFilter();
        });

        firestore = FirebaseFirestore.getInstance();
        subscribeToUpdates();
    }

    private void subscribeToUpdates() {
        progressUpdates.setVisibility(View.VISIBLE);
        layoutEmpty.setVisibility(View.GONE);

        listener = firestore.collection("city_updates")
                .addSnapshotListener((snapshots, error) -> {
                    progressUpdates.setVisibility(View.GONE);
                    if (error != null) {
                        Toast.makeText(this, "Could not load city updates", Toast.LENGTH_SHORT).show();
                        showEmpty("Unable to load updates", "Please check your internet connection.");
                        return;
                    }

                    allUpdates.clear();
                    if (snapshots != null) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            Boolean active = doc.getBoolean("active");
                            if (active != null && !active) {
                                continue;
                            }
                            allUpdates.add(parseUpdate(doc));
                        }
                    }

                    Collections.sort(allUpdates, (a, b) -> Long.compare(b.getCreatedAtMs(), a.getCreatedAtMs()));
                    int total = allUpdates.size();
                    tvCountBadge.setText(total == 1 ? "1 update" : total + " updates");
                    applyFilter();
                });
    }

    private void applyFilter() {
        List<CityUpdate> filtered = new ArrayList<>();
        String filterLower = selectedDeptFilter.toLowerCase(Locale.ROOT);
        for (CityUpdate update : allUpdates) {
            if ("All".equalsIgnoreCase(selectedDeptFilter)
                    || update.getDepartment().toLowerCase(Locale.ROOT).contains(filterLower)
                    || update.getDepartmentId().toLowerCase(Locale.ROOT).contains(filterLower)) {
                filtered.add(update);
            }
        }

        adapter.submitList(filtered);
        if (filtered.isEmpty()) {
            rvUpdates.setVisibility(View.GONE);
            if (allUpdates.isEmpty()) {
                showEmpty("No city updates yet", "Department announcements and municipal notices will appear here.");
            } else {
                showEmpty("No " + selectedDeptFilter + " updates", "No bulletins found for this department yet.");
            }
        } else {
            layoutEmpty.setVisibility(View.GONE);
            rvUpdates.setVisibility(View.VISIBLE);
        }
    }

    private void showEmpty(@NonNull String title, @NonNull String subtitle) {
        tvEmptyTitle.setText(title);
        tvEmptySubtitle.setText(subtitle);
        layoutEmpty.setVisibility(View.VISIBLE);
    }

    @NonNull
    public static CityUpdate parseUpdate(@NonNull DocumentSnapshot doc) {
        String title = safeString(doc.getString("title"), "Municipal Update");
        String message = safeString(doc.getString("message"), "");
        String department = safeString(doc.getString("department"), "Municipal Authority");
        String departmentId = safeString(doc.getString("departmentId"), "");
        String area = safeString(doc.getString("area"), "");
        String priority = safeString(doc.getString("priority"), "Normal");
        String createdByName = safeString(doc.getString("createdByName"), "");

        String imageUrl = "";
        String imageBase64 = "";
        String[] candidateFields = {
                "imageUrl", "photoUrl", "mediaUrl", "image", "photo",
                "thumbnailUrl", "attachmentUrl", "imageBase64", "photoBase64", "mediaBase64"
        };
        for (String field : candidateFields) {
            Object raw = doc.get(field);
            if (!(raw instanceof String)) {
                continue;
            }
            String val = ((String) raw).trim();
            if (val.isEmpty()) {
                continue;
            }
            if (val.startsWith("http://") || val.startsWith("https://") || val.startsWith("gs://")) {
                if (imageUrl.isEmpty()) {
                    imageUrl = val;
                }
            } else if (imageBase64.isEmpty()) {
                imageBase64 = val;
            }
        }

        if (imageUrl.isEmpty() && imageBase64.isEmpty()) {
            String fromList = firstStringFromList(doc.get("mediaUrls"), doc.get("images"), doc.get("photos"));
            if (!fromList.isEmpty()) {
                if (fromList.startsWith("http://") || fromList.startsWith("https://") || fromList.startsWith("gs://")) {
                    imageUrl = fromList;
                } else {
                    imageBase64 = fromList;
                }
            }
        }

        Timestamp ts = doc.getTimestamp("createdAt");
        long createdAtMs = ts != null ? ts.toDate().getTime() : 0L;

        return new CityUpdate(
                doc.getId(),
                title,
                message,
                department,
                departmentId,
                area,
                priority,
                createdByName,
                imageUrl,
                imageBase64,
                createdAtMs
        );
    }

    @NonNull
    private static String firstStringFromList(@Nullable Object... candidates) {
        if (candidates == null) {
            return "";
        }
        for (Object obj : candidates) {
            if (obj instanceof List<?>) {
                for (Object item : (List<?>) obj) {
                    if (item instanceof String && !((String) item).trim().isEmpty()) {
                        return ((String) item).trim();
                    }
                }
            }
        }
        return "";
    }

    @NonNull
    private static String safeString(@Nullable String val, @NonNull String fallback) {
        return val != null && !val.trim().isEmpty() ? val.trim() : fallback;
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
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        super.onDestroy();
    }
}

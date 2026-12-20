package com.auth.nagarsetu.ui.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.IssueDetailActivity;
import com.auth.nagarsetu.ui.model.CitizenIssue;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Explore tab displaying all citizen-submitted civic reports across the city
 * with real-time Firestore tracking, status metrics, search, and step-by-step progress timeline.
 */
public class ExploreFragment extends Fragment {

    private static final int COLOR_BLUE = 0xFF2563EB;
    private static final int COLOR_GREEN = 0xFF16A34A;
    private static final int COLOR_RED = 0xFFDC2626;
    private static final int COLOR_SLATE = 0xFFCBD5E1;

    private TextView tvExploreCountBadge;
    private TextView tvCountPending;
    private TextView tvCountInProgress;
    private TextView tvCountResolved;
    private EditText etExploreSearch;
    private ImageView btnClearExploreSearch;
    private ChipGroup cgExploreFilter;
    private RecyclerView rvExploreIssues;
    private ProgressBar progressExplore;
    private View layoutExploreEmpty;
    private TextView tvExploreEmptyTitle;
    private TextView tvExploreEmptySubtitle;
    private MaterialButton btnExploreAction;

    private ExploreIssuesAdapter adapter;
    private final List<CitizenIssue> allReports = new ArrayList<>();
    private String selectedStatus = "All";
    private String searchQuery = "";

    private FirebaseAuth firebaseAuth;
    private FirebaseFirestore firestore;
    private ListenerRegistration reportsListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_explore, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        tvExploreCountBadge = view.findViewById(R.id.tvExploreCountBadge);
        tvCountPending = view.findViewById(R.id.tvCountPending);
        tvCountInProgress = view.findViewById(R.id.tvCountInProgress);
        tvCountResolved = view.findViewById(R.id.tvCountResolved);
        etExploreSearch = view.findViewById(R.id.etExploreSearch);
        btnClearExploreSearch = view.findViewById(R.id.btnClearExploreSearch);
        cgExploreFilter = view.findViewById(R.id.cgExploreFilter);
        rvExploreIssues = view.findViewById(R.id.rvExploreIssues);
        progressExplore = view.findViewById(R.id.progressExplore);
        layoutExploreEmpty = view.findViewById(R.id.layoutExploreEmpty);
        tvExploreEmptyTitle = view.findViewById(R.id.tvExploreEmptyTitle);
        tvExploreEmptySubtitle = view.findViewById(R.id.tvExploreEmptySubtitle);
        btnExploreAction = view.findViewById(R.id.btnExploreAction);

        FirebaseUser currentUser = firebaseAuth.getCurrentUser();
        String uid = currentUser != null ? currentUser.getUid() : "";
        adapter = new ExploreIssuesAdapter(uid, this::openIssueDetailScreen);
        rvExploreIssues.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvExploreIssues.setItemViewCacheSize(12);
        rvExploreIssues.setAdapter(adapter);

        setupSearchAndFilters();
        view.findViewById(R.id.cardStatPending).setOnClickListener(v -> toggleFilterChip(R.id.chipExplorePending));
        view.findViewById(R.id.cardStatProgress).setOnClickListener(v -> toggleFilterChip(R.id.chipExploreProgress));
        view.findViewById(R.id.cardStatResolved).setOnClickListener(v -> toggleFilterChip(R.id.chipExploreResolved));
        btnExploreAction.setOnClickListener(v -> subscribeToAllReports());

        subscribeToAllReports();
    }

    private void setupSearchAndFilters() {
        etExploreSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                btnClearExploreSearch.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnClearExploreSearch.setOnClickListener(v -> etExploreSearch.setText(""));

        cgExploreFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                selectedStatus = "All";
            } else {
                Chip chip = group.findViewById(checkedIds.get(0));
                selectedStatus = chip != null ? chip.getText().toString().trim() : "All";
            }
            applyFilters();
        });
    }

    private void toggleFilterChip(int chipId) {
        if (cgExploreFilter.getCheckedChipId() == chipId) {
            cgExploreFilter.check(R.id.chipExploreAll);
        } else {
            cgExploreFilter.check(chipId);
        }
    }

    private void subscribeToAllReports() {
        if (reportsListener != null) {
            reportsListener.remove();
            reportsListener = null;
        }

        FirebaseUser currentUser = firebaseAuth.getCurrentUser();
        if (currentUser == null) {
            showEmptyState(
                    "Sign in required",
                    "Please log in to view community reports and repair tracking."
            );
            return;
        }

        progressExplore.setVisibility(View.VISIBLE);
        layoutExploreEmpty.setVisibility(View.GONE);

        reportsListener = firestore.collection("issues")
                .addSnapshotListener((snapshots, error) -> {
                    if (!isAdded()) {
                        return;
                    }
                    progressExplore.setVisibility(View.GONE);

                    if (error != null) {
                        allReports.clear();
                        updateMetrics();
                        rvExploreIssues.setVisibility(View.GONE);
                        if (error.getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            showEmptyState(
                                    "Firestore read permission needed",
                                    "Update Firestore Security Rules to allow signed-in users to read community issues."
                            );
                        } else {
                            showEmptyState(
                                    "Unable to load reports",
                                    "Check your internet connection and tap Refresh."
                            );
                        }
                        return;
                    }

                    allReports.clear();
                    if (snapshots != null) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            allReports.add(parseIssue(doc));
                        }
                    }

                    Collections.sort(allReports, (a, b) -> Long.compare(b.getCreatedAtMs(), a.getCreatedAtMs()));
                    updateMetrics();
                    applyFilters();
                });
    }

    @NonNull
    private CitizenIssue parseIssue(@NonNull DocumentSnapshot doc) {
        String complaintId = safeString(doc.getString("complaintId"), doc.getId());
        String category = safeString(doc.getString("category"), "Civic Issue");
        String description = safeString(doc.getString("description"), "No description provided");
        String mediaUrl = safeString(doc.getString("mediaUrl"), "");
        String mediaBase64 = safeString(doc.getString("mediaBase64"), "");
        String mediaType = safeString(doc.getString("mediaType"), "image");
        Double lat = doc.getDouble("latitude");
        Double lng = doc.getDouble("longitude");
        String address = safeString(doc.getString("address"), "");
        String status = normalizeStatus(safeString(doc.getString("status"), "Pending"));

        Timestamp createdTs = doc.getTimestamp("createdAt");
        long createdAtMs = createdTs != null ? createdTs.toDate().getTime() : 0L;

        Timestamp updatedTs = doc.getTimestamp("updatedAt");
        long updatedAtMs = updatedTs != null ? updatedTs.toDate().getTime() : createdAtMs;

        String userId = safeString(doc.getString("userId"), "");
        String reporterLabel = resolveReporterLabel(doc);
        String department = resolveDepartment(doc, category);
        String trackingNote = firstNonEmpty(
                doc.getString("remarks"),
                doc.getString("adminRemarks"),
                doc.getString("officerRemarks"),
                doc.getString("resolutionNote"),
                doc.getString("statusNote"),
                doc.getString("notes")
        );
        String deadline = resolveDeadline(doc);
        List<String> mediaUrls = extractStringList(doc.get("mediaUrls"));
        List<String> mediaBase64List = extractStringList(doc.get("mediaBase64List"));

        return new CitizenIssue(
                doc.getId(),
                complaintId,
                category,
                description,
                mediaUrl,
                mediaBase64,
                mediaType,
                lat != null ? lat : 0.0,
                lng != null ? lng : 0.0,
                address,
                status,
                createdAtMs,
                userId,
                reporterLabel,
                updatedAtMs,
                department,
                trackingNote,
                deadline,
                mediaUrls,
                mediaBase64List
        );
    }

    @NonNull
    private static List<String> extractStringList(@Nullable Object raw) {
        List<String> result = new ArrayList<>();
        if (raw instanceof List<?>) {
            for (Object item : (List<?>) raw) {
                if (item instanceof String && !((String) item).trim().isEmpty()) {
                    result.add(((String) item).trim());
                }
            }
        }
        return result;
    }

    @NonNull
    private String resolveReporterLabel(@NonNull DocumentSnapshot doc) {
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
    private String resolveDepartment(@NonNull DocumentSnapshot doc, @NonNull String category) {
        String dept = firstNonEmpty(
                doc.getString("assignedDepartment"),
                doc.getString("departmentName"),
                doc.getString("department"),
                doc.getString("departmentId")
        );
        if (!dept.isEmpty()) {
            return dept;
        }
        Object aiObj = doc.get("aiAnalysis");
        if (aiObj instanceof Map<?, ?>) {
            Object rec = ((Map<?, ?>) aiObj).get("recommendedDepartment");
            if (rec instanceof String && !((String) rec).trim().isEmpty()) {
                return ((String) rec).trim();
            }
        }
        String lower = category.toLowerCase(Locale.ROOT);
        if (lower.contains("water") || lower.contains("drain")) {
            return "Storm Water & Drainage Dept";
        }
        if (lower.contains("light")) {
            return "Street Lighting Dept";
        }
        if (lower.contains("garbage")) {
            return "Solid Waste Management Dept";
        }
        return "Roads & Public Works Dept";
    }

    @NonNull
    private String resolveDeadline(@NonNull DocumentSnapshot doc) {
        Object raw = doc.get("deadline");
        if (raw == null) {
            raw = doc.get("repairDeadline");
        }
        if (raw instanceof Timestamp) {
            SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
            return fmt.format(((Timestamp) raw).toDate());
        }
        if (raw instanceof String) {
            return ((String) raw).trim();
        }
        return "";
    }

    @NonNull
    private String normalizeStatus(@NonNull String rawStatus) {
        String lower = rawStatus.trim().toLowerCase(Locale.ROOT);
        if ("in_progress".equals(lower) || "in progress".equals(lower)) {
            return "In Progress";
        }
        if ("resolved".equals(lower) || "completed".equals(lower) || "closed".equals(lower)) {
            return "Resolved";
        }
        if ("rejected".equals(lower)) {
            return "Rejected";
        }
        return "Pending";
    }

    private void updateMetrics() {
        int pending = 0;
        int inProgress = 0;
        int resolved = 0;

        for (CitizenIssue issue : allReports) {
            String status = issue.getStatus().toLowerCase(Locale.ROOT);
            if ("resolved".equals(status)) {
                resolved++;
            } else if ("in progress".equals(status)) {
                inProgress++;
            } else if (!"rejected".equals(status)) {
                pending++;
            }
        }

        tvCountPending.setText(String.valueOf(pending));
        tvCountInProgress.setText(String.valueOf(inProgress));
        tvCountResolved.setText(String.valueOf(resolved));
        int total = allReports.size();
        tvExploreCountBadge.setText(total == 1 ? "1 report" : total + " reports");
    }

    private void applyFilters() {
        List<CitizenIssue> filtered = new ArrayList<>();
        for (CitizenIssue issue : allReports) {
            boolean matchesStatus = "All".equalsIgnoreCase(selectedStatus)
                    || issue.getStatus().equalsIgnoreCase(selectedStatus);
            boolean matchesSearch = searchQuery.isEmpty()
                    || issue.getComplaintId().toLowerCase(Locale.ROOT).contains(searchQuery)
                    || issue.getCategory().toLowerCase(Locale.ROOT).contains(searchQuery)
                    || issue.getReporterLabel().toLowerCase(Locale.ROOT).contains(searchQuery)
                    || issue.getDescription().toLowerCase(Locale.ROOT).contains(searchQuery)
                    || issue.getAddress().toLowerCase(Locale.ROOT).contains(searchQuery)
                    || issue.getDepartment().toLowerCase(Locale.ROOT).contains(searchQuery);
            if (matchesStatus && matchesSearch) {
                filtered.add(issue);
            }
        }

        adapter.submitList(filtered);

        if (filtered.isEmpty()) {
            rvExploreIssues.setVisibility(View.GONE);
            if (allReports.isEmpty()) {
                showEmptyState(
                        "No community reports yet",
                        "Submitted citizen reports will appear here with live repair tracking."
                );
            } else {
                showEmptyState(
                        "No matching reports",
                        "Try clearing your search or switching status filter."
                );
            }
        } else {
            layoutExploreEmpty.setVisibility(View.GONE);
            rvExploreIssues.setVisibility(View.VISIBLE);
        }
    }

    private void showEmptyState(@NonNull String title, @NonNull String subtitle) {
        tvExploreEmptyTitle.setText(title);
        tvExploreEmptySubtitle.setText(subtitle);
        layoutExploreEmpty.setVisibility(View.VISIBLE);
    }

    private void openIssueDetailScreen(@NonNull CitizenIssue issue) {
        Intent intent = new Intent(requireContext(), IssueDetailActivity.class);
        intent.putExtra(IssueDetailActivity.EXTRA_DOC_ID, issue.getDocumentId());
        intent.putExtra(IssueDetailActivity.EXTRA_COMPLAINT_ID, issue.getComplaintId());
        intent.putExtra(IssueDetailActivity.EXTRA_CATEGORY, issue.getCategory());
        intent.putExtra(IssueDetailActivity.EXTRA_STATUS, issue.getStatus());
        intent.putExtra(IssueDetailActivity.EXTRA_REPORTER, issue.getReporterLabel());
        startActivity(intent);
    }

    @NonNull
    private static String safeString(@Nullable String value, @NonNull String fallback) {
        return value != null && !value.trim().isEmpty() ? value.trim() : fallback;
    }

    @NonNull
    private static String firstNonEmpty(@Nullable String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.trim().isEmpty()) {
                return c.trim();
            }
        }
        return "";
    }

    @Override
    public void onDestroyView() {
        if (reportsListener != null) {
            reportsListener.remove();
            reportsListener = null;
        }
        if (adapter != null) {
            adapter.shutdown();
        }
        super.onDestroyView();
    }
}

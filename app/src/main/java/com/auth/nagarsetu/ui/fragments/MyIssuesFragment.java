package com.auth.nagarsetu.ui.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.CitizenBottomNavigationView.Destination;
import com.auth.nagarsetu.ui.CitizenHomeFragment;
import com.auth.nagarsetu.ui.IssueDetailActivity;
import com.auth.nagarsetu.ui.model.CitizenIssue;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Displays all complaints submitted by the currently signed-in citizen in real time.
 */
public class MyIssuesFragment extends Fragment {

    private TextView tvIssuesSummary;
    private ChipGroup cgIssueFilter;
    private RecyclerView rvMyIssues;
    private ProgressBar progressMyIssues;
    private View layoutIssuesEmpty;
    private TextView tvIssuesEmptyTitle;
    private TextView tvIssuesEmptySubtitle;

    private MyIssuesAdapter adapter;
    private final List<CitizenIssue> allIssues = new ArrayList<>();
    private String selectedFilter = "All";

    private FirebaseAuth firebaseAuth;
    private FirebaseFirestore firestore;
    private ListenerRegistration issuesListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_my_issues, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        tvIssuesSummary = view.findViewById(R.id.tvIssuesSummary);
        cgIssueFilter = view.findViewById(R.id.cgIssueFilter);
        rvMyIssues = view.findViewById(R.id.rvMyIssues);
        progressMyIssues = view.findViewById(R.id.progressMyIssues);
        layoutIssuesEmpty = view.findViewById(R.id.layoutIssuesEmpty);
        tvIssuesEmptyTitle = view.findViewById(R.id.tvIssuesEmptyTitle);
        tvIssuesEmptySubtitle = view.findViewById(R.id.tvIssuesEmptySubtitle);

        adapter = new MyIssuesAdapter(this::openIssueDetailScreen);
        rvMyIssues.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvMyIssues.setItemViewCacheSize(12);
        rvMyIssues.setAdapter(adapter);

        view.findViewById(R.id.btnEmptyReportIssue).setOnClickListener(v -> {
            Fragment parent = getParentFragment();
            if (parent instanceof CitizenHomeFragment) {
                ((CitizenHomeFragment) parent).openDestination(Destination.REPORT);
            }
        });

        cgIssueFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                selectedFilter = "All";
            } else {
                Chip chip = group.findViewById(checkedIds.get(0));
                selectedFilter = chip != null ? chip.getText().toString().trim() : "All";
            }
            applyFilter();
        });

        subscribeToUserIssues();
    }

    private void subscribeToUserIssues() {
        FirebaseUser currentUser = firebaseAuth.getCurrentUser();
        if (currentUser == null) {
            tvIssuesSummary.setText("Sign in to view your complaints");
            showEmptyState("Not signed in", "Please log in to view your submitted complaints.");
            return;
        }

        progressMyIssues.setVisibility(View.VISIBLE);
        layoutIssuesEmpty.setVisibility(View.GONE);

        issuesListener = firestore.collection("issues")
                .whereEqualTo("userId", currentUser.getUid())
                .addSnapshotListener((snapshots, error) -> {
                    if (!isAdded()) {
                        return;
                    }
                    progressMyIssues.setVisibility(View.GONE);

                    if (error != null) {
                        Toast.makeText(requireContext(), "Could not load your issues", Toast.LENGTH_SHORT).show();
                        showEmptyState("Unable to load issues", "Please check your connection and try again.");
                        return;
                    }

                    allIssues.clear();
                    if (snapshots != null) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            allIssues.add(parseIssue(doc));
                        }
                    }

                    Collections.sort(allIssues, (a, b) -> Long.compare(b.getCreatedAtMs(), a.getCreatedAtMs()));
                    updateSummaryText();
                    applyFilter();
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
        String status = safeString(doc.getString("status"), "Pending");

        Timestamp ts = doc.getTimestamp("createdAt");
        long createdAtMs = ts != null ? ts.toDate().getTime() : 0L;
        String userId = safeString(doc.getString("userId"), "");
        String reporter = safeString(doc.getString("userName"), "You");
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
                reporter,
                createdAtMs,
                "",
                "",
                "",
                mediaUrls,
                mediaBase64List
        );
    }

    @NonNull
    private List<String> extractStringList(@Nullable Object raw) {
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

    private void updateSummaryText() {
        int count = allIssues.size();
        if (count == 0) {
            tvIssuesSummary.setText("No submitted complaints yet");
        } else if (count == 1) {
            tvIssuesSummary.setText("1 submitted complaint");
        } else {
            tvIssuesSummary.setText(count + " submitted complaints");
        }
    }

    private void applyFilter() {
        List<CitizenIssue> filtered = new ArrayList<>();
        for (CitizenIssue issue : allIssues) {
            if ("All".equalsIgnoreCase(selectedFilter)
                    || issue.getStatus().equalsIgnoreCase(selectedFilter)) {
                filtered.add(issue);
            }
        }

        adapter.submitList(filtered);

        if (filtered.isEmpty()) {
            rvMyIssues.setVisibility(View.GONE);
            if (allIssues.isEmpty()) {
                showEmptyState(
                        "No issues reported yet",
                        "Tap Report an Issue to submit your first road complaint."
                );
            } else {
                showEmptyState(
                        "No " + selectedFilter + " issues",
                        "Complaints with status \"" + selectedFilter + "\" will appear here."
                );
            }
        } else {
            layoutIssuesEmpty.setVisibility(View.GONE);
            rvMyIssues.setVisibility(View.VISIBLE);
        }
    }

    private void showEmptyState(@NonNull String title, @NonNull String subtitle) {
        tvIssuesEmptyTitle.setText(title);
        tvIssuesEmptySubtitle.setText(subtitle);
        layoutIssuesEmpty.setVisibility(View.VISIBLE);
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
    private String safeString(@Nullable String value, @NonNull String fallback) {
        return value != null && !value.trim().isEmpty() ? value.trim() : fallback;
    }

    @Override
    public void onDestroyView() {
        if (issuesListener != null) {
            issuesListener.remove();
            issuesListener = null;
        }
        if (adapter != null) {
            adapter.shutdown();
        }
        super.onDestroyView();
    }
}

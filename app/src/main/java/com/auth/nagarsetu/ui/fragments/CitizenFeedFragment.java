package com.auth.nagarsetu.ui.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.CitizenBottomNavigationView.Destination;
import com.auth.nagarsetu.ui.CitizenHomeFragment;
import com.auth.nagarsetu.ui.CityUpdateDetailActivity;
import com.auth.nagarsetu.ui.CityUpdatesActivity;
import com.auth.nagarsetu.ui.ContactAuthorityActivity;
import com.auth.nagarsetu.ui.model.CityUpdate;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Clean minimal Material Design 3 Blue-themed Home tab for Nagar Setu citizens.
 */
public class CitizenFeedFragment extends Fragment {

    private static final int COLOR_PRIMARY_BLUE = 0xFF2563EB;
    private static final String PREF_PREFIX = "nagar_setu_profile_";
    private static final String KEY_NAME = "name";

    private static final int MAX_HOME_CITY_UPDATES = 4;

    private TextView tvHomeGreeting;
    private TextView tvHomeUserName;
    private View tvViewAllCityUpdates;
    private LinearLayout layoutCityUpdatesList;
    private View cardCityUpdateEmpty;
    private MaterialButton btnMoreCityUpdates;
    private ListenerRegistration cityUpdatesListener;
    private boolean hasSyncedCloudName = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_citizen_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvHomeGreeting = view.findViewById(R.id.tvHomeGreeting);
        tvHomeUserName = view.findViewById(R.id.tvHomeUserName);
        tvViewAllCityUpdates = view.findViewById(R.id.tvViewAllCityUpdates);
        layoutCityUpdatesList = view.findViewById(R.id.layoutCityUpdatesList);
        cardCityUpdateEmpty = view.findViewById(R.id.cardCityUpdate);
        btnMoreCityUpdates = view.findViewById(R.id.btnMoreCityUpdates);

        tvHomeGreeting.setText(getTimeBasedGreeting());
        loadUserName();

        TextView tvHeroTitle = view.findViewById(R.id.tvHeroTitle);
        SpannableString heroSpannable = new SpannableString("Together for a\nBetter City");
        int betterStart = "Together for a\n".length();
        heroSpannable.setSpan(
                new ForegroundColorSpan(COLOR_PRIMARY_BLUE),
                betterStart,
                heroSpannable.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
        tvHeroTitle.setText(heroSpannable);

        setupActions(view);
        subscribeToCityUpdates();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (tvHomeGreeting != null) {
            tvHomeGreeting.setText(getTimeBasedGreeting());
        }
        applyLocalUserName();
    }

    private void applyLocalUserName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            tvHomeUserName.setText("Citizen");
            return;
        }
        String uid = user.getUid();
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(PREF_PREFIX + uid, Context.MODE_PRIVATE);
        String savedName = prefs.getString(KEY_NAME, "");
        String authName = user.getDisplayName() != null ? user.getDisplayName().trim() : "";
        String immediate = !savedName.isEmpty() ? savedName : (!authName.isEmpty() ? authName : "Citizen");
        if (!immediate.contentEquals(tvHomeUserName.getText())) {
            tvHomeUserName.setText(immediate);
        }
    }

    @NonNull
    private String getTimeBasedGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) {
            return "Good Morning";
        }
        if (hour >= 12 && hour < 17) {
            return "Good Afternoon";
        }
        return "Good Evening";
    }

    private void loadUserName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            tvHomeUserName.setText("Citizen");
            return;
        }

        applyLocalUserName();
        if (hasSyncedCloudName) {
            return;
        }
        hasSyncedCloudName = true;
        String uid = user.getUid();
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(PREF_PREFIX + uid, Context.MODE_PRIVATE);

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(doc -> {
                    if (!isAdded() || !doc.exists()) {
                        return;
                    }
                    String cloudName = doc.getString("name");
                    if (cloudName == null || cloudName.trim().isEmpty()) {
                        cloudName = doc.getString("fullName");
                    }
                    if (cloudName != null && !cloudName.trim().isEmpty()) {
                        String trimmed = cloudName.trim();
                        tvHomeUserName.setText(trimmed);
                        prefs.edit().putString(KEY_NAME, trimmed).apply();
                    }
                });
    }

    private void setupActions(@NonNull View view) {
        view.findViewById(R.id.cardReportBanner).setOnClickListener(v -> navigateToTab(Destination.REPORT));

        View.OnClickListener openAllUpdates = v ->
                startActivity(new Intent(requireContext(), CityUpdatesActivity.class));
        cardCityUpdateEmpty.setOnClickListener(openAllUpdates);
        tvViewAllCityUpdates.setOnClickListener(openAllUpdates);
        btnMoreCityUpdates.setOnClickListener(openAllUpdates);

        view.findViewById(R.id.tvViewAllCategories).setOnClickListener(v -> showAllCategoriesDialog());

        view.findViewById(R.id.cardCatRoad).setOnClickListener(v -> openReportForCategory("Road Damage"));
        view.findViewById(R.id.cardCatWater).setOnClickListener(v -> openReportForCategory("Water Logging"));
        view.findViewById(R.id.cardCatHazard).setOnClickListener(v -> openReportForCategory("Safety Hazard"));
        view.findViewById(R.id.cardCatSignboard).setOnClickListener(v -> openReportForCategory("Signboard Issue"));

        view.findViewById(R.id.cardContactAuthority).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ContactAuthorityActivity.class))
        );
    }

    private void showAllCategoriesDialog() {
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        View sheetView = getLayoutInflater().inflate(R.layout.bottom_sheet_all_categories, null);
        sheet.setContentView(sheetView);

        sheetView.findViewById(R.id.sheetCatRoad).setOnClickListener(v -> {
            sheet.dismiss();
            openReportForCategory("Road Damage & Potholes");
        });
        sheetView.findViewById(R.id.sheetCatWater).setOnClickListener(v -> {
            sheet.dismiss();
            openReportForCategory("Water Logging & Drainage");
        });
        sheetView.findViewById(R.id.sheetCatHazard).setOnClickListener(v -> {
            sheet.dismiss();
            openReportForCategory("Safety Hazard & Manholes");
        });
        sheetView.findViewById(R.id.sheetCatSignboard).setOnClickListener(v -> {
            sheet.dismiss();
            openReportForCategory("Signboard & Road Obstacles");
        });

        sheet.show();
    }

    private void openReportForCategory(@NonNull String categoryName) {
        Fragment parent = getParentFragment();
        if (parent instanceof CitizenHomeFragment) {
            ((CitizenHomeFragment) parent).openReportWithCategory(categoryName);
        } else {
            Toast.makeText(requireContext(), "Selected: " + categoryName, Toast.LENGTH_SHORT).show();
            navigateToTab(Destination.REPORT);
        }
    }

    private void navigateToTab(@NonNull Destination destination) {
        Fragment parent = getParentFragment();
        if (parent instanceof CitizenHomeFragment) {
            ((CitizenHomeFragment) parent).openDestination(destination);
        }
    }

    private void subscribeToCityUpdates() {
        if (cityUpdatesListener != null) {
            cityUpdatesListener.remove();
            cityUpdatesListener = null;
        }
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            renderCityUpdatesOnHome(Collections.emptyList());
            return;
        }

        cityUpdatesListener = FirebaseFirestore.getInstance()
                .collection("city_updates")
                .addSnapshotListener((snapshots, error) -> {
                    if (!isAdded()) {
                        return;
                    }
                    if (error != null || snapshots == null) {
                        return;
                    }

                    List<CityUpdate> updates = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        Boolean active = doc.getBoolean("active");
                        if (active != null && !active) {
                            continue;
                        }
                        updates.add(CityUpdatesActivity.parseUpdate(doc));
                    }

                    Collections.sort(updates, (a, b) -> Long.compare(b.getCreatedAtMs(), a.getCreatedAtMs()));
                    renderCityUpdatesOnHome(updates);
                });
    }

    private void renderCityUpdatesOnHome(@NonNull List<CityUpdate> updates) {
        if (layoutCityUpdatesList == null) {
            return;
        }
        layoutCityUpdatesList.removeAllViews();

        if (updates.isEmpty()) {
            layoutCityUpdatesList.setVisibility(View.GONE);
            cardCityUpdateEmpty.setVisibility(View.VISIBLE);
            tvViewAllCityUpdates.setVisibility(View.GONE);
            btnMoreCityUpdates.setVisibility(View.GONE);
            return;
        }

        cardCityUpdateEmpty.setVisibility(View.GONE);
        layoutCityUpdatesList.setVisibility(View.VISIBLE);
        tvViewAllCityUpdates.setVisibility(View.VISIBLE);

        int limit = Math.min(MAX_HOME_CITY_UPDATES, updates.size());
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < limit; i++) {
            CityUpdate item = updates.get(i);
            View cardView = inflater.inflate(R.layout.item_city_update, layoutCityUpdatesList, false);
            CityUpdatesAdapter.bindItemView(cardView, item, this::showCityUpdateDetailDialog);
            layoutCityUpdatesList.addView(cardView);
        }

        if (updates.size() > MAX_HOME_CITY_UPDATES) {
            int remaining = updates.size() - MAX_HOME_CITY_UPDATES;
            btnMoreCityUpdates.setText(String.format(
                    Locale.US,
                    "View %d More City %s",
                    remaining,
                    remaining == 1 ? "Update" : "Updates"
            ));
            btnMoreCityUpdates.setVisibility(View.VISIBLE);
        } else {
            btnMoreCityUpdates.setVisibility(View.GONE);
        }
    }

    private void showCityUpdateDetailDialog(@NonNull CityUpdate update) {
        if (!isAdded()) {
            return;
        }
        CityUpdateDetailActivity.start(requireContext(), update);
    }

    @Override
    public void onDestroyView() {
        if (cityUpdatesListener != null) {
            cityUpdatesListener.remove();
            cityUpdatesListener = null;
        }
        super.onDestroyView();
    }
}

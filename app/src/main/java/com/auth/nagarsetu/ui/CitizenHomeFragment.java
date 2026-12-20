package com.auth.nagarsetu.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.CitizenBottomNavigationView.Destination;
import com.auth.nagarsetu.ui.fragments.CitizenFeedFragment;
import com.auth.nagarsetu.ui.fragments.ExploreFragment;
import com.auth.nagarsetu.ui.fragments.MyIssuesFragment;
import com.auth.nagarsetu.ui.fragments.ProfileFragment;
import com.auth.nagarsetu.ui.fragments.ReportIssueFragment;

/**
 * Citizen Home shell Fragment hosting smooth swipeable {@link ViewPager2} tabs
 * synchronized with {@link CitizenBottomNavigationView}, plus the Report overlay.
 */
public class CitizenHomeFragment extends Fragment {

    private static final String STATE_SELECTED_TAB = "state_selected_tab";
    private static final String STATE_ACTIVE_CONTENT = "state_active_content";
    private static final String TAG_REPORT_FRAGMENT = "citizen_tab_REPORT";

    private ViewPager2 homeViewPager;
    private View homeReportContainer;
    private CitizenBottomNavigationView bottomNav;
    private Destination selectedTab = Destination.HOME;
    private Destination activeContent = Destination.HOME;
    private OnBackPressedCallback backCallback;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_citizen_home_shell, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        View shellRoot = view.findViewById(R.id.citizenHomeShellRoot);
        ViewCompat.setOnApplyWindowInsetsListener(shellRoot, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return windowInsets;
        });

        homeViewPager = view.findViewById(R.id.homeViewPager);
        homeReportContainer = view.findViewById(R.id.homeReportContainer);
        bottomNav = view.findViewById(R.id.citizenBottomNav);

        if (savedInstanceState != null) {
            String savedTab = savedInstanceState.getString(STATE_SELECTED_TAB, Destination.HOME.name());
            String savedContent = savedInstanceState.getString(STATE_ACTIVE_CONTENT, Destination.HOME.name());
            selectedTab = Destination.valueOf(savedTab);
            activeContent = Destination.valueOf(savedContent);
        }

        setupSmoothViewPager();

        bottomNav.setSelectedDestination(selectedTab);
        if (activeContent == Destination.REPORT) {
            showReportOverlay(null, false);
        } else {
            homeViewPager.setCurrentItem(indexFor(selectedTab), false);
            hideReportOverlay(false);
        }

        bottomNav.setOnDestinationSelectedListener(destination -> showDestination(destination, false, null));

        backCallback = new OnBackPressedCallback(shouldInterceptBack()) {
            @Override
            public void handleOnBackPressed() {
                if (activeContent == Destination.REPORT) {
                    showDestination(selectedTab, false, null);
                } else if (selectedTab != Destination.HOME) {
                    bottomNav.setSelectedDestination(Destination.HOME);
                    showDestination(Destination.HOME, false, null);
                } else {
                    setEnabled(false);
                    requireActivity().getOnBackPressedDispatcher().onBackPressed();
                }
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
    }

    private void setupSmoothViewPager() {
        homeViewPager.setAdapter(new CitizenTabsAdapter(this));
        // Keep all 4 main tabs live in memory so horizontal swipes have zero inflation lag
        homeViewPager.setOffscreenPageLimit(3);

        View internalRecycler = homeViewPager.getChildAt(0);
        if (internalRecycler instanceof RecyclerView) {
            RecyclerView rv = (RecyclerView) internalRecycler;
            rv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            rv.setItemViewCacheSize(4);
        }

        homeViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (activeContent == Destination.REPORT) {
                    return;
                }
                Destination destination = destinationFor(position);
                selectedTab = destination;
                activeContent = destination;
                if (bottomNav != null && bottomNav.getSelectedDestination() != destination) {
                    bottomNav.setSelectedDestination(destination);
                }
                if (backCallback != null) {
                    backCallback.setEnabled(shouldInterceptBack());
                }
            }
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SELECTED_TAB, selectedTab.name());
        outState.putString(STATE_ACTIVE_CONTENT, activeContent.name());
    }

    public void openDestination(@NonNull Destination destination) {
        showDestination(destination, false, null);
    }

    public void openReportWithCategory(@NonNull String categoryName) {
        showDestination(Destination.REPORT, false, categoryName);
    }

    private void showDestination(
            @NonNull Destination destination,
            boolean smooth,
            @Nullable String preselectedCategory
    ) {
        if (destination == Destination.REPORT) {
            activeContent = Destination.REPORT;
            showReportOverlay(preselectedCategory, smooth);
        } else {
            selectedTab = destination;
            activeContent = destination;
            hideReportOverlay(smooth);
            int targetIndex = indexFor(destination);
            if (homeViewPager != null && homeViewPager.getCurrentItem() != targetIndex) {
                homeViewPager.setCurrentItem(targetIndex, smooth);
            }
            if (bottomNav != null && bottomNav.getSelectedDestination() != destination) {
                bottomNav.setSelectedDestination(destination);
            }
        }

        if (backCallback != null) {
            backCallback.setEnabled(shouldInterceptBack());
        }
    }

    private void showReportOverlay(@Nullable String preselectedCategory, boolean animate) {
        if (homeViewPager != null) {
            homeViewPager.setUserInputEnabled(false);
        }

        FragmentManager childFm = getChildFragmentManager();
        Fragment existing = childFm.findFragmentByTag(TAG_REPORT_FRAGMENT);
        FragmentTransaction transaction = childFm.beginTransaction();
        transaction.setReorderingAllowed(true);
        if (existing == null) {
            existing = new ReportIssueFragment();
            transaction.add(R.id.homeReportContainer, existing, TAG_REPORT_FRAGMENT);
        } else {
            transaction.show(existing);
        }
        if (preselectedCategory != null
                && !preselectedCategory.trim().isEmpty()
                && existing instanceof ReportIssueFragment) {
            ((ReportIssueFragment) existing).preselectCategory(preselectedCategory);
        }
        transaction.commit();

        if (homeReportContainer != null) {
            homeReportContainer.animate().cancel();
            if (animate) {
                homeReportContainer.setAlpha(0f);
                homeReportContainer.setVisibility(View.VISIBLE);
                homeReportContainer.animate()
                        .alpha(1f)
                        .setDuration(160)
                        .start();
            } else {
                homeReportContainer.setAlpha(1f);
                homeReportContainer.setVisibility(View.VISIBLE);
            }
        }
    }

    private void hideReportOverlay(boolean animate) {
        if (homeViewPager != null) {
            homeViewPager.setUserInputEnabled(true);
        }
        if (homeReportContainer != null && homeReportContainer.getVisibility() == View.VISIBLE) {
            homeReportContainer.animate().cancel();
            if (animate) {
                homeReportContainer.animate()
                        .alpha(0f)
                        .setDuration(140)
                        .withEndAction(() -> {
                            if (homeReportContainer != null && activeContent != Destination.REPORT) {
                                homeReportContainer.setVisibility(View.GONE);
                                homeReportContainer.setAlpha(1f);
                            }
                        })
                        .start();
            } else {
                homeReportContainer.setVisibility(View.GONE);
                homeReportContainer.setAlpha(1f);
            }
        }
    }

    private boolean shouldInterceptBack() {
        return activeContent == Destination.REPORT || selectedTab != Destination.HOME;
    }

    private static int indexFor(@NonNull Destination destination) {
        switch (destination) {
            case EXPLORE:
                return 1;
            case MY_ISSUES:
                return 2;
            case PROFILE:
                return 3;
            case HOME:
            default:
                return 0;
        }
    }

    @NonNull
    private static Destination destinationFor(int position) {
        switch (position) {
            case 1:
                return Destination.EXPLORE;
            case 2:
                return Destination.MY_ISSUES;
            case 3:
                return Destination.PROFILE;
            case 0:
            default:
                return Destination.HOME;
        }
    }

    private static final class CitizenTabsAdapter extends FragmentStateAdapter {

        CitizenTabsAdapter(@NonNull Fragment hostFragment) {
            super(hostFragment);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            switch (position) {
                case 1:
                    return new ExploreFragment();
                case 2:
                    return new MyIssuesFragment();
                case 3:
                    return new ProfileFragment();
                case 0:
                default:
                    return new CitizenFeedFragment();
            }
        }

        @Override
        public int getItemCount() {
            return 4;
        }
    }
}

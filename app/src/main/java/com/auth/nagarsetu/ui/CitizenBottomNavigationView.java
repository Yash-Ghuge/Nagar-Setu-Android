package com.auth.nagarsetu.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.auth.nagarsetu.R;

/**
 * Reusable bottom navigation for the Nagar Setu citizen screens.
 * Place this view inside a Fragment layout, not in the Activity layout.
 */
public class CitizenBottomNavigationView extends FrameLayout {

    public enum Destination {
        HOME,
        EXPLORE,
        REPORT,
        MY_ISSUES,
        PROFILE
    }

    public interface OnDestinationSelectedListener {
        void onDestinationSelected(@NonNull Destination destination);
    }

    private static final int COLOR_ACTIVE = Color.rgb(37, 99, 235);
    private static final int COLOR_INACTIVE = Color.rgb(100, 116, 139);

    private View navHome;
    private View navExplore;
    private View navMyIssues;
    private View navProfile;

    private ImageView iconHome;
    private ImageView iconExplore;
    private ImageView iconMyIssues;
    private ImageView iconProfile;

    private TextView labelHome;
    private TextView labelExplore;
    private TextView labelMyIssues;
    private TextView labelProfile;

    private Destination selectedDestination = Destination.HOME;
    private OnDestinationSelectedListener listener;

    public CitizenBottomNavigationView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public CitizenBottomNavigationView(@NonNull Context context,
                                       @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CitizenBottomNavigationView(@NonNull Context context,
                                       @Nullable AttributeSet attrs,
                                       int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(@NonNull Context context) {
        LayoutInflater.from(context).inflate(R.layout.view_citizen_bottom_nav, this, true);

        navHome = findViewById(R.id.navHome);
        navExplore = findViewById(R.id.navExplore);
        navMyIssues = findViewById(R.id.navMyIssues);
        navProfile = findViewById(R.id.navProfile);

        iconHome = findViewById(R.id.iconHome);
        iconExplore = findViewById(R.id.iconExplore);
        iconMyIssues = findViewById(R.id.iconMyIssues);
        iconProfile = findViewById(R.id.iconProfile);

        labelHome = findViewById(R.id.labelHome);
        labelExplore = findViewById(R.id.labelExplore);
        labelMyIssues = findViewById(R.id.labelMyIssues);
        labelProfile = findViewById(R.id.labelProfile);

        navHome.setOnClickListener(v -> dispatch(Destination.HOME));
        navExplore.setOnClickListener(v -> dispatch(Destination.EXPLORE));
        navMyIssues.setOnClickListener(v -> dispatch(Destination.MY_ISSUES));
        navProfile.setOnClickListener(v -> dispatch(Destination.PROFILE));

        setSelectedDestination(Destination.HOME);
    }

    private void dispatch(@NonNull Destination destination) {
        // Report is a primary action, so it does not replace the current tab highlight.
        if (destination != Destination.REPORT) {
            setSelectedDestination(destination);
        }

        if (listener != null) {
            listener.onDestinationSelected(destination);
        }
    }

    /** Set the highlighted tab, for example after restoring a Fragment. */
    public void setSelectedDestination(@NonNull Destination destination) {
        if (destination != Destination.REPORT) {
            selectedDestination = destination;
        }

        updateItemState(navHome, iconHome, labelHome,
                selectedDestination == Destination.HOME);
        updateItemState(navExplore, iconExplore, labelExplore,
                selectedDestination == Destination.EXPLORE);
        updateItemState(navMyIssues, iconMyIssues, labelMyIssues,
                selectedDestination == Destination.MY_ISSUES);
        updateItemState(navProfile, iconProfile, labelProfile,
                selectedDestination == Destination.PROFILE);
    }

    private void updateItemState(@NonNull View item,
                                 @NonNull ImageView icon,
                                 @NonNull TextView label,
                                 boolean selected) {
        item.setSelected(selected);
        int color = selected ? COLOR_ACTIVE : COLOR_INACTIVE;
        icon.setImageTintList(ColorStateList.valueOf(color));
        label.setTextColor(color);
    }

    public void setOnDestinationSelectedListener(
            @Nullable OnDestinationSelectedListener listener) {
        this.listener = listener;
    }

    @NonNull
    public Destination getSelectedDestination() {
        return selectedDestination;
    }
}

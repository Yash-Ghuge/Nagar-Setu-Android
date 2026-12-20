package com.auth.nagarsetu.ui.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.auth.nagarsetu.R;

/**
 * Shared placeholder base fragment for citizen bottom-navigation tabs.
 */
public abstract class BaseCitizenTabFragment extends Fragment {

    @DrawableRes
    protected abstract int getIconRes();

    @NonNull
    protected abstract String getTitleText();

    @NonNull
    protected abstract String getSubtitleText();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_citizen_tab_placeholder, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ImageView ivIcon = view.findViewById(R.id.ivTabIcon);
        TextView tvTitle = view.findViewById(R.id.tvTabTitle);
        TextView tvSubtitle = view.findViewById(R.id.tvTabSubtitle);

        ivIcon.setImageResource(getIconRes());
        tvTitle.setText(getTitleText());
        tvSubtitle.setText(getSubtitleText());
    }
}

package com.sevtinge.hyperceiler.about;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.sevtinge.hyperceiler.R;

import fan.appcompat.app.Fragment;

public class AboutPageFragment extends Fragment {

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setThemeRes(R.style.NavigatorContentTheme);
    }

    @Override
    public View onInflateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_about, container, false);
    }

    @Override
    public void onViewInflated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewInflated(view, savedInstanceState);
        getActionBar().setTitle(R.string.navigation_about_title);
        // 首页导航浮在 ViewPager 上方，给列表末项留出可点击的空间。
        int navigationHeight = getResources().getDimensionPixelSize(R.dimen.switch_view_height)
            + getResources().getDimensionPixelSize(R.dimen.switch_view_margin_bottom);
        view.setPadding(0, 0, 0, navigationHeight);
        if (getChildFragmentManager().findFragmentById(R.id.prefs) == null) {
            getChildFragmentManager().beginTransaction()
                .add(R.id.prefs, new AboutSettingsFragment())
                .commit();
        }
    }
}

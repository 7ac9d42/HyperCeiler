/*
 * This file is part of HyperCeiler.

 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.provision.fragment;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.sevtinge.hyperceiler.common.utils.PermissionUtils;
import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.provision.R;
import com.sevtinge.hyperceiler.provision.widget.PermissionItemView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PermissionSettingsFragment extends Fragment {
    private static final int REQUEST_GET_INSTALLED_APPS = 1101;

    private PermissionItemView mRootPermissionItem;
    private PermissionItemView mLspPermissionItem;
    private PermissionItemView mInstalledAppsPermissionItem;
    private ExecutorService executor;

    public static volatile boolean isModuleActive;

    public PermissionSettingsFragment() {
        super(R.layout.provision_permission_layout);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mRootPermissionItem = view.findViewById(R.id.root);
        executor = Executors.newSingleThreadExecutor();
        mLspPermissionItem = view.findViewById(R.id.lsp);
        mInstalledAppsPermissionItem = view.findViewById(R.id.installed_apps);

        mRootPermissionItem.setItemTitle(R.string.provision_permission_root);
        mLspPermissionItem.setItemTitle(R.string.provision_permission_lsp);
        mInstalledAppsPermissionItem.setItemTitle(R.string.provision_permission_installed_apps);

        mRootPermissionItem.setOnClickListener(v -> checkRootAccess());
        mLspPermissionItem.setEnabled(false);
        mInstalledAppsPermissionItem.setOnClickListener(v -> requestInstalledAppsPermission());
    }

    @Override
    public void onResume() {
        super.onResume();
        mLspPermissionItem.setChecked(isModuleActive);
        checkInstalledAppsPermission();
    }

    private void checkRootAccess() {
        PermissionItemView item = mRootPermissionItem;
        item.setEnabled(false);
        Activity activity = requireActivity();
        executor.execute(() -> {
            boolean granted = ShellUtils.checkRootPermission() == 0;
            activity.runOnUiThread(() -> {
                if (mRootPermissionItem != item) return;
                item.setChecked(granted);
                item.setItemTitle(granted ? R.string.provision_root_granted : R.string.provision_root_unavailable);
                item.setEnabled(true);
            });
        });
    }

    @Override
    public void onDestroyView() {
        executor.shutdownNow();
        mRootPermissionItem = null;
        mLspPermissionItem = null;
        mInstalledAppsPermissionItem = null;
        super.onDestroyView();
    }

    private void checkInstalledAppsPermission() {
        if (!isAdded() || mInstalledAppsPermissionItem == null) {
            return;
        }
        mInstalledAppsPermissionItem.setChecked(
            PermissionUtils.hasInstalledAppsPermission(requireContext())
        );
    }

    private void requestInstalledAppsPermission() {
        if (!isAdded()) {
            return;
        }
        if (PermissionUtils.hasInstalledAppsPermission(requireContext())) {
            checkInstalledAppsPermission();
            return;
        }
        requestPermissions(
            new String[]{PermissionUtils.PERMISSION_GET_INSTALLED_APPS},
            REQUEST_GET_INSTALLED_APPS
        );
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_GET_INSTALLED_APPS) checkInstalledAppsPermission();
    }
}

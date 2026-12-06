/*
 * This file is part of HyperCeiler.
 *
 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.provision.activity;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.sevtinge.hyperceiler.common.utils.AppLanguageHelper;
import com.sevtinge.hyperceiler.provision.R;
import com.sevtinge.hyperceiler.provision.fragment.BasicSettingsFragment;
import com.sevtinge.hyperceiler.provision.fragment.PermissionSettingsFragment;
import com.sevtinge.hyperceiler.provision.fragment.TermsAndStatementFragment;

import fan.appcompat.app.AppCompatActivity;
import fan.provision.OobeUtils;
import fan.provision.OobeUtils.Page;

public class DefaultActivity extends AppCompatActivity {
    private static final String SAVED_PAGE = "tool_setup_page";
    private Page page;
    private boolean preview;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        preview = OobeUtils.isDebugOobeMode(this);
        String savedPage = savedInstanceState == null ? "" : savedInstanceState.getString(SAVED_PAGE, "");
        page = preview ? Page.restore(savedPage) : OobeUtils.currentPage(this);
        // 不让 FragmentManager 重建旧版本欢迎页，或重置前已失效的页面。
        super.onCreate(page.name().equals(savedPage) ? savedInstanceState : null);
        if (!preview && OobeUtils.isProvisioned(this)) {
            finish();
            return;
        }
        setContentView(R.layout.provision_page_layout);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { navigate(false); }
        });
        showPage();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        // 另一任务可能已完成或重置引导；不要把过期的设置页继续暴露给用户。
        if (OobeUtils.isProvisioned(this) != preview) {
            finish();
        } else if (!preview && page != OobeUtils.currentPage(this)) {
            page = OobeUtils.currentPage(this);
            showPage();
        }
    }

    private void showPage() {
        Class<? extends Fragment> content;
        int title, next;
        switch (page) {
            case NOTICE -> {
                content = TermsAndStatementFragment.class;
                title = R.string.provision_terms_and_statement_title;
                next = R.string.provision_agree_and_next;
            }
            case PERMISSIONS -> {
                content = PermissionSettingsFragment.class;
                title = R.string.provision_permission_settings_title;
                next = R.string.provision_next;
            }
            case SETTINGS -> {
                content = BasicSettingsFragment.class;
                title = R.string.provision_basic_settings_title;
                next = R.string.provision_complete_text;
            }
            default -> throw new AssertionError(page);
        }
        ((TextView) findViewById(R.id.provision_title)).setText(title);
        Button back = findViewById(R.id.provision_back);
        back.setText(page == Page.NOTICE ? R.string.provision_decline : R.string.provision_back);
        back.setOnClickListener(v -> navigate(false));
        Button confirm = findViewById(R.id.provision_next);
        confirm.setText(next);
        confirm.setOnClickListener(v -> navigate(true));
        if (getSupportFragmentManager().findFragmentByTag(page.name()) == null) {
            getSupportFragmentManager().beginTransaction()
                .replace(R.id.provision_container, content, null, page.name()).commitNow();
        }
    }

    private void navigate(boolean forward) {
        if (isFinishing() || getSupportFragmentManager().isStateSaved()) return;
        if (!preview && !OobeUtils.move(this, page, forward)) {
            if (OobeUtils.isProvisioned(this)) finish();
            else {
                page = OobeUtils.currentPage(this);
                showPage();
            }
            return;
        }
        if (page == Page.NOTICE && !forward) {
            finish();
        } else if (page == Page.SETTINGS && forward) {
            if (!preview) {
                AppLanguageHelper.freezeCurrentLocaleIfUnset(this);
                startActivity(new Intent().setClassName(this, "com.sevtinge.hyperceiler.ui.SplashActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            }
            finish();
        } else {
            page = page.destination(forward);
            showPage();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(SAVED_PAGE, page.name());
    }
}

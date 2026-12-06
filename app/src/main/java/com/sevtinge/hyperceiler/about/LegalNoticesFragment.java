package com.sevtinge.hyperceiler.about;

import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.dashboard.SettingsPreferenceFragment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;

public class LegalNoticesFragment extends SettingsPreferenceFragment {
    private static final String DIRECTORY = "legal";

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.prefs_legal_notices;
    }

    @Override
    public void initPrefs() {
        PreferenceCategory documents = findPreference("legal_documents");
        try {
            String[] names = requireContext().getAssets().list(DIRECTORY);
            if (names != null && names.length > 0) {
                Arrays.sort(names, Comparator.comparing((String name) -> !name.equals("NOTICE.txt"))
                    .thenComparing(String.CASE_INSENSITIVE_ORDER));
                for (String name : names) {
                    Preference document = new Preference(getPrefContext());
                    document.setTitle(name);
                    document.setOnPreferenceClickListener(pref -> {
                        DocumentDialog.open(name, this);
                        return true;
                    });
                    documents.addPreference(document);
                }
                return;
            }
        } catch (IOException ignored) {
            // 资源缺失时留在本页提示，不回退到网络。
        }
        Preference unavailable = new Preference(getPrefContext());
        unavailable.setTitle(R.string.about_legal_unavailable);
        unavailable.setSelectable(false);
        documents.addPreference(unavailable);
    }

    public static class DocumentDialog extends DialogFragment {
        private static final String ARG_NAME = "name";

        static void open(String name, LegalNoticesFragment parent) {
            DocumentDialog dialog = new DocumentDialog();
            Bundle arguments = new Bundle();
            arguments.putString(ARG_NAME, name);
            dialog.setArguments(arguments);
            dialog.show(parent.getChildFragmentManager(), "legal_document");
        }

        @NonNull
        @Override
        public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
            String name = requireArguments().getString(ARG_NAME, "");
            String text = getString(R.string.about_legal_unavailable);
            if (!name.isEmpty() && !name.equals(".") && !name.equals("..") && !name.contains("/") && !name.contains("\\")) {
                try (InputStream stream = requireContext().getAssets().open(DIRECTORY + "/" + name)) {
                    text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                } catch (IOException ignored) {
                    // 显示可读的错误，而不是空白窗口。
                }
            }
            return new AlertDialog.Builder(requireContext())
                .setTitle(name)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        }

        @Override
        public void onStart() {
            super.onStart();
            TextView message = requireDialog().findViewById(android.R.id.message);
            if (message != null) message.setTextIsSelectable(true);
        }
    }
}

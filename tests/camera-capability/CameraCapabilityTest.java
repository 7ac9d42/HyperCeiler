// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.dashboard;

import android.content.pm.PackageInfo;
import androidx.preference.Preference;
import androidx.preference.SwitchPreference;
import com.sevtinge.hyperceiler.common.compat.CameraCapability;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.hooker.AiasstFragment;
import com.sevtinge.hyperceiler.hooker.CameraNewFragment;
import com.sevtinge.hyperceiler.libhook.app.AiAsst;
import com.sevtinge.hyperceiler.libhook.app.Camera;
import com.sevtinge.hyperceiler.libhook.utils.api.ContextUtils;
import com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper.Miui;
import java.util.HashSet;
import java.util.Set;
import static com.sevtinge.hyperceiler.common.compat.CameraCapability.*;

public class CameraCapabilityTest {
    private static final Set<String> UNRESTRICTED = Set.of("CustomWatermark", "EnableLabOptions", "UnlockTrackEyes", "MaxScreenBrightness", "Unlock4k60");
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    private static void registrations(long version, boolean pad, String... extras) {
        PackageInfo.version = version;
        Miui.pad = pad;
        Camera camera = new Camera();
        camera.onPackageLoaded();
        Set<String> expected = new HashSet<>(UNRESTRICTED);
        expected.addAll(Set.of(extras));
        check(camera.registered.equals(expected), version + "/" + pad + ": " + camera.registered + " != " + expected);
    }

    private static CameraNewFragment render(long displayed, boolean pad) {
        DashboardFragment.displayVersion = displayed;
        Miui.pad = pad;
        var page = new CameraNewFragment();
        for (var key : PrefsBridge.saved) {
            var pref = new Preference(); pref.setKey(key); page.screen.addPreference(pref);
        }
        page.initPrefs();
        return page;
    }

    public static void main(String[] args) {
        for (var cap : values()) PrefsBridge.saved.add(cap.preferenceKey);
        for (String key : new String[]{"custom_watermark", "settings_lab_options", "settings_track_eyes", "max_brightness", "unlock_4k60", "custom_theme_color_picker"})
            PrefsBridge.saved.add("prefs_key_camera_" + key);
        Set<String> before = Set.copyOf(PrefsBridge.saved);
        var unavailable = render(-1, false);
        check(!unavailable.screen.enabled && unavailable.findPreference("warning") != null, "missing read-only warning");
        var phone = render(670004800, false);
        check(!phone.findPreference(THEME_COLOR.preferenceKey).enabled && phone.findPreference(CLOUD_WATERMARK.preferenceKey).enabled, "phone display");
        var tablet = render(530015801, true);
        check(!tablet.findPreference(UNLOCK_LEICA.preferenceKey).enabled && !tablet.findPreference(BLACK_LEICA.preferenceKey).enabled && tablet.findPreference(THEME_COLOR.preferenceKey).enabled, "tablet display");
        check(PrefsBridge.saved.equals(before), "UI deleted a saved choice");

        // Actual host version, not the (different) UI preview above, drives registration.
        registrations(670004800, false, "UnlockLeica", "CloudWatermark", "UnlockSuperHighQuality");
        registrations(530015801, true, "CustomCameraColor");
        registrations(620000000, false, "UnlockLeica", "CustomCameraColor", "BlackLeica", "CloudWatermark", "UnlockSuperHighQuality");
        registrations(620000001, false, "UnlockLeica", "BlackLeica", "CloudWatermark", "UnlockSuperHighQuality");
        registrations(630000000, false, "UnlockLeica", "BlackLeica", "CloudWatermark");
        registrations(640000000, false, "UnlockLeica", "CloudWatermark");
        registrations(640000001, false, "UnlockLeica", "CloudWatermark", "UnlockSuperHighQuality");
        registrations(700000000, true, "CloudWatermark");
        registrations(700000001, true);
        registrations(-1, false, "UnlockLeica");
        registrations(0, true);
        ContextUtils.missing = true;
        registrations(620000000, false, "UnlockLeica");
        ContextUtils.missing = false;
        PrefsBridge.saved.remove(CLOUD_WATERMARK.preferenceKey);
        registrations(670004800, false, "UnlockLeica", "UnlockSuperHighQuality");
        PrefsBridge.saved.clear();
        Camera off = new Camera(); off.onPackageLoaded(); check(off.registered.isEmpty(), "off intent ignored");

        String captionsKey = "prefs_key_aiasst_ai_captions";
        String splitKey = "prefs_key_aiasst_unlock_split_screen_translation";
        PrefsBridge.saved.add(captionsKey);
        PrefsBridge.saved.add(splitKey);
        for (long display : new long[]{-1L, 540110140L, 540110141L}) {
            DashboardFragment.displayVersion = display;
            var page = new AiasstFragment();
            var captions = new SwitchPreference(); captions.setKey(captionsKey); page.screen.addPreference(captions);
            var split = new SwitchPreference(); split.setKey(splitKey); page.screen.addPreference(split);
            page.initPrefs();
            check(PrefsBridge.saved.equals(Set.of(captionsKey, splitKey)), "AI Assistant UI discarded intent");
            check(page.screen.enabled == (display > 0), "unknown host is not read-only");
            check((page.findPreference("warning") != null) == (display <= 0), "missing or extra version warning");
            check(captions.enabled && split.enabled == (display <= 540110140L), "version hint affected another row");
        }
        // Make the preview disagree with the actual host; it cannot influence registration.
        DashboardFragment.displayVersion = 540110139;
        for (int version : new int[]{-1, 0, 540110139, 540110140, 540110141}) {
            PackageInfo.version = version;
            AiAsst assistant = new AiAsst();
            assistant.onPackageLoaded();
            Set<String> allowed = version > 0 && version <= 540110140
                ? Set.of("NewAiCaptions", "UnlockSplitTranslation") : Set.of("NewAiCaptions");
            check(assistant.registered.equals(allowed), "AI Assistant runtime registration mismatch at " + version);
        }
        System.out.println("camera/AI Assistant capability: read-only UI, thresholds/Pad/unknown and runtime registration OK");
    }
}

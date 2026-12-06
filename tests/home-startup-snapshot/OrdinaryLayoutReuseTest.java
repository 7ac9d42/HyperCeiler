/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.rules.home.dock;

import android.content.ContentResolver;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.os.Binder;
import android.os.Parcel;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;
import com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper.Miui;
import java.util.Arrays;
import java.util.Map;

import static com.sevtinge.hyperceiler.libhook.rules.home.dock.CombinedSnapshotTest.*;
import static com.sevtinge.hyperceiler.libhook.rules.home.dock.HomeLayoutNativeEndpointOS4.*;

/** HCL4 reads must not grant or extend HCS1 authorization. */
public final class OrdinaryLayoutReuseTest {
    static final int LAUNCHER_PID = 42;
    private static final String RELOAD_KEY = "OS4.HomeLayout.ProviderSnapshot.v1";
    private static final HomeLayoutNativeEndpointOS4 ENDPOINT = new HomeLayoutNativeEndpointOS4();
    private static final Parcel REQUEST = new Parcel(DESC);

    private static Snapshot receive() { return ENDPOINT.receive(REQUEST, 0); }

    private static void runCase(String name, Runnable test) {
        run(name, () -> {
            set("nextQueryAtNanos", 0L);
            set("refreshRequested", false);
            set("observingChanges", false);
            PrefsBridge.setTestValues(Map.of());
            Resources.metrics.densityDpi = 440;
            Resources.metrics.widthPixels = 1080;
            Miui.pad = false;
            Miui.duringRead = () -> {};
            test.run();
        });
    }

    private static Map<String, Object> typical() {
        return prefs("allow_hook", true, "home_layout_unlock_grids_new", true,
            "home_layout_unlock_grids_cell_x", 7, "home_layout_unlock_grids_cell_y", 10,
            "home_layout_hotseats_margin_bottom_enable", true, "home_layout_hotseats_margin_bottom", 100,
            "home_layout_icon_scale_enable", true, "home_layout_icon_scale", 121,
            "home_title_font_size", 16, "home_title_title_icontitlecustomization_onoff", true,
            "home_title_title_icontitlecustomization", java.util.Set.of("pkg.example฿新🦊标题฿x"),
            "home_folder_width", true, "home_navigation_back_area_height", 80,
            "home_layout_widget_scale_enable", true, "home_layout_widget_scale", 127,
            "home_recent_text_size", 17, "home_gesture_enable", true, "home_navigation_quick_back", true,
            "home_gesture_double_tap_action", 2, "home_dock_icon_title", true);
    }

    public static void main(String[] args) {
        runCase("cold, wrong descriptor, one-way, trailing data and caller gates", () -> {
            PrefsBridge.setTestValues(Map.of("home_layout_unlock_grids_cell_x", 8));
            eq(receive().cellX(), 0);
            publish(typical());
            boolean threw = false;
            try { ENDPOINT.receive(new Parcel("wrong"), 0); }
            catch (SecurityException expected) { threw = true; }
            check(threw);
            eq(ENDPOINT.receive(REQUEST, 1).cellX(), 0);
            eq(ENDPOINT.receive(new Parcel(DESC, 0), 0).cellX(), 0);
            Binder.setCallingIdentityForTest(99, LAUNCHER_PID);
            eq(receive().cellX(), 0);
            Binder.setCallingIdentityForTest(10100, 0);
            eq(receive().cellX(), 0);
            Binder.setCallingIdentityForTest(10100, 43);
            eq(receive().cellX(), 0);
            Binder.setCallingIdentityForTest(10100, LAUNCHER_PID);
            PackageManager.packages = new String[]{"not.home"};
            eq(receive().cellX(), 0);
            eq(ContentResolver.queries.get(), 1);
        });
        runCase("ordinary last good cannot extend or replace HCS1 authorization", () -> {
            publish(typical());
            eq(receive().cellX(), 7);
            now.addAndGet(5_000_000_000L);
            inactive(readCombinedSnapshot(), 0);
            eq(receive().cellX(), 7);
            ContentResolver.failure = "query";
            check(!refreshFromProvider());
            inactive(readCombinedSnapshot(), 0);
            eq(receive().cellX(), 7);
            check(pauseForHotReload());
            inactive(readCombinedSnapshot(), 0);
            eq(receive().cellX(), 7);
            resumeAfterRejectedHotReload();
            ContentResolver.failure = "";
            publish(prefs("allow_hook", false, "home_layout_unlock_grids_cell_x", 8));
            eq(receive().cellX(), 8);
            inactive(readCombinedSnapshot(), 1);
        });
        runCase("restored map, stale mirror deletion and explicit empty reset", () -> {
            publish(typical());
            Object saved = BaseHook.getHotReloadRuntimeState(RELOAD_KEY, Map.class);
            check(saved instanceof Map<?, ?> map && map.values().stream().allMatch(v -> v instanceof Integer || v instanceof String));
            set("cachedValues", null);
            set("combinedPublished", null);
            Miui.pad = true;
            Snapshot restored = receive();
            eq(restored.cellX(), 7);
            eq(restored.folder()[6], 1);
            eq(restored.customTitles().length, 1);
            inactive(readCombinedSnapshot(), 0);
            PrefsBridge.setTestValues(Map.of("home_layout_unlock_grids_cell_x", 9, "home_layout_hotseats_margin_bottom_enable", 1));
            publish(Map.of());
            eq(receive().cellX(), 4);
            eq(receive().knobEnabled()[0], 0);
            eq(receive().customTitles().length, 0);
            eq(receive().folder()[6], 1);
            inactive(readCombinedSnapshot(), 1);
        });
        runCase("live Pad slot and gesture display metrics with unchanged map", () -> {
            publish(typical());
            eq(receive().folder()[6], 0);
            check(Arrays.equals(gestureConfig(), new int[]{1, 1, 1, 440, 1080}));
            Miui.pad = true;
            Resources.metrics.densityDpi = 720;
            Resources.metrics.widthPixels = 1440;
            eq(receive().folder()[6], 1);
            eq(readCombinedSnapshot().layout().folder()[6], 0);
            check(Arrays.equals(gestureConfig(), new int[]{1, 1, 1, 720, 1440}));
            Resources.metrics.densityDpi = 1;
            Resources.metrics.widthPixels = 40000;
            check(Arrays.equals(gestureConfig(), new int[]{1, 1, 1, 80, 32768}));
            eq(ContentResolver.queries.get(), 1);
        });
        runCase("ordinary read owns its nested custom titles", () -> {
            publish(typical());
            receive().customTitles()[0][0] = "mutated";
            eq(receive().customTitles()[0][0], "pkg.example");
            eq(readCombinedSnapshot().layout().customTitles()[0][0], "pkg.example");
        });
        runCase("publication during live Pad read leaves one captured layout revision", () -> {
            publish(typical());
            Miui.duringRead = () -> {
                Miui.duringRead = () -> {};
                publish(prefs("home_layout_unlock_grids_cell_x", 8, "home_layout_unlock_grids_cell_y", 9));
            };
            Snapshot old = receive();
            eq(old.cellX(), 7);
            eq(old.cellY(), 10);
            eq(old.customTitles().length, 1);
            Snapshot newer = receive();
            eq(newer.cellX(), 8);
            eq(newer.cellY(), 9);
            eq(newer.customTitles().length, 0);
        });
        System.out.println("RESULT ordinary passes=" + passed + " failures=" + failed);
        if (failed != 0) System.exit(1);
    }
}

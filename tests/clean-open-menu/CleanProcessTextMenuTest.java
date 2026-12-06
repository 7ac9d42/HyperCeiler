package com.sevtinge.hyperceiler.libhook.rules.systemframework.others;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.common.utils.prefs.PrefsChangeObserver;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;
import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class CleanProcessTextMenuTest {
    private static final String KEY = "prefs_key_system_framework_clean_process_text_apps";
    private static final String APP = "example.app";
    private static final String ORIGINAL = APP + "|0";
    private static final String DUAL = APP + "|999";
    private static final Context CONTEXT = new Context();
    private static final Map<String, Object> SERVICE = Map.of("mContext", CONTEXT, "mHandler", new Handler());
    private static final Intent PROCESS_TEXT = new Intent(Intent.ACTION_PROCESS_TEXT, null, null);

    private enum Probe { PRESENT, ABSENT, THROWS }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static List<ResolveInfo> resultWithApp() {
        return new ArrayList<>(List.of(new ResolveInfo(APP)));
    }

    @SuppressWarnings("unchecked")
    private static void checkQuery(String scenario, Intent intent, List<ResolveInfo> input, List<String> expected,
                                  int expectedCalls) {
        int before = BaseHook.dualQueries;
        var param = new HookParam(SERVICE, input, intent, null, null, null, null, null);
        BaseHook.hooks.get("queryIntentActivitiesInternal").after(param);
        var result = (List<ResolveInfo>) param.getResult();
        var packages = result == null ? null : result.stream().map(info -> info.activityInfo.packageName).toList();
        int calls = BaseHook.dualQueries - before;
        check(Objects.equals(packages, expected), scenario + ": expected " + expected + ", got " + packages);
        check(calls == expectedCalls, scenario + ": expected " + expectedCalls + " dual queries, got " + calls);
    }

    private static void matrixRow(String combination, Set<String> selection, Set<Probe> retained, int expectedCalls) {
        PrefsBridge.values.put(KEY, selection);
        for (Probe probe : Probe.values()) {
            BaseHook.duals.clear();
            BaseHook.failingDuals.clear();
            if (probe == Probe.PRESENT) BaseHook.duals.add(APP);
            if (probe == Probe.THROWS) BaseHook.failingDuals.add(APP);
            checkQuery(combination + "/" + probe, PROCESS_TEXT, resultWithApp(),
                retained.contains(probe) ? List.of(APP) : List.of(), expectedCalls);
        }
    }

    public static void main(String[] args) {
        new CleanProcessTextMenu().init();
        BaseHook.hooks.get("systemReady").after(new HookParam(SERVICE, null));
        check(PrefsChangeObserver.instance != null, "systemReady did not install the selection observer");

        var all = Set.of(Probe.values());
        // An unrelated selection keeps this row on the nonempty-list path.
        matrixRow("hide neither", Set.of("other.app"), all, 0);
        matrixRow("hide original only", Set.of(ORIGINAL), Set.of(Probe.PRESENT), 1);
        matrixRow("hide dual only", Set.of(DUAL), all, 0);
        matrixRow("hide both", Set.of(ORIGINAL, DUAL), Set.of(), 0);

        int pmBefore = CONTEXT.packageManagerReads;
        PrefsBridge.values.remove(KEY);
        checkQuery("empty selection", PROCESS_TEXT, resultWithApp(), List.of(APP), 0);
        PrefsBridge.values.put(KEY, Set.of(ORIGINAL, DUAL));
        checkQuery("empty result", PROCESS_TEXT, new ArrayList<>(), List.of(), 0);
        checkQuery("null result", PROCESS_TEXT, null, null, 0);
        check(CONTEXT.packageManagerReads == pmBefore, "empty inputs must not fetch PackageManager");

        checkQuery("other action", new Intent(Intent.ACTION_VIEW, null, null), resultWithApp(), List.of(APP), 0);
        var bypass = new Intent(Intent.ACTION_PROCESS_TEXT, null, null);
        bypass.bypass = true;
        checkQuery("module bypass", bypass, resultWithApp(), List.of(APP), 0);

        PrefsBridge.cache.put(KEY, Set.of(DUAL));
        PrefsBridge.values.put(KEY, Set.of(APP, DUAL));
        PrefsChangeObserver.instance.dispatchStringSetChange(KEY);
        checkQuery("selection observer refresh (legacy bare package key)",
            PROCESS_TEXT, resultWithApp(), List.of(), 0);
        System.out.println("CleanProcessTextMenu: filter, bypass, empty inputs and live selection passed");
    }
}

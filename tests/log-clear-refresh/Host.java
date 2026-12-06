/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.log;

import android.content.Context;
import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.log.db.LogDao;
import com.sevtinge.hyperceiler.log.db.LogEntry;
import com.sevtinge.hyperceiler.widget.PullViewHelper;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** In-memory DAO, importer and UI queue for the production clear and refresh methods. */
public final class Host {
    public static final Context CONTEXT = new Context();
    public static final BlockingQueue<Runnable> UI = new LinkedBlockingQueue<>();
    public static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread worker = new Thread(r, "HostLogDb");
        worker.setDaemon(true);
        return worker;
    });
    public static final BlockingQueue<Throwable> errors = new LinkedBlockingQueue<>();
    public static final List<LogViewerActivity> activities = new ArrayList<>();
    public static final List<String> toasts = new ArrayList<>();
    public static final List<List<String>> tagUpdates = new ArrayList<>();
    private static final AtomicInteger tagWorkers = new AtomicInteger();
    private static Thread lastTagWorker;
    private static final AtomicReference<Gate> tagGate = new AtomicReference<>();
    public static final LogListFragment[] pages = new LogListFragment[2];
    public static final AtomicInteger imports = new AtomicInteger(), clears = new AtomicInteger();
    private static final AtomicInteger probes = new AtomicInteger();
    private static volatile boolean granted = true;
    private static final AtomicReference<Gate> probeGate = new AtomicReference<>();
    public static boolean probe() {
        probes.incrementAndGet();
        Gate gate = probeGate.getAndSet(null);
        if (gate != null) gate.block();
        return granted;
    }
    private static final List<LogEntry> rows = new ArrayList<>();
    private static final List<String> tagQueries = new ArrayList<>();
    private static final AtomicReference<Gate> captureGate = new AtomicReference<>(), clearGate = new AtomicReference<>();
    private static final java.util.concurrent.atomic.AtomicBoolean failNextClear = new java.util.concurrent.atomic.AtomicBoolean();
    public static int resets;
    private static int passed;

    public static final LogDao DAO = (LogDao) Proxy.newProxyInstance(LogDao.class.getClassLoader(), new Class<?>[]{LogDao.class},
        (object, method, args) -> {
            if (method.getName().equals("getDistinctTags")) {
                List<String> tags;
                synchronized (rows) {
                    tagQueries.add((String)args[0]);
                    tags = rows.stream().filter(r -> r.getModule().equals(args[0])).map(LogEntry::getTag).distinct().sorted().toList();
                }
                Gate gate = tagGate.getAndSet(null);
                if (gate != null) gate.block();
                return tags;
            }
            synchronized (rows) {
                return switch (method.getName()) {
                    case "insert" -> { rows.add((LogEntry)args[0]); yield null; }
                    case "clearAll" -> {
                        if (failNextClear.getAndSet(false)) throw new IllegalStateException("fixture: DAO clear failed");
                        rows.clear(); clears.incrementAndGet(); yield null;
                    }
                    case "queryLogs" -> {
                        String module = (String)args[0], level = (String)args[1], tag = (String)args[2], key = (String)args[3];
                        yield rows.stream().filter(r -> r.getModule().equals(module)
                            && (level.equals("ALL") || r.getLevel().equals(level))
                            && (tag.isEmpty() || r.getTag().equals(tag))
                            && (key.isEmpty() || r.getMessage().contains(key) || r.getTag().contains(key))).toList();
                    }
                    case "hasModuleLogs" -> rows.stream().anyMatch(r -> r.getModule().equals(args[0]));
                    default -> throw new AssertionError(method);
                };
            }
        });

    public static void clearEntered() {
        Gate gate = clearGate.getAndSet(null);
        if (gate != null) gate.block();
    }

    public static void startTagWorker(Runnable task) {
        tagWorkers.incrementAndGet();
        lastTagWorker = new Thread(() -> {
            try { task.run(); }
            catch (Throwable t) { errors.add(t); }
            finally { tagWorkers.decrementAndGet(); }
        });
        lastTagWorker.start();
    }

    public static void collect() {
        imports.incrementAndGet();
        Gate gate = captureGate.getAndSet(null);
        if (gate != null) gate.block();
        for (String module : List.of("App", "Xposed")) {
            DAO.insert(new LogEntry(module, "I", module, "collected " + module));
        }
    }

    private static class Gate {
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        void block() { entered.countDown(); await(release); }
    }

    private static void await(CountDownLatch latch) {
        try { check(latch.await(6, TimeUnit.SECONDS), "gate timeout"); }
        catch (InterruptedException e) { throw new AssertionError(e); }
    }

    private static void until(BooleanSupplier done) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!done.getAsBoolean()) {
            check(System.nanoTime() < deadline, "fixture timed out");
            Runnable runnable = UI.poll(5, TimeUnit.MILLISECONDS);
            if (runnable != null) runnable.run();
            check(errors.isEmpty(), errors.toString());
        }
    }

    private static Object field(String name, LogListFragment page) {
        try {
            var f = LogListFragment.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(page);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void check(boolean ok, String reason) { if (!ok) throw new AssertionError(reason); }
    private static void eq(Object actual, Object expected) { check(expected.equals(actual), actual + " != " + expected); }
    private static LogAdapter adapter(int i) { return (LogAdapter)field("mAdapter", pages[i]); }
    private static int emptyText(int i) { return ((android.widget.TextView)field("mEmptyText", pages[i])).text; }
    private static PullViewHelper pull(int i) { return (PullViewHelper)field("mPullViewHelper", pages[i]); }
    private static boolean busy(int i) { return pages[i] != null && (boolean)field("mRefreshRunning", pages[i]); }
    private static void idle() throws Exception { until(() -> !busy(0) && !busy(1)); }
    private static void settleTagWorkers() throws Exception {
        until(() -> tagWorkers.get() == 0);
        Runnable callback;
        while ((callback = UI.poll()) != null) callback.run();
    }
    private static List<String> tagQuerySnapshot() { synchronized (rows) { return List.copyOf(tagQueries); } }
    private static boolean row(String module, String message) {
        synchronized (rows) { return rows.stream().anyMatch(r -> r.getModule().equals(module) && r.getMessage().contains(message)); }
    }

    private static void reset() throws Exception {
        check(UI.isEmpty(), "undrained UI queue");
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] != null && pages[i].getView() != null) pages[i].unmount();
            pages[i] = null;
        }
        synchronized (rows) { rows.clear(); tagQueries.clear(); }
        imports.set(0); clears.set(0); probes.set(0); granted = true; resets = 0;
        XposedLogLoader.sSyncDeferredUntilNextLaunch = false;
        toasts.clear(); tagUpdates.clear();
    }

    private static void install(int count) {
        for (int i = 0; i < count; i++) {
            pages[i] = LogListFragment.newInstance(i);
            pages[i].mount(); // Offscreen/non-visible but built; no initial pull task.
        }
    }

    private static void done() throws Exception {
        until(() -> toasts.contains(Integer.toString(R.string.log_clear_success)));
        idle();
        settleTagWorkers();
    }

    private interface Test { void run() throws Exception; }
    private static String caseFilter;

    private static void run(String label, Test test) throws Exception {
        if (!label.contains(caseFilter)) return;
        reset();
        test.run();
        settleTagWorkers();
        for (LogViewerActivity activity : activities) {
            if (!activity.isDestroyed()) activity.destroyActivity();
        }
        activities.clear();
        check(errors.isEmpty(), errors.toString());
        ++passed;
        System.out.println("PASS " + label);
    }

    public static void main(String[] args) throws Exception {
        caseFilter = args[0];
        run("filter-only never imports; two ordinary pulls each do", () -> {
            install(2);
            pages[0].applyFilter("test", "ALL", ""); idle();
            eq(imports.get(), 0);
            pull(0).listener.onRefresh(); idle();
            pull(0).listener.onRefresh(); idle();
            eq(imports.get(), 2); eq(pull(0).completions, 2);
        });
        run("Xposed filters never probe; a queued filter retains the collection verdict", () -> {
            install(2);
            var page = pages[1];
            page.applyFilter("absent", "ALL", ""); idle();
            eq(probes.get(), 0); eq(emptyText(1), R.string.log_empty_no_results);
            page.applyFilter("", "ALL", ""); idle();
            eq(emptyText(1), R.string.log_empty_no_logs);

            granted = false;
            var gate = new Gate(); probeGate.set(gate);
            page.setUserVisibleHint(true); // Real initial collection, followed by a pure query.
            try { await(gate.entered); page.applyFilter("", "E", ""); }
            finally { gate.release.countDown(); }
            idle(); eq(probes.get(), 1); eq(imports.get(), 0); eq(emptyText(1), R.string.log_empty_root_required);
            DAO.insert(new LogEntry("Xposed", "I", "Local", "cached row"));
            page.applyFilter("", "ALL", "Other"); idle();
            eq(probes.get(), 1); eq(emptyText(1), R.string.log_empty_no_results);
            granted = true;
            pull(1).listener.onRefresh(); idle();
            eq(probes.get(), 2); eq(imports.get(), 1);
            granted = false;
            pull(1).listener.onRefresh(); idle();
            eq(probes.get(), 3); eq(imports.get(), 1); // Previously granted is never collection authority.
        });
        run("clear shares a denied collection with both pages", () -> {
            install(2); granted = false;
            new LogViewerActivity().clickClear(); done();
            eq(probes.get(), 1); eq(imports.get(), 0);
            eq(emptyText(0), R.string.log_empty_no_logs); eq(emptyText(1), R.string.log_empty_root_required);
            pages[1].applyFilter("missing", "ALL", ""); idle();
            eq(probes.get(), 1); eq(emptyText(1), R.string.log_empty_root_required);
        });
        run("R02 queued committed clear followed by failed clear refreshes replacement", () -> {
            install(1);
            DAO.insert(new LogEntry("App", "I", "OldTag", "old row"));
            var old = new LogViewerActivity();
            var clear = new Gate(); clearGate.set(clear);
            old.clickClear();
            LogViewerActivity replacement;
            try {
                await(clear.entered);
                old.destroyActivity();
                pages[0].unmount(); install(1);
                replacement = new LogViewerActivity(old.viewerState);
                pages[0].setUserVisibleHint(true);
                idle();
                eq(adapter(0).rows.stream().map(LogEntry::getMessage).toList(), List.of("old row"));
            } finally { clear.release.countDown(); }
            // Keep the first commit's main-thread callback queued until clear #2 is requested.
            IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            eq(clears.get(), 1);
            check(!row("App", "old row") && !UI.isEmpty(), "first clear did not commit and post completion");
            failNextClear.set(true);
            replacement.clickClear();
            IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            until(() -> !toasts.isEmpty());
            idle(); settleTagWorkers();
            check(!failNextClear.get(), "second clear did not reach the DAO");
            eq(clears.get(), 1);
            boolean adapterOld = adapter(0).rows.stream().anyMatch(r -> r.getMessage().equals("old row"));
            boolean onlyFailure = toasts.equals(List.of(Integer.toString(R.string.log_clear_failed)));

            eq(imports.get(), 0);
            check(onlyFailure, "only the last clear's failure should be shown: " + toasts);
            check(!adapterOld, "replacement still shows row deleted by superseded successful commit");
        });
        run("R02 failed clear alone retains the matching row and current filters", () -> {
            install(1);
            DAO.insert(new LogEntry("App", "I", "Keep", "matching row"));
            DAO.insert(new LogEntry("App", "W", "Other", "not matching"));
            var activity = new LogViewerActivity();
            pages[0].applyFilter("matching", "I", "Keep"); idle();
            failNextClear.set(true);
            activity.clickClear();
            until(() -> !toasts.isEmpty()); idle(); settleTagWorkers();
            eq(toasts, List.of(Integer.toString(R.string.log_clear_failed)));
            eq(clears.get(), 0); eq(imports.get(), 0); eq(resets, 0);
            eq(adapter(0).rows.stream().map(LogEntry::getMessage).toList(), List.of("matching row"));
        });
        for (boolean ownerFirst : List.of(false, true)) {
            run("R03 active viewers " + (ownerFirst ? "owner-first" : "other-first"), () -> {
                var app = LogListFragment.newInstance(0);
                var xposed = LogListFragment.newInstance(1);
                app.mount(); xposed.mount();
                var ownerPages = new LogListFragment[]{app, null};
                var otherPages = new LogListFragment[]{null, xposed};
                var first = new LogViewerActivity(new LogViewerActivity.ViewerState(), ownerFirst ? ownerPages : otherPages);
                var second = new LogViewerActivity(new LogViewerActivity.ViewerState(), ownerFirst ? otherPages : ownerPages);
                var owner = ownerFirst ? first : second;
                var other = ownerFirst ? second : first;
                other.selectTab(1);
                settleTagWorkers(); tagUpdates.clear();
                owner.clickClear();
                until(() -> !toasts.isEmpty());
                until(() -> !(boolean)field("mRefreshRunning", app) && !(boolean)field("mRefreshRunning", xposed));
                settleTagWorkers();

                eq(imports.get(), 1);
                eq(owner.menuTags(), List.of("", "App"));
                eq(((LogAdapter)field("mAdapter", app)).rows.stream().map(LogEntry::getMessage).toList(), List.of("collected App"));
                eq(((LogAdapter)field("mAdapter", xposed)).rows.stream().map(LogEntry::getMessage).toList(), List.of("collected Xposed"));
                eq(other.menuTags(), List.of("", "Xposed"));
                eq(toasts, List.of(Integer.toString(R.string.log_clear_success)));
                app.unmount(); xposed.unmount();
            });
        }
        run("R03 active viewers without pages need no import for their menus", () -> {
            new LogViewerActivity();
            var owner = new LogViewerActivity();
            owner.clickClear(); done();
            eq(clears.get(), 1); eq(imports.get(), 0);
        });
        run("R03 tags must wait for the shared collection and match the refreshed page", () -> {
            install(2);
            Gate capture = new Gate(); captureGate.set(capture);
            var activity = new LogViewerActivity();
            activity.clickClear();
            until(() -> toasts.size() == 1);
            List<String> earlyTags;
            try {
                await(capture.entered);
                until(() -> switch (lastTagWorker.getState()) {
                    case BLOCKED, TIMED_WAITING, TERMINATED -> true;
                    default -> false;
                });
                earlyTags = tagQuerySnapshot();
            } finally { capture.release.countDown(); }
            idle();
            settleTagWorkers();
            check(adapter(0).rows.stream().anyMatch(r -> r.getTag().equals("App")), "post-clear App row missing");

            eq(earlyTags, List.of());
            eq(tagUpdates, List.of(List.of("", "App")));
            eq(imports.get(), 1);
        });
        run("R03 late tags from a previous tab or batch cannot publish", () -> {
            install(2);
            var activity = new LogViewerActivity();
            Gate oldAppTags = new Gate(); tagGate.set(oldAppTags);
            activity.clickClear();
            until(() -> toasts.size() == 1);
            try {
                await(oldAppTags.entered);
                activity.selectTab(1);
                until(() -> tagUpdates.size() == 1);
                check(tagUpdates.getLast().contains("Xposed"), "the selected tab did not publish its tags");
            } finally { oldAppTags.release.countDown(); }
            settleTagWorkers();
            eq(tagUpdates.size(), 1);

            Gate oldBatchTags = new Gate(); tagGate.set(oldBatchTags);
            activity.requestTags();
            try {
                await(oldBatchTags.entered);
                activity.clickClear();
                until(() -> tagUpdates.size() == 2);
            } finally { oldBatchTags.release.countDown(); }
            idle();
            settleTagWorkers();
            eq(tagUpdates.size(), 2);
            eq(tagQuerySnapshot(), List.of("App", "Xposed", "Xposed", "Xposed"));
            eq(imports.get(), 2);
        });
        check(passed != 0, "no matching cases");
        System.out.printf("RESULT %d passed: production clear, refresh and tag ordering%n", passed);
    }
}

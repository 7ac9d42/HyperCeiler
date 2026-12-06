import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.BitmapDrawable;
import com.sevtinge.hyperceiler.home.IconTitleLoader;
import com.sevtinge.hyperceiler.home.IconTitleLoader.AppInfo;
import com.sevtinge.hyperceiler.utils.ThreadUtils;
import me.zhanghai.android.appiconloader.AppIconLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class HomeIconLoadTest {
    private static final Context EN = new Context(Locale.ENGLISH);
    private static final int SIZE = 40;
    private static final Thread MAIN = Thread.currentThread();
    private static final AtomicReference<Throwable> workerFailure = new AtomicReference<>();

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private static void await(CountDownLatch gate) {
        try {
            check(gate.await(3, TimeUnit.SECONDS), "decode gate timed out");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static Thread launch(Runnable work) {
        check(work != null, "expected queued worker");
        Thread worker = new Thread(() -> {
            try {
                work.run();
            } catch (Throwable failure) {
                workerFailure.set(failure);
            }
        });
        worker.start();
        return worker;
    }

    private static void join(Thread worker) throws Exception {
        worker.join(7000);
        check(!worker.isAlive(), "worker did not exit");
        if (workerFailure.get() != null) throw new AssertionError(workerFailure.get());
    }

    private static void drainWorkers() throws Exception {
        for (Runnable work; (work = ThreadUtils.background.poll()) != null;) join(launch(work));
    }

    private static void drainMain() {
        for (Runnable work; (work = ThreadUtils.main.poll()) != null;) work.run();
    }

    private static void record(List<AppInfo> results, AppInfo info) {
        check(Thread.currentThread() == MAIN, "published off main");
        results.add(info);
    }

    private static void ownershipAndWarmHit() throws Exception {
        String pkg = "row.ownership";
        Context.PM.versions.put(pkg, 1);
        List<AppInfo> rows = new ArrayList<>();
        int queries = Context.PM.queries.get();
        int decodes = AppIconLoader.decodes.get();
        int posts = ThreadUtils.posts.get();
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(rows, info));
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(rows, info));
        check(ThreadUtils.background.size() == 1, "same-key rows did not join");
        drainWorkers();
        drainMain();
        check(rows.size() == 2, "joined row callback missing");
        BitmapDrawable first = (BitmapDrawable) rows.get(0).icon();
        BitmapDrawable second = (BitmapDrawable) rows.get(1).icon();
        first.setBounds(0, 0, 17, 17);
        check(second.right == 0 && first != second && first.bitmap == second.bitmap, "drawable ownership is shared");
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(rows, info));
        check(rows.size() == 3 && rows.get(2).icon() != first && rows.get(2).icon() != second, "warm icon not newly wrapped");
        check(Context.PM.queries.get() == queries + 1 && AppIconLoader.decodes.get() == decodes + 1
            && ThreadUtils.posts.get() == posts + 1 && ThreadUtils.background.isEmpty(), "warm path did more work");
    }

    private static void replacePackage(String pkg, int version) {
        check(Context.receiver != null && Context.registrations == 1, "package receiver should be registered once");
        Context.PM.versions.put(pkg, version);
        Context.receiver.onReceive(EN, new Intent(pkg));
    }

    private static void packageGeneration() throws Exception {
        String pkg = "version.in.flight";
        Context.PM.versions.put(pkg, 1);
        CountDownLatch enteredOldDecode = new CountDownLatch(1), finishOldDecode = new CountDownLatch(1);
        AppIconLoader.duringDecode = info -> {
            if (info.labelRes == 1) {
                enteredOldDecode.countDown();
                await(finishOldDecode);
            }
        };
        List<AppInfo> old = new ArrayList<>(), fresh = new ArrayList<>();
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(old, info));
        Thread oldWorker = launch(ThreadUtils.background.poll());
        try {
            await(enteredOldDecode);
            replacePackage(pkg, 2);
            IconTitleLoader.load(EN, pkg, SIZE, info -> record(fresh, info));
            check(ThreadUtils.background.size() == 1, "new install joined stale work");
            drainWorkers();
            drainMain();
            check(fresh.get(0).label().equals(pkg + ":v2:en") && fresh.get(0).icon().version == 2, "new install returned old info");
        } finally {
            finishOldDecode.countDown();
            join(oldWorker);
            AppIconLoader.duringDecode = unused -> {};
        }
        drainMain();
        check(old.isEmpty(), "old in-flight package result published");
        int decodes = AppIconLoader.decodes.get();
        replacePackage(pkg, 2);
        check(IconTitleLoader.getCached(EN, pkg, SIZE) == null, "same-version reinstall reuses stale cache");
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(old, info));
        drainWorkers();
        check(AppIconLoader.decodes.get() == decodes + 1, "same-version reinstall did not re-decode");
        replacePackage(pkg, 3);
        drainMain();
        check(old.isEmpty(), "queued old package result published after install change");
        check(IconTitleLoader.getCached(EN, pkg, SIZE) == null, "stale package labels/bitmap remained reachable");
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(fresh, info));
        drainWorkers();
        drainMain();
        check(fresh.get(1).label().equals(pkg + ":v3:en") && fresh.get(1).icon().version == 3, "latest package result lost");
    }

    private static void labelGeneration() throws Exception {
        String pkg = "label.generation";
        Context.PM.versions.put(pkg, 1);
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AppIconLoader.duringDecode = info -> {
            entered.countDown();
            await(release);
        };
        AtomicInteger oldBatch = new AtomicInteger();
        List<AppInfo> old = new ArrayList<>(), fresh = new ArrayList<>();
        IconTitleLoader.preloadAll(EN, List.of(pkg), SIZE, oldBatch::incrementAndGet);
        IconTitleLoader.load(EN, pkg, SIZE, info -> record(old, info));
        Thread oldWorker = launch(ThreadUtils.background.poll());
        try {
            await(entered);
            IconTitleLoader.clearLabelCache();
            IconTitleLoader.load(EN, pkg, SIZE, info -> record(fresh, info));
            check(ThreadUtils.background.size() == 1, "new label generation joined old worker");
        } finally {
            release.countDown();
            join(oldWorker);
            AppIconLoader.duringDecode = unused -> {};
        }
        drainMain();
        check(IconTitleLoader.getCached(EN, pkg, SIZE) == null && oldBatch.get() == 0 && old.isEmpty(),
            "old label generation refilled cache or published");
        drainWorkers();
        drainMain();
        check(fresh.size() == 1, "new label generation did not publish");
    }

    public static void main(String[] args) throws Exception {
        ownershipAndWarmHit();
        packageGeneration();
        labelGeneration();
        System.out.println("PASS: shared load, independent drawables, stale package and label callbacks");
    }
}

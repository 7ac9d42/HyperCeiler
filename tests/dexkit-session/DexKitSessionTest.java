// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.libhook.base;

import com.sevtinge.hyperceiler.libhook.utils.api.ThreadPoolManager;
import com.sevtinge.hyperceiler.libhook.utils.hookapi.dexkit.DexKit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class DexKitSessionTest {
    private static final List<String> installed = new ArrayList<>();
    private static final class Slow extends BaseHook {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch interrupted = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        @Override protected boolean initDexKit() {
            started.countDown();
            for (;;) {
                try {
                    check(release.await(6, TimeUnit.SECONDS), "fixture release timed out");
                    break;
                } catch (InterruptedException ignored) {
                    interrupted.countDown();
                }
            }
            check(DexKit.closes == 0, "bridge closed while worker still uses it");
            return true;
        }

        @Override protected void init() { installed.add(TAG); }
    }
    private static final class Second extends BaseHook {
        volatile int scans;
        @Override protected boolean initDexKit() { scans++; return true; }
        @Override protected void init() { installed.add(TAG); }
    }
    private static final class Late extends BaseHook {
        volatile int scans;
        @Override protected boolean initDexKit() { scans++; return true; }
        @Override protected void init() { installed.add(TAG); }
    }
    private static final class Ordinary extends BaseHook {
        @Override protected boolean useDexKit() { return false; }
        @Override protected void init() { installed.add(TAG); }
    }
    private static final class Executor extends ThreadPoolExecutor {
        final CountDownLatch secondSubmission = new CountDownLatch(1);
        final Slow slow;
        final boolean reject;
        int submissions;
        Executor(Slow slow, boolean reject, int workers) {
            super(workers, workers, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
            this.slow = slow;
            this.reject = reject;
        }
        @Override public void execute(Runnable action) {
            if (++submissions == 2) {
                await(slow.started);
                secondSubmission.countDown();
                if (reject) throw new RejectedExecutionException("second submission rejected");
            }
            super.execute(action);
        }
    }

    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    private static void await(CountDownLatch latch) {
        try { check(latch.await(3, TimeUnit.SECONDS), "event not observed"); }
        catch (InterruptedException e) { throw new AssertionError(e); }
    }

    private static void run(String mode) throws Exception {
        installed.clear();
        DexKit.closes = 0;
        BaseLoad.beginHookInitialization();
        boolean normal = mode.equals("normal");
        boolean reject = mode.equals("reject");
        var slow = new Slow();
        var second = new Second();
        var late = new Late();
        var ordinary = new Ordinary();
        var pool = new Executor(slow, reject, normal ? 2 : 1);
        ThreadPoolManager.executor = pool;
        var error = new AtomicReference<Throwable>();
        var owner = new Thread(() -> {
            try {
                new BaseLoad() {
                    @Override public void onPackageLoaded() {
                        initHook(slow);
                        initHook(second);
                        initHook(ordinary, () -> {
                            if (normal) check(installed.equals(List.of("Slow", "Second")), "condition ran before ordered installation");
                            else check(DexKit.closes == 0, "early close before ordinary hook");
                            return true;
                        });
                        initHook(late);
                    }
                }.onLoad(new PackageTarget());
                check(Thread.currentThread().isInterrupted() == mode.equals("interrupt"), "owner interrupt status changed");
            } catch (Throwable t) { error.set(t); }
        });
        owner.start();
        try {
            await(pool.secondSubmission);
            if (mode.equals("interrupt")) owner.interrupt();
            if (!normal) {
                await(slow.interrupted); // Cancellation happened; the worker deliberately ignores it.
                check(owner.isAlive() && DexKit.closes == 0, "bridge was closed on Future completion rather than worker exit");
            }
        } finally {
            slow.release.countDown();
            owner.join(5_000);
            pool.shutdownNow();
        }
        if (error.get() != null) throw new AssertionError(error.get());
        check(!owner.isAlive() && DexKit.closes == 1, "session did not close exactly once");
        if (normal) {
            check(installed.equals(List.of("Slow", "Second", "Ordinary", "Late")), "normal installation order changed");
            check(BaseLoad.getHotReloadBlockReason() == null, "normal initialization rejected for reload");
        } else {
            check(installed.equals(List.of("Ordinary")) && second.scans == 0 && late.scans == 0,
                "aborted batch installed or admitted more DexKit work");
            check(BaseLoad.getHotReloadBlockReason() != null, "aborted initialization accepted for reload");
        }
    }

    public static void main(String[] args) throws Exception {
        run("normal");
        run("interrupt");
        run("reject");
        System.out.println("PASS: ordered DexKit batching, interrupt, rejection and actual worker exit before bridge close");
    }
}

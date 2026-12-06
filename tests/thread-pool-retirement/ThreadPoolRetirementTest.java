// SPDX-License-Identifier: AGPL-3.0-or-later
import com.sevtinge.hyperceiler.libhook.utils.api.ThreadPoolManager;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public class ThreadPoolRetirementTest {
    private static final class Task implements Runnable {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        @Override public void run() {
            entered.countDown();
            // A native call cannot be assumed to exit on Java interruption.
            boolean waiting = true;
            while (waiting) {
                try { release.await(); waiting = false; }
                catch (InterruptedException ignored) {}
            }
        }
    }

    private static void check(boolean result, String error) {
        if (!result) throw new AssertionError(error);
    }

    public static void main(String[] args) throws Exception {
        Task first = new Task();
        ExecutorService firstPool = ThreadPoolManager.getInstance();
        firstPool.submit(first);
        try {
            check(first.entered.await(3, TimeUnit.SECONDS), "task did not start");
            check(!ThreadPoolManager.shutdownAndAwait(1, TimeUnit.MILLISECONDS), "active task retired before exit");
            check(!ThreadPoolManager.shutdownAndAwait(1, TimeUnit.MILLISECONDS), "timed-out pool was forgotten");
            ExecutorService replacement = ThreadPoolManager.getInstance();
            check(replacement != firstPool, "ordinary work reused shut-down pool");
            check(replacement.submit(() -> 42).get(3, TimeUnit.SECONDS) == 42, "replacement rejected ordinary work");
            check(!ThreadPoolManager.shutdownAndAwait(1, TimeUnit.MILLISECONDS), "old pool hidden by replacement");
        } finally {
            first.release.countDown();
            firstPool.awaitTermination(3, TimeUnit.SECONDS);
        }
        check(ThreadPoolManager.shutdownAndAwait(1, TimeUnit.SECONDS), "terminated old pool still blocks cleanup");

        Task interrupted = new Task();
        ExecutorService orderly = ThreadPoolManager.getInstance();
        orderly.submit(interrupted);
        try {
            check(interrupted.entered.await(3, TimeUnit.SECONDS), "orderly task not started");
            ThreadPoolManager.shutdown();
            check(ThreadPoolManager.getInstance() != orderly, "orderly shutdown no longer permits fresh work");
            Thread.currentThread().interrupt();
            check(!ThreadPoolManager.shutdownAndAwait(1, TimeUnit.SECONDS), "interrupted cleanup succeeded");
            check(Thread.interrupted(), "interrupt status lost");
            check(!ThreadPoolManager.shutdownAndAwait(1, TimeUnit.MILLISECONDS), "orderly retired pool forgotten after interrupt");
        } finally {
            interrupted.release.countDown();
            orderly.awaitTermination(3, TimeUnit.SECONDS);
        }
        check(ThreadPoolManager.shutdownAndAwait(1, TimeUnit.SECONDS), "fully retired pools not cleared");
        System.out.println("PASS: repeated timeout, replacement, orderly shutdown and interrupt retain retirement until exit");
    }
}

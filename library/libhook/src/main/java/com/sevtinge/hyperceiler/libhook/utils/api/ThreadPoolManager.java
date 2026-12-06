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
package com.sevtinge.hyperceiler.libhook.utils.api;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 线程池管理器
 */
public class ThreadPoolManager {
    private static final int NUM_THREADS = 5;
    private static volatile ExecutorService executor;
    // 守护在类锁下；允许普通调用新建池，但不能丢失仍持有旧模块的工作。
    private static final List<ExecutorService> retiring = new ArrayList<>();

    public static ExecutorService getInstance() {
        ExecutorService current = executor;
        if (current != null && !current.isShutdown()) return current;
        synchronized (ThreadPoolManager.class) {
            current = executor;
            if (current == null || current.isShutdown()) {
                retireCurrent();
                current = Executors.newFixedThreadPool(NUM_THREADS);
                executor = current;
            }
            return current;
        }
    }

    public static void execute(Runnable task) {
        getInstance().execute(task);
    }

    public static Future<?> submit(Runnable task) {
        return getInstance().submit(task);
    }

    public static synchronized void shutdown() {
        retireCurrent();
    }

    private static void retireCurrent() {
        retiring.removeIf(ExecutorService::isTerminated);
        ExecutorService current = executor;
        if (current == null) return;
        current.shutdown();
        if (!current.isTerminated()) retiring.add(current);
        executor = null;
    }

    /**
     * 结束模块线程池，并明确返回线程是否真的已经退出。
     *
     * <p>热重载不能把仍可能持有旧 module classloader 的线程当作已清理；调用方必须在
     * 返回 {@code false} 时拒绝本次重载，而不是继续切换 generation。</p>
     */
    public static synchronized boolean shutdownAndAwait(long timeout, TimeUnit unit) {
        retireCurrent();
        if (retiring.isEmpty()) return true;
        long budget = unit.toNanos(timeout);
        try {
            if (awaitRetiring(budget)) return true;
            interruptRetiring();
            return awaitRetiring(budget);
        } catch (InterruptedException e) {
            interruptRetiring();
            Thread.currentThread().interrupt();
            return false;
        } finally {
            retiring.removeIf(ExecutorService::isTerminated);
        }
    }

    private static boolean awaitRetiring(long budget) throws InterruptedException {
        long start = System.nanoTime();
        for (ExecutorService pool : retiring) {
            if (pool.isTerminated()) continue;
            long elapsed = System.nanoTime() - start;
            long remaining = elapsed >= budget ? 0 : budget - elapsed;
            if (!pool.awaitTermination(remaining, TimeUnit.NANOSECONDS)) return false;
        }
        return true;
    }

    private static void interruptRetiring() {
        for (ExecutorService pool : retiring) {
            for (Runnable pending : pool.shutdownNow()) {
                if (pending instanceof Future<?> future) future.cancel(false);
            }
        }
    }
}

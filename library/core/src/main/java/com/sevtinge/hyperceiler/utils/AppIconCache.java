/*
 * This file is part of HyperCeiler.

 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.utils;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.LruCache;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import me.zhanghai.android.appiconloader.AppIconLoader;

/**
 * 按目标尺寸标准化加载应用图标，并基于 Bitmap 做 LRU 缓存。
 */
public class AppIconCache {

    private static final int DEFAULT_ICON_SIZE_DP = 40;
    private static final float RELOADED_ICON_CONTENT_SCALE = 1.16f;

    private static final LruCache<CacheKey, Bitmap> sCache;
    private static final Map<Integer, AppIconLoader> sLoaders = new ConcurrentHashMap<>();
    private static final Map<String, Long> sPackageGenerations = new ConcurrentHashMap<>();
    private static final AtomicLong sNextPackageGeneration = new AtomicLong();

    private static volatile boolean sWatchingPackages;
    private static volatile Boolean sShouldShrink;

    static {
        int maxMemoryKB = (int) (Runtime.getRuntime().maxMemory() / 1024);
        // 使用最大内存的 1/8 作为位图缓存上限，sizeOf 以 KB 计。
        sCache = new LruCache<>(Math.max(1024, maxMemoryKB / 8)) {
            @Override
            protected int sizeOf(@NonNull CacheKey key, @NonNull Bitmap value) {
                return Math.max(1, value.getByteCount() / 1024);
            }
        };
    }

    private AppIconCache() {}

    /** 包变更广播到达后，同包重装或升级不会命中上一安装世代。 */
    public static long getPackageGeneration(@NonNull Context context, @NonNull String packageName) {
        if (!sWatchingPackages) {
            synchronized (sPackageGenerations) {
                if (!sWatchingPackages) {
                    IntentFilter filter = new IntentFilter();
                    filter.addAction(Intent.ACTION_PACKAGE_ADDED);
                    filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
                    filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
                    filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
                    filter.addDataScheme("package");
                    context.getApplicationContext().registerReceiver(new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context context, Intent intent) {
                            Uri data = intent.getData();
                            String packageName = data != null ? data.getSchemeSpecificPart() : null;
                            if (packageName != null) {
                                // 不为未请求过的包积累世代；旧位图随原有 LRU 淘汰。
                                sPackageGenerations.remove(packageName);
                            }
                        }
                    }, filter, Context.RECEIVER_NOT_EXPORTED);
                    sWatchingPackages = true;
                }
            }
        }
        return sPackageGenerations.computeIfAbsent(packageName, key -> sNextPackageGeneration.incrementAndGet());
    }

    public static boolean isPackageGenerationCurrent(@NonNull String packageName, long generation) {
        Long current = sPackageGenerations.get(packageName);
        return current != null && current == generation;
    }

    @Nullable
    public static Drawable getCached(@NonNull Context context, @NonNull String packageName, int sizePx) {
        Context appContext = context.getApplicationContext();
        long generation = getPackageGeneration(appContext, packageName);
        return newIcon(appContext, getCachedBitmap(appContext, packageName, sizePx, generation));
    }

    @Nullable
    public static Drawable loadIcon(@NonNull Context context, @NonNull String packageName, int sizePx) {
        Context appContext = context.getApplicationContext();
        return loadIcon(appContext, packageName, sizePx, getPackageGeneration(appContext, packageName));
    }

    @Nullable
    private static Drawable loadIcon(Context appContext, String packageName, int sizePx, long generation) {
        try {
            PackageManager pm = appContext.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            return newIcon(appContext, loadBitmap(appContext, info, sizePx, generation));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void loadIconAsync(@NonNull Context context, @NonNull String packageName,
                                     int sizePx, @NonNull IconCallback callback) {
        Context appContext = context.getApplicationContext();
        long generation = getPackageGeneration(appContext, packageName);
        Drawable cached = newIcon(appContext, getCachedBitmap(appContext, packageName, sizePx, generation));
        if (cached != null) {
            callback.onIconLoaded(cached);
            return;
        }

        ThreadUtils.getBackgroundExecutor().execute(() -> {
            Drawable icon = loadIcon(appContext, packageName, sizePx, generation);
            ThreadUtils.postOnMainThread(() -> callback.onIconLoaded(
                isPackageGenerationCurrent(packageName, generation) ? icon : null));
        });
    }

    @Nullable
    private static Drawable newIcon(Context context, @Nullable Bitmap bitmap) {
        return bitmap != null ? new BitmapDrawable(context.getResources(), bitmap) : null;
    }

    @Nullable
    public static Bitmap getCachedBitmap(@NonNull Context context, @NonNull String packageName, int sizePx, long generation) {
        Bitmap cached = sCache.get(new CacheKey(packageName, resolveSizePx(context, sizePx), generation));
        return isPackageGenerationCurrent(packageName, generation) ? cached : null;
    }

    @Nullable
    public static Bitmap loadBitmap(@NonNull Context context, @NonNull ApplicationInfo info, int sizePx, long generation) {
        int resolvedSize = resolveSizePx(context, sizePx);
        CacheKey key = new CacheKey(info.packageName, resolvedSize, generation);
        if (!isPackageGenerationCurrent(info.packageName, generation)) {
            return null;
        }
        Bitmap cached = sCache.get(key);
        if (cached != null) {
            return cached;
        }

        Bitmap bitmap = loadBitmapInternal(context, info, resolvedSize);
        if (!isPackageGenerationCurrent(info.packageName, generation)) {
            return null;
        }
        if (bitmap != null) {
            sCache.put(key, bitmap);
        }
        return bitmap;
    }

    /** 首页行可以临时使用原始图标；调用方不将该结果当成标准化缓存。 */
    @Nullable
    public static Bitmap loadFallbackBitmap(@NonNull Context context, @NonNull ApplicationInfo info, int sizePx) {
        try {
            Drawable fallback = info.loadIcon(context.getPackageManager());
            return drawableToBitmap(fallback, resolveSizePx(context, sizePx));
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Bitmap loadBitmapInternal(@NonNull Context context, @NonNull ApplicationInfo info, int sizePx) {
        try {
            // 复用 AppIconLoader 的系统图标标准化逻辑，避免小图标在不同容器里观感不一致。
            // 对重新加载出来的应用图标请求更大的源尺寸，再居中绘制到目标画布上，
            // 用更清晰的方式补偿系统安全区带来的视觉偏小问题。
            int loaderSize = Math.max(sizePx, Math.round(sizePx * RELOADED_ICON_CONTENT_SCALE));
            AppIconLoader loader = sLoaders.computeIfAbsent(loaderSize,
                ignored -> new AppIconLoader(loaderSize, shouldShrink(context), context));
            Bitmap bitmap = loader.loadIcon(info, false);
            return bitmap != null ? centerCropToTargetSize(bitmap, sizePx) : null;
        } catch (Throwable ignored) {
            return loadFallbackBitmap(context, info, sizePx);
        }
    }

    private static boolean shouldShrink(@NonNull Context context) {
        Boolean cached = sShouldShrink;
        if (cached != null) {
            return cached;
        }
        synchronized (AppIconCache.class) {
            if (sShouldShrink == null) {
                boolean shrink = false;
                try {
                    shrink = context.getApplicationInfo().loadIcon(context.getPackageManager()) instanceof AdaptiveIconDrawable;
                } catch (Throwable ignored) {
                }
                sShouldShrink = shrink;
            }
            return Boolean.TRUE.equals(sShouldShrink);
        }
    }

    private static int resolveSizePx(@NonNull Context context, int sizePx) {
        if (sizePx > 0) {
            return sizePx;
        }
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            DEFAULT_ICON_SIZE_DP,
            context.getResources().getDisplayMetrics()
        ));
    }

    @Nullable
    private static Bitmap drawableToBitmap(@Nullable Drawable drawable, int sizePx) {
        if (drawable == null) {
            return null;
        }
        Bitmap bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, sizePx, sizePx);
        drawable.draw(canvas);
        return bitmap;
    }

    @NonNull
    private static Bitmap centerCropToTargetSize(@NonNull Bitmap bitmap, int sizePx) {
        if (bitmap.getWidth() == sizePx && bitmap.getHeight() == sizePx) {
            return bitmap;
        }

        Bitmap output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        float left = (sizePx - bitmap.getWidth()) / 2f;
        float top = (sizePx - bitmap.getHeight()) / 2f;
        canvas.drawBitmap(bitmap, left, top, paint);
        return output;
    }

    public interface IconCallback {
        void onIconLoaded(@Nullable Drawable icon);
    }

    private record CacheKey(String packageName, int sizePx, long generation) {}
}

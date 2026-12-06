package com.sevtinge.hyperceiler.home;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.LocaleList;
import android.text.TextUtils;

import com.sevtinge.hyperceiler.utils.AppIconCache;
import com.sevtinge.hyperceiler.utils.LanguageHelper;
import com.sevtinge.hyperceiler.utils.ThreadUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public class IconTitleLoader {

    private static final Object sLock = new Object();
    private static final Map<LabelKey, LabelEntry> sLabelCache = new HashMap<>();
    private static final Map<RequestKey, Pending> sInFlight = new HashMap<>();
    private static volatile int sLabelCacheGeneration;

    public record AppInfo(Drawable icon, CharSequence label) {}

    public static AppInfo getCached(Context context, String pkg, int iconSizePx) {
        RequestKey key = requestKey(context, pkg, iconSizePx, getLocaleSnapshot(context), sLabelCacheGeneration);
        Context appContext = context.getApplicationContext();
        Loaded cached;
        synchronized (sLock) {
            cached = getCached(key, appContext);
        }
        return cached != null && key.isCurrent() ? cached.forRow(appContext) : null;
    }

    public static void load(Context context, String pkg, int iconSizePx, LoadCallback callback) {
        RequestKey key = requestKey(context, pkg, iconSizePx, getLocaleSnapshot(context), sLabelCacheGeneration);
        request(context, key, new Row(context, callback), null);
    }

    /** 批量预加载首页的标题与图标，不占住工作线程等待同批任务。 */
    public static void preloadAll(Context context, List<String> packageNames, int iconSizePx, Runnable onComplete) {
        Set<String> packages = new LinkedHashSet<>(packageNames);
        packages.remove(null);
        if (packages.isEmpty()) {
            onComplete.run();
            return;
        }

        Locale locale = getLocaleSnapshot(context);
        int generation = sLabelCacheGeneration;
        Batch batch = new Batch(context, locale, generation, new AtomicInteger(packages.size()), onComplete);
        for (String pkg : packages) {
            request(context, requestKey(context, pkg, iconSizePx, locale, generation), null, batch);
        }
    }

    public static void clearLabelCache() {
        synchronized (sLock) {
            ++sLabelCacheGeneration;
            sLabelCache.clear();
        }
    }

    private static RequestKey requestKey(Context context, String pkg, int size, Locale locale, int generation) {
        return new RequestKey(new LabelKey(pkg, locale), size, AppIconCache.getPackageGeneration(context, pkg), generation);
    }

    private static void request(Context context, RequestKey key, Row row, Batch batch) {
        Context appContext = context.getApplicationContext();
        Loaded cached;
        Pending start = null;
        synchronized (sLock) {
            cached = getCached(key, appContext);
            if (cached == null) {
                Pending pending = sInFlight.get(key);
                if (pending == null) {
                    start = pending = new Pending();
                    sInFlight.put(key, pending);
                }
                if (row != null) pending.rows.add(row);
                if (batch != null) pending.batches.add(batch);
            }
        }
        if (cached != null) {
            if (row != null && key.isCurrent()) row.callback.onReady(cached.forRow(appContext));
            if (batch != null && batch.finishedPackage()) batch.publish();
        } else if (start != null) {
            Pending pending = start;
            ThreadUtils.getBackgroundExecutor().execute(() -> resolve(context, appContext, key, pending));
        }
    }

    private static Loaded getCached(RequestKey key, Context appContext) {
        if (!key.isCurrent()) return null;
        CharSequence label = getCachedLabel(key);
        if (label == null) return null;
        Bitmap bitmap = AppIconCache.getCachedBitmap(appContext, key.label.pkg, key.size, key.packageGeneration);
        return bitmap != null ? new Loaded(bitmap, label) : null;
    }

    private static CharSequence getCachedLabel(RequestKey key) {
        LabelEntry entry = sLabelCache.get(key.label);
        return entry != null && entry.packageGeneration == key.packageGeneration ? entry.label : null;
    }

    private static void resolve(Context context, Context appContext, RequestKey key, Pending pending) {
        ApplicationInfo info = null;
        CharSequence label = null;
        Bitmap bitmap = null;
        try {
            if (key.isCurrent()) {
                PackageManager pm = context.getPackageManager();
                info = pm.getApplicationInfo(key.label.pkg, 0);
                synchronized (sLock) {
                    label = getCachedLabel(key);
                }
                if (label == null) label = loadLabel(context, info, pm, key.label.locale);
                bitmap = AppIconCache.loadBitmap(appContext, info, key.size, key.packageGeneration);
            }
        } catch (Exception ignored) {
        } finally {
            synchronized (sLock) {
                if (label != null && key.isCurrent()) {
                    sLabelCache.put(key.label, new LabelEntry(key.packageGeneration, label));
                }
                // 先摘除在途条目。批次通知触发的重新绑定以及后续重试不会挂到已结束的请求。
                sInFlight.remove(key);
            }
            if (bitmap == null && info != null && label != null && !pending.rows.isEmpty() && key.isCurrent()) {
                bitmap = AppIconCache.loadFallbackBitmap(appContext, info, key.size);
            }
            dispatch(appContext, key, pending, label != null ? new Loaded(bitmap, label) : null);
        }
    }

    private static void dispatch(Context appContext, RequestKey key, Pending pending, Loaded loaded) {
        List<Batch> finished = new ArrayList<>();
        for (Batch batch : pending.batches) {
            if (batch.finishedPackage()) finished.add(batch);
        }
        if ((loaded == null || pending.rows.isEmpty()) && finished.isEmpty()) return;
        ThreadUtils.postOnMainThread(() -> {
            if (loaded != null) {
                for (Row row : pending.rows) {
                    if (key.isCurrent() && key.label.locale.equals(getLocaleSnapshot(row.context))) {
                        row.callback.onReady(loaded.forRow(appContext));
                    }
                }
            }
            for (Batch batch : finished) batch.publish();
        });
    }

    private record LabelKey(String pkg, Locale locale) {}

    private record LabelEntry(long packageGeneration, CharSequence label) {}

    private record RequestKey(LabelKey label, int size, long packageGeneration, int labelGeneration) {
        boolean isCurrent() {
            return labelGeneration == sLabelCacheGeneration
                && AppIconCache.isPackageGenerationCurrent(label.pkg, packageGeneration);
        }
    }

    private record Row(Context context, LoadCallback callback) {}

    private record Batch(Context context, Locale locale, int generation, AtomicInteger remaining, Runnable onComplete) {
        boolean finishedPackage() {
            return remaining.decrementAndGet() == 0;
        }

        void publish() {
            if (generation == sLabelCacheGeneration && locale.equals(getLocaleSnapshot(context))) onComplete.run();
        }
    }

    private record Loaded(Bitmap bitmap, CharSequence label) {
        AppInfo forRow(Context context) {
            // 可共享位图，但每个绑定独享 Drawable（边界、回调和可变状态）。
            Drawable icon = bitmap != null ? new BitmapDrawable(context.getResources(), bitmap).mutate() : null;
            return new AppInfo(icon, label);
        }
    }

    private static class Pending {
        final List<Row> rows = new ArrayList<>();
        final List<Batch> batches = new ArrayList<>();
    }

    private static CharSequence loadLabel(Context context, ApplicationInfo info, PackageManager pm, Locale locale) {
        if (info.nonLocalizedLabel != null) {
            return info.nonLocalizedLabel;
        }
        if (info.labelRes != 0) {
            try {
                Context packageContext = context.createPackageContext(info.packageName, 0);
                Configuration configuration = new Configuration(packageContext.getResources().getConfiguration());
                LocaleList localeList = new LocaleList(locale);
                configuration.setLocales(localeList);
                configuration.setLocale(locale);
                // 目标包资源要套用当前页面语言，否则会退回系统语言标题。
                Context localizedPackageContext = packageContext.createConfigurationContext(configuration);
                CharSequence localized = localizedPackageContext.getText(info.labelRes);
                if (!TextUtils.isEmpty(localized)) {
                    return localized;
                }
            } catch (Exception ignored) {
            }
        }

        CharSequence fallback = info.loadLabel(pm);
        return TextUtils.isEmpty(fallback) ? info.packageName : fallback;
    }

    private static Locale getLocaleSnapshot(Context context) {
        return LanguageHelper.getCurrentLocale(context);
    }

    public interface LoadCallback {
        void onReady(AppInfo info);
    }
}

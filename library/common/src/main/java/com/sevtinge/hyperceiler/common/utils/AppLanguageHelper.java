package com.sevtinge.hyperceiler.common.utils;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.os.LocaleList;

import com.sevtinge.hyperceiler.common.R;
import com.sevtinge.hyperceiler.common.log.AndroidLog;

import java.util.Locale;

/**
 * 语言切换工具类。
 *
 * <p>实现原则：尽量不造轮子，直接使用 Android 13+ 的 per-app language 平台 API：
 * {@link LocaleManager#setApplicationLocales(LocaleList)} /
 * {@link LocaleManager#getApplicationLocales()}。系统会自动持久化用户选择、
 * 重启 Activity、同步 Configuration 与 Locale.getDefault()，无需我们再做
 * attachBaseContext 包装、Locale.setDefault、resources.updateConfiguration、
 * Activity#recreate 等手工操作。
 *
 * <p>同时把所选索引镜像写入 {@link AppSettingsStore}，仅用于让 Xposed 模块端
 * 通过 PrefsBridge 读取，不参与 UI 进程的语言应用流程。
 */
public class AppLanguageHelper {
    private static final String TAG = "AppLanguageHelper";

    // 保持原有持久化索引：0 为英语，1 为简体中文。
    private static final Locale SIMPLIFIED = Locale.forLanguageTag("zh-Hans-CN");
    private static final int[] APP_LANGUAGE_LABELS = {R.string.settings_app_en, R.string.settings_app_zh_cn};

    private AppLanguageHelper() {
    }

    /** 同步语言镜像；升级时将不再提供的显式语言迁到支持项，未显式设置者继续跟随系统。 */
    public static void init(Context context) {
        syncStoredIndexFromSystem(context);
    }

    private static void applyLanguage(Context context, int index) {
        int normalized = index == 1 ? 1 : 0;
        if (applySystemLocales(context, normalized == 1 ? SIMPLIFIED : Locale.ENGLISH)) {
            AppSettingsStore.setAppLanguageIndex(context, normalized);
        }
    }

    public static void setIndexLanguage(Activity activity, int index, boolean recreate) {
        // recreate 参数已无用：LocaleManager.setApplicationLocales() 自身会重启 Activity
        // （或在 handleConfigChanges=locale 的场景保持当前 Activity）。保留签名仅为兼容旧调用。
        applyLanguage(activity, index);
    }

    public static void clearLanguage(Context context) {
        // 传入空 LocaleList 让系统回到“跟随系统语言”。
        if (applySystemLocales(context, null)) AppSettingsStore.clearAppLanguageIndex(context);
    }

    /**
     * OOBE 完成时调用：如果用户从未显式选过语言，把当前生效的语言固化到 App 上，
     * 避免后续系统语言变化把 App 显示语言带偏。
     *
     * <p>实现：读取系统当前生效的 {@link LocaleList}（即 OOBE 期间用户在引导页
     * 选择的那一项；若未选择则为当前资源语言），落到两种支持的语言后写回。
     */
    public static void freezeCurrentLocaleIfUnset(Context context) {
        if (hasExplicitLanguage(context)) {
            return;
        }
        int idx = getCurrentLanguageIndex(context);
        applyLanguage(context, idx);
    }

    // ============================================================
    //  Query API — 供 UI / 搜索 / 通知 / Xposed 模块端等使用
    // ============================================================

    public static String getLanguage(Context context) {
        return getCurrentLanguageIndex(context) == 1 ? "zh_CN" : "en";
    }

    public static Locale getCurrentLocale(Context context) {
        LocaleList applied = getApplicationLocalesSafe(context);
        if (applied != null && !applied.isEmpty()) {
            Locale selected = applied.get(0);
            return supported(selected) ? selected : fallbackForLegacy(selected);
        }
        if (context == null) return fallbackForLegacy(Locale.getDefault());
        // 跟随系统时不要改写平台语言。按 Android 实际选择的资源项识别应用内容语言，
        // 而非假定系统首选项也在本包支持范围内。
        boolean chinese = "zh_CN".equals(context.getString(R.string.app_content_locale));
        LocaleList locales = context.getResources().getConfiguration().getLocales();
        for (int i = 0; i < locales.size(); i++) {
            Locale candidate = locales.get(i);
            if (supported(candidate) && ("zh".equals(candidate.getLanguage()) == chinese)) return candidate;
        }
        return chinese ? SIMPLIFIED : Locale.ENGLISH;
    }

    public static int getCurrentLanguageIndex(Context context) {
        return "zh".equals(getCurrentLocale(context).getLanguage()) ? 1 : 0;
    }

    public static CharSequence[] getLanguageEntries(Context context) {
        CharSequence[] entries = new CharSequence[APP_LANGUAGE_LABELS.length];
        for (int i = 0; i < APP_LANGUAGE_LABELS.length; i++) {
            entries[i] = context.getText(APP_LANGUAGE_LABELS[i]);
        }
        return entries;
    }

    public static CharSequence[] getLanguageEntryValues() {
        CharSequence[] values = new CharSequence[APP_LANGUAGE_LABELS.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = Integer.toString(i);
        }
        return values;
    }

    public static boolean hasExplicitLanguage(Context context) {
        LocaleList applied = getApplicationLocalesSafe(context);
        return applied != null && !applied.isEmpty();
    }

    /**
     * attachBaseContext 兼容入口。
     *
     * <p>Android 13+ per-app language 由系统在 Activity 创建前注入 Configuration，
     * 不再需要我们手工 createConfigurationContext。这里直接返回 base，保留方法仅为
     * 让既有 attachBaseContext 调用点无需修改即可继续工作。
     */
    public static Context wrapContext(Context base) {
        return base;
    }

    private static boolean supported(Locale locale) {
        if ("en".equals(locale.getLanguage())) return true;
        if (!"zh".equals(locale.getLanguage())) return false;
        if (!locale.getScript().isEmpty()) return "Hans".equals(locale.getScript()) && !"ME".equals(locale.getCountry());
        return switch (locale.getCountry()) {
            case "TW", "HK", "MO", "ME" -> false;
            default -> true;
        };
    }

    private static Locale fallbackForLegacy(Locale locale) {
        return "zh".equals(locale.getLanguage()) ? SIMPLIFIED : Locale.ENGLISH;
    }

    /**
     * 把目标 Locale 设置为 App 当前生效的语言。
     *
     * @param locale 为 null 表示清除 per-app locale，回到“跟随系统”。
     */
    private static boolean applySystemLocales(Context context, Locale locale) {
        LocaleManager manager = getLocaleManager(context);
        if (manager == null) return false;
        LocaleList target = locale == null
            ? LocaleList.getEmptyLocaleList()
            : new LocaleList(locale);
        try {
            manager.setApplicationLocales(target);
            return true;
        } catch (RuntimeException t) {
            AndroidLog.w(TAG, "setApplicationLocales failed: " + t.getMessage());
            return false;
        }
    }

    /**
     * 启动时把系统已生效的 per-app locale 同步回 {@link AppSettingsStore}，
     * 让 Xposed 模块端通过 PrefsBridge 始终读到最新索引。
     */
    private static void syncStoredIndexFromSystem(Context context) {
        LocaleList applied = getApplicationLocalesSafe(context);
        if (applied == null) return; // 服务不可读，不假装用户已选择某种语言。
        if (applied.isEmpty()) {
            // 升级时系统可能已经清除了不再支持的覆盖。保持跟随系统，清掉失效镜像。
            int stored = AppSettingsStore.getAppLanguageIndex(context, -1);
            if (stored > 1) AppSettingsStore.clearAppLanguageIndex(context);
            return;
        }
        Locale old = applied.get(0);
        Locale effective = supported(old) ? old : fallbackForLegacy(old);
        if (!effective.equals(old) && !applySystemLocales(context, effective)) return;
        int idx = "zh".equals(effective.getLanguage()) ? 1 : 0;
        if (AppSettingsStore.getAppLanguageIndex(context, -1) != idx) {
            AppSettingsStore.setAppLanguageIndex(context, idx);
        }
    }

    private static LocaleList getApplicationLocalesSafe(Context context) {
        LocaleManager manager = getLocaleManager(context);
        if (manager == null) {
            return null;
        }
        try {
            return manager.getApplicationLocales();
        } catch (Throwable t) {
            AndroidLog.w(TAG, "getApplicationLocales failed: " + t.getMessage());
            return null;
        }
    }

    private static LocaleManager getLocaleManager(Context context) {
        if (context == null) {
            return null;
        }
        return context.getSystemService(LocaleManager.class);
    }
}

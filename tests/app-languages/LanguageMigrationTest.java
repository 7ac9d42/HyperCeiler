// SPDX-License-Identifier: AGPL-3.0-or-later
import android.app.Activity;
import android.os.LocaleList;
import com.sevtinge.hyperceiler.common.utils.AppLanguageHelper;
import com.sevtinge.hyperceiler.common.utils.AppSettingsStore;
import java.util.Arrays;
import java.util.Locale;

public class LanguageMigrationTest {
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }

    public static void main(String[] args) {
        Activity activity = new Activity();
        check(Arrays.equals(AppLanguageHelper.getLanguageEntries(activity), new String[]{"English", "简体中文"}));
        check(Arrays.equals(AppLanguageHelper.getLanguageEntryValues(), new String[]{"0", "1"}));
        for (String tag : new String[]{"en", "en-US", "zh-CN", "zh-Hans-CN", "zh-SG", "zh-TW", "zh-HK", "zh-ME", "ja-JP", "de-DE"}) {
            Locale old = Locale.forLanguageTag(tag);
            int expected = old.getLanguage().equals("zh") ? 1 : 0;
            boolean migrate = tag.matches("zh-(TW|HK|ME)|ja-JP|de-DE");
            activity.manager.selected = new LocaleList(old);
            activity.manager.writes = 0;
            AppSettingsStore.stored = 12;
            AppLanguageHelper.init(activity);
            AppLanguageHelper.init(activity);
            check(AppSettingsStore.stored == expected && AppLanguageHelper.getCurrentLanguageIndex(activity) == expected);
            check(activity.manager.writes == (migrate ? 1 : 0));
            check(!migrate || activity.manager.selected.get(0).toLanguageTag().equals(expected == 1 ? "zh-Hans-CN" : "en"));
        }
        activity.manager.selected = new LocaleList();
        activity.system = new LocaleList(Locale.JAPANESE, Locale.forLanguageTag("zh-CN"));
        activity.resource = "zh_CN";
        AppSettingsStore.stored = 12;
        AppLanguageHelper.init(activity);
        check(AppSettingsStore.stored == -1 && activity.manager.selected.isEmpty());
        check(AppLanguageHelper.getLanguage(activity).equals("zh_CN"));
        activity.resource = "en";
        activity.system = new LocaleList(Locale.JAPANESE);
        check(AppLanguageHelper.getLanguage(activity).equals("en"));
        AppLanguageHelper.freezeCurrentLocaleIfUnset(activity);
        check(activity.manager.selected.get(0).equals(Locale.ENGLISH));
        AppLanguageHelper.setIndexLanguage(activity, 1, true);
        check(AppSettingsStore.stored == 1 && AppLanguageHelper.getLanguage(activity).equals("zh_CN"));
        AppLanguageHelper.clearLanguage(activity);
        check(AppSettingsStore.stored == -1 && activity.manager.selected.isEmpty());
        activity.manager.selected = new LocaleList(Locale.JAPANESE);
        AppSettingsStore.stored = 4;
        activity.manager.reject = true;
        AppLanguageHelper.init(activity);
        check(AppSettingsStore.stored == 4 && activity.manager.selected.get(0).equals(Locale.JAPANESE));
        activity.service = false;
        AppLanguageHelper.init(activity);
        check(AppSettingsStore.stored == 4);
        System.out.println("PASS: bilingual picker, stable indices, old overrides, follow-system, OOBE, platform failure");
    }
}

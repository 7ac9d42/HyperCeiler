import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;

import com.sevtinge.hyperceiler.libhook.utils.api.ThreadPoolManager;
import com.sevtinge.hyperceiler.search.SearchHelper;
import com.sevtinge.hyperceiler.search.data.AppDatabase;
import com.sevtinge.hyperceiler.search.data.ModDao;
import com.sevtinge.hyperceiler.search.data.ModEntity;
import com.sevtinge.hyperceiler.utils.LanguageHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class SearchIndexTest {
    private static final String NS = "xmlns:android=\"http://schemas.android.com/apk/res/android\" "
        + "xmlns:app=\"http://schemas.android.com/apk/res-auto\"";
    private static final String GROUP = "Group";
    private static final Locale EN = Locale.ENGLISH;
    private static final Locale ZH = Locale.SIMPLIFIED_CHINESE;

    private static final class PageSet extends SearchRouteTest.TestResources {
        final CountDownLatch childEntered = new CountDownLatch(1);
        final CountDownLatch resumeChild = new CountDownLatch(1);
        boolean slowChild;
        boolean brokenChild;
        int scans;

        PageSet(String title, String pkg, int icon) throws Exception {
            put(1, "headers", "<preference-headers " + NS + ">"
                + "<header android:title=\"@string/" + GROUP + "\" android:summary=\"" + pkg
                + "\" android:icon=\"@" + icon + "\" app:inflatedXml=\"@xml/parent\"/>"
                + "</preference-headers>");
            put(2, "parent", "<PreferenceScreen " + NS + ">"
                + "<com.sevtinge.hyperceiler.prefs.XmlPreference app:inflatedXml=\"@xml/child\"/>"
                + "<Preference android:title=\"@string/Parent\" android:key=\"parent\"/>"
                + "</PreferenceScreen>");
            put(3, "child", "<PreferenceScreen " + NS + ">"
                + "<Preference android:title=\"@string/" + title + "\" android:key=\"child\"/>"
                + "</PreferenceScreen>");
        }

        @Override public XmlResourceParser getXml(int id) {
            if (id == 1) scans++;
            if (id == 3) {
                if (brokenChild) throw new IllegalStateException("injected parse failure");
                if (slowChild) {
                    childEntered.countDown();
                    await(resumeChild);
                }
            }
            return super.getXml(id);
        }
    }

    private static final class AppResources extends Resources {
        final Configuration config = new Configuration(null);
        final Map<Configuration, PageSet> pages = new HashMap<>();

        void put(Locale locale, int orientation, PageSet value) {
            Configuration key = new Configuration(null);
            key.setLocale(locale);
            key.orientation = orientation;
            pages.put(key, value);
        }

        @Override public Configuration getConfiguration() { return config; }
        @Override public Resources withConfiguration(Configuration key) {
            PageSet result = pages.get(key);
            if (result == null) throw new AssertionError("unexpected resource key " + key.locale);
            return result;
        }
        @Override public XmlResourceParser getXml(int id) { throw new AssertionError("unfrozen resources"); }
        @Override public String getString(int id) { throw new AssertionError("unfrozen resources"); }
    }

    private static void await(CountDownLatch latch) {
        try {
            check(latch.await(3, TimeUnit.SECONDS), "timed out waiting for fixture");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private static void assertVersion(SearchHelper.SearchResult result, String title, String pkg, int icon) {
        check(result.rows().stream().anyMatch(row -> "child".equals(row.key) && title.equals(row.title)
            && GROUP.equals(row.groupName)), "rows not from " + title);
        check(pkg.equals(result.groups().packages().get(GROUP))
            && Integer.valueOf(icon).equals(result.groups().icons().get(GROUP)), "groups not from " + title);
    }

    public static void main(String[] args) throws Exception {
        AppResources resources = new AppResources();
        Context context = new Context(resources);
        PageSet initial = new PageSet("Initial", "initial.package", 11);
        PageSet old = new PageSet("Old", "old.package", 12);
        PageSet chinese = new PageSet("电池温度", "chinese.package", 13);
        PageSet failing = new PageSet("Replacement", "replacement.package", 14);
        resources.put(EN, 0, initial);
        resources.put(EN, 1, old);
        resources.put(ZH, 1, chinese);
        resources.put(ZH, 2, failing);
        LanguageHelper.current = EN;
        ModEntity persisted = new ModEntity();
        persisted.title = "Persisted";
        AppDatabase.getInstance(context).modDao().insertAll(List.of(persisted));
        initial.brokenChild = true;
        SearchHelper.initIndex(context, false);
        check(SearchHelper.search(context, "all").rows().isEmpty(), "cold start exposed unpaired old rows");
        check(AppDatabase.getInstance(context).modDao().search("*").equals(List.of(persisted)), "cold failure cleared disk rows");
        initial.brokenChild = false;
        SearchHelper.initIndex(context, false);
        var initialResult = SearchHelper.search(context, "all");
        assertVersion(initialResult, "Initial", "initial.package", 11);

        List<Runnable> queued = new ArrayList<>();
        ThreadPoolManager.executor = queued::add;
        SearchHelper.initIndex(context, false);
        check(queued.isEmpty(), "reopening with a published index scheduled a rebuild");

        resources.config.orientation = 1;
        old.slowChild = true;
        SearchHelper.initIndex(context, false);
        check(queued.size() == 1, "changed configuration did not schedule a rebuild");
        SearchHelper.initIndex(context, true);
        check(queued.size() == 1, "equivalent requests did not share their in-flight build");
        var delayed = CompletableFuture.runAsync(queued.removeFirst());
        try {
            await(old.childEntered);
            LanguageHelper.current = ZH;
            SearchHelper.initIndex(context, true);
            queued.removeFirst().run();
            var result = SearchHelper.search(context, "池");
            assertVersion(result, "电池温度", "chinese.package", 13);
            check(result.rows().size() == 1 && result.chineseLocale(), "Chinese substring must use LIKE");
        } finally {
            old.resumeChild.countDown();
        }
        delayed.get(3, TimeUnit.SECONDS);
        assertVersion(SearchHelper.search(context, "池"), "电池温度", "chinese.package", 13);
        assertVersion(initialResult, "Initial", "initial.package", 11);
        check(old.scans == 1 && chinese.scans == 1, "unexpected duplicate scan");

        LanguageHelper.current = EN;
        SearchHelper.initIndex(context, true);
        LanguageHelper.current = ZH;
        queued.removeFirst().run();
        check(old.scans == 2 && chinese.scans == 1, "queued build did not freeze its inputs");
        assertVersion(SearchHelper.search(context, "池"), "电池温度", "chinese.package", 13);

        resources.config.orientation = 2;
        failing.brokenChild = true;
        SearchHelper.initIndex(context, true);
        queued.removeFirst().run();
        assertVersion(SearchHelper.search(context, "池"), "电池温度", "chinese.package", 13);

        failing.brokenChild = false;
        AppDatabase.beforeCommit = () -> { throw new IllegalStateException("injected commit failure"); };
        try {
            SearchHelper.initIndex(context, true);
            queued.removeFirst().run();
            assertVersion(SearchHelper.search(context, "池"), "电池温度", "chinese.package", 13);
        } finally {
            AppDatabase.beforeCommit = () -> {};
        }
        LanguageHelper.current = EN;
        resources.config.orientation = 1;
        SearchHelper.initIndex(context, true);
        var inserting = new CountDownLatch(1);
        var resumeInsert = new CountDownLatch(1);
        ModDao.beforeInsert = () -> {
            inserting.countDown();
            await(resumeInsert);
        };
        var inTransaction = CompletableFuture.runAsync(queued.removeFirst());
        try {
            await(inserting);
            LanguageHelper.current = ZH;
            resources.config.orientation = 2;
            SearchHelper.initIndex(context, true);
        } finally {
            resumeInsert.countDown();
            ModDao.beforeInsert = () -> {};
        }
        inTransaction.get(3, TimeUnit.SECONDS);
        assertVersion(SearchHelper.search(context, "池"), "电池温度", "chinese.package", 13);
        queued.removeFirst().run();
        assertVersion(SearchHelper.search(context, "all"), "Replacement", "replacement.package", 14);
        System.out.println("Search index: PASS (same-key, frozen inputs, stale scan/transaction, parse/commit failure, Chinese, paired snapshots)");
    }
}

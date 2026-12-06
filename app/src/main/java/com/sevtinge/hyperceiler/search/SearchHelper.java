package com.sevtinge.hyperceiler.search;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Color;
import android.text.TextUtils;

import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;

import com.sevtinge.hyperceiler.common.log.AndroidLog;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.home.HomePageFragment;
import com.sevtinge.hyperceiler.libhook.utils.api.ThreadPoolManager;
import com.sevtinge.hyperceiler.prefs.LayoutPreference;
import com.sevtinge.hyperceiler.prefs.PreferenceHeader;
import com.sevtinge.hyperceiler.prefs.XmlPreference;
import com.sevtinge.hyperceiler.search.data.AppDatabase;
import com.sevtinge.hyperceiler.search.data.ModDao;
import com.sevtinge.hyperceiler.search.data.ModEntity;
import com.sevtinge.hyperceiler.utils.LanguageHelper;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public class SearchHelper {

    private static final String TAG = "SearchHelper";

    public static final int MARK_COLOR_VIBRANT = Color.parseColor("#277af7");
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    private static final String APP_NS = "http://schemas.android.com/apk/res-auto";

    private static final int INDEX_VERSION = 1;
    private static final Object REQUEST_LOCK = new Object();
    // Only background threads take this lock: a query must see rows and metadata from the same commit.
    private static final Object INDEX_LOCK = new Object();
    private static final AtomicLong NEXT_REQUEST = new AtomicLong();
    private static final Map<IndexKey, BuildRequest> pending = new HashMap<>();
    private static long lastRequest;
    private static BuildRequest latest;
    private static volatile PublishedIndex published;

    private record PageRoute(String fragment, int xmlResId) {}
    private record IndexKey(Configuration configuration, Locale locale, int headersXmlResId, int version) {}
    private record PublishedIndex(IndexKey key, GroupMetadata groups) {}

    private static final class BuildRequest {
        final IndexKey key;

        BuildRequest(IndexKey key) {
            this.key = key;
        }
    }

    private static final class IndexBuild {
        final List<ModEntity> entities = new ArrayList<>();
        final Set<PageRoute> visited = new HashSet<>();
        final Map<String, String> groupPackages = new HashMap<>();
        final Map<String, Integer> groupIcons = new HashMap<>();
    }

    private static final class SupersededBuild extends RuntimeException {}

    public record GroupMetadata(Map<String, String> packages, Map<String, Integer> icons) {
        static final GroupMetadata EMPTY = new GroupMetadata(Map.of(), Map.of());

        public GroupMetadata {
            packages = Map.copyOf(packages);
            icons = Map.copyOf(icons);
        }
    }

    public record SearchResult(List<ModEntity> rows, GroupMetadata groups, boolean chineseLocale) {
        private static final SearchResult EMPTY = new SearchResult(List.of(), GroupMetadata.EMPTY, false);

        public SearchResult {
            rows = List.copyOf(rows);
        }
    }

    public static void initIndex(Context context, boolean force) {
        long sequence = NEXT_REQUEST.incrementAndGet();
        Context appContext = context.getApplicationContext();
        IndexKey key;
        try {
            key = captureIndexKey(appContext);
        } catch (RuntimeException e) {
            AndroidLog.e(TAG, "Failed to capture search index inputs", e);
            return;
        }
        BuildRequest request;
        synchronized (REQUEST_LOCK) {
            // A slow capture must not become the newest request after a later call registered.
            if (sequence < lastRequest) return;
            lastRequest = sequence;
            BuildRequest existing = pending.get(key);
            if (existing != null) {
                latest = existing;
                return;
            }
            PublishedIndex current = published;
            if (!force && pending.isEmpty() && current != null && key.equals(current.key())) return;
            request = new BuildRequest(key);
            pending.put(key, request);
            latest = request;
        }
        try {
            ThreadPoolManager.getInstance().submit(() -> rebuildIndex(appContext, request));
        } catch (RuntimeException e) {
            finish(request);
            AndroidLog.e(TAG, "Failed to schedule search index build", e);
        }
    }

    private static IndexKey captureIndexKey(Context context) {
        // The application context avoids an old Activity configuration during locale recreation.
        Configuration config = new Configuration(context.getResources().getConfiguration());
        Locale locale = LanguageHelper.getCurrentLocale(context);
        config.setLocale(locale);
        return new IndexKey(config, locale, HomePageFragment.getHomeHeadersResourceId(), INDEX_VERSION);
    }

    private static void finish(BuildRequest request) {
        synchronized (REQUEST_LOCK) {
            removeRequest(request);
        }
    }

    private static void removeRequest(BuildRequest request) {
        pending.remove(request.key, request);
        if (latest == request) latest = null;
    }

    private static boolean canPublish(BuildRequest request, boolean matchesConfiguration) {
        synchronized (REQUEST_LOCK) {
            if (latest == request && matchesConfiguration) return true;
            // Discard under the same lock as admission so a duplicate cannot join a retired build.
            removeRequest(request);
            return false;
        }
    }

    private static void rebuildIndex(Context context, BuildRequest request) {
        IndexKey key = request.key;
        try {
            Resources res = context.createConfigurationContext(new Configuration(key.configuration())).getResources();
            IndexBuild build = new IndexBuild();
            scanHeaders(res, key.headersXmlResId(), build);
            PublishedIndex candidate = new PublishedIndex(key, new GroupMetadata(build.groupPackages, build.groupIcons));

            synchronized (INDEX_LOCK) {
                if (!canPublish(request, true)) return;
                AppDatabase database = AppDatabase.getInstance(context);
                ModDao dao = database.modDao();
                database.runInTransaction(() -> {
                    dao.deleteAll();
                    dao.insertAll(build.entities);
                    // The platform locale can change before the recreated Activity requests its build.
                    if (!canPublish(request, key.equals(captureIndexKey(context)))) throw new SupersededBuild();
                });
                published = candidate;
            }
            AndroidLog.d(TAG, "rebuildIndex: inserted " + build.entities.size() + " entries");
        } catch (SupersededBuild ignored) {
            // A newer request or resource configuration won before the commit gate.
        } catch (IOException | XmlPullParserException | RuntimeException | LinkageError e) {
            AndroidLog.e(TAG, "Failed to rebuild search index", e);
        } finally {
            finish(request);
        }
    }

    private static void scanHeaders(Resources res, int headersXmlResId, IndexBuild build)
        throws IOException, XmlPullParserException {
        try (XmlResourceParser xml = res.getXml(headersXmlResId)) {
            int eventType = xml.getEventType();
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && isPreferenceHeaderTag(xml.getName())) {
                    String fragment = xml.getAttributeValue(ANDROID_NS, "fragment");
                    String titleAttr = xml.getAttributeValue(ANDROID_NS, "title");
                    String summaryAttr = xml.getAttributeValue(ANDROID_NS, "summary");
                    String iconAttr = xml.getAttributeValue(ANDROID_NS, "icon");

                    String groupTitle = resolveStringRef(res, titleAttr);
                    String packageName = resolveStringRef(res, summaryAttr);
                    if (packageName == null) packageName = summaryAttr;
                    int inflatedXml = xml.getAttributeResourceValue(APP_NS, "inflatedXml", 0);
                    int iconResId = resolveResId(iconAttr);

                    if (groupTitle != null && packageName != null) {
                        build.groupPackages.put(groupTitle, packageName);
                    }
                    if (groupTitle != null && iconResId > 0) {
                        build.groupIcons.put(groupTitle, iconResId);
                    }

                    if (inflatedXml > 0) {
                        // HeaderUtils routes raw <header> elements with XML to DashboardFragment.
                        fragment = "header".equals(xml.getName()) ? DashboardFragment.class.getName()
                            : XmlPreference.resolveFragment(fragment);
                    }
                    PageRoute route = resolvePageRoute(fragment, inflatedXml);
                    if (route != null) {
                        scanEntryXml(res, route, groupTitle, groupTitle, build);
                    }
                }
                eventType = xml.next();
            }
        }
    }

    private static PageRoute resolvePageRoute(String fragment, int inflatedXml) {
        if (TextUtils.isEmpty(fragment)) return null;
        int xmlResId = inflatedXml > 0 ? inflatedXml : getXmlResIdFromFragment(fragment);
        return xmlResId > 0 ? new PageRoute(fragment, xmlResId) : null;
    }

    private static void scanEntryXml(Resources res, PageRoute route,
                                     String topLevelGroup, String parentBreadcrumb, IndexBuild build)
        throws IOException, XmlPullParserException {
        // The same XML can be reached through different fragment classes.
        if (!build.visited.add(route)) return;
        int xmlResId = route.xmlResId();

        try (XmlResourceParser xml = res.getXml(xmlResId)) {
            int eventType = xml.getEventType();
            int order = 0;
            String location = null;
            int locationId = 0;
            List<ModEntity> batch = new ArrayList<>();

            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    EntryTag tag = classifyEntryTag(xml.getName());

                    if (tag == EntryTag.SCREEN) {
                        String myLoc = xml.getAttributeValue(APP_NS, "myLocation");
                        if (myLoc != null && location == null) {
                            location = resolveStringRef(res, myLoc);
                            locationId = resolveResId(myLoc);
                        }
                    } else if (tag != EntryTag.SKIP) {
                        String titleAttr = xml.getAttributeValue(ANDROID_NS, "title");
                        String keyAttr = xml.getAttributeValue(ANDROID_NS, "key");
                        String isVisibleAttr = xml.getAttributeValue(APP_NS, "isPreferenceVisible");
                        String childFragment = xml.getAttributeValue(ANDROID_NS, "fragment");
                        int inflatedXml = 0;
                        if (tag == EntryTag.XML_ENTRY) {
                            inflatedXml = xml.getAttributeResourceValue(APP_NS, "inflatedXml", 0);
                            if (inflatedXml > 0) childFragment = XmlPreference.resolveFragment(childFragment);
                        }

                        String modTitle = resolveStringRef(res, titleAttr);
                        boolean isHidden = "false".equals(isVisibleAttr);
                        PageRoute child = resolvePageRoute(childFragment, inflatedXml);
                        if (child != null) {
                            String breadcrumb = buildBreadcrumb(parentBreadcrumb, location);
                            scanEntryXml(res, child, topLevelGroup, breadcrumb, build);
                        }

                        if (!TextUtils.isEmpty(modTitle) && !TextUtils.isEmpty(keyAttr) && !isHidden) {
                            ModEntity mod = new ModEntity();
                            mod.title = modTitle;
                            mod.key = keyAttr;
                            mod.xmlResId = xmlResId;
                            mod.order = order;
                            mod.fragment = route.fragment();
                            mod.breadcrumbs = buildBreadcrumb(parentBreadcrumb, location);
                            mod.catTitleResId = locationId;
                            mod.groupName = topLevelGroup != null ? topLevelGroup : "";
                            batch.add(mod);
                        }
                        order++;
                    }
                }
                eventType = xml.next();
            }

            build.entities.addAll(batch);
        }
    }

    public static SearchResult search(Context context, String keyword) {
        if (TextUtils.isEmpty(keyword)) return SearchResult.EMPTY;
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) return SearchResult.EMPTY;
        synchronized (INDEX_LOCK) {
            PublishedIndex index = published;
            // After a process restart the old rows have no verified matching group metadata.
            if (index == null) return SearchResult.EMPTY;
            ModDao dao = AppDatabase.getInstance(context).modDao();
            // 中文（简体/繁体）按字模糊匹配，其它语言按词汇匹配
            List<ModEntity> rows = containsChinese(trimmed)
                ? dao.searchTitleSubstring(trimmed) : dao.search(trimmed.replace("'", "''") + "*");
            return new SearchResult(rows, index.groups(), "zh".equals(index.key().locale().getLanguage()));
        }
    }

    private static boolean containsChinese(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x4E00 && c <= 0x9FFF  // CJK Unified Ideographs
                || c >= 0x3400 && c <= 0x4DBF  // CJK Extension A
                || c >= 0xF900 && c <= 0xFAFF) { // CJK Compatibility Ideographs
                return true;
            }
        }
        return false;
    }

    private static int getXmlResIdFromFragment(String fragmentName) {
        try {
            Class<?> clazz = Class.forName(fragmentName);
            Object instance = clazz.getDeclaredConstructor().newInstance();
            Method method = findMethod(clazz, "getPreferenceScreenResId");
            if (method != null) {
                method.setAccessible(true);
                Object result = method.invoke(instance);
                if (result instanceof Integer) return (int) result;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private enum EntryTag { SCREEN, SKIP, ENTRY, XML_ENTRY }

    private static EntryTag classifyEntryTag(String tag) {
        if (hasTagName(tag, PreferenceScreen.class)) return EntryTag.SCREEN;
        if (hasTagName(tag, PreferenceCategory.class) || hasTagName(tag, LayoutPreference.class)) {
            return EntryTag.SKIP;
        }
        if (hasTagName(tag, XmlPreference.class) || hasTagName(tag, PreferenceHeader.class)) {
            return EntryTag.XML_ENTRY;
        }
        Class<?> tagClass = loadTagClass(tag);
        if (tagClass == null) return EntryTag.ENTRY;
        if (PreferenceScreen.class.isAssignableFrom(tagClass)) return EntryTag.SCREEN;
        if (PreferenceGroup.class.isAssignableFrom(tagClass) || LayoutPreference.class.isAssignableFrom(tagClass)) {
            return EntryTag.SKIP;
        }
        return XmlPreference.class.isAssignableFrom(tagClass) ? EntryTag.XML_ENTRY : EntryTag.ENTRY;
    }

    private static boolean isPreferenceHeaderTag(String tag) {
        if ("header".equals(tag) || hasTagName(tag, PreferenceHeader.class)) return true;
        Class<?> tagClass = loadTagClass(tag);
        return tagClass != null && PreferenceHeader.class.isAssignableFrom(tagClass);
    }

    private static boolean hasTagName(String tag, Class<?> targetClass) {
        return targetClass.getSimpleName().equals(tag) || targetClass.getName().equals(tag);
    }

    private static Class<?> loadTagClass(String tag) {
        if (TextUtils.isEmpty(tag) || !tag.contains(".")) {
            return null;
        }
        try {
            return Class.forName(tag);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findMethod(Class<?> clazz, String name) {
        while (clazz != null) {
            try { return clazz.getDeclaredMethod(name); }
            catch (NoSuchMethodException e) { clazz = clazz.getSuperclass(); }
        }
        return null;
    }

    private static String buildBreadcrumb(String parent, String location) {
        if (parent == null && location == null) return "";
        if (parent == null) return location;
        if (location == null) return parent;
        if (parent.equals(location)) return parent;
        return parent + "/" + location;
    }

    private static String resolveStringRef(Resources res, String attr) {
        if (attr == null) return null;
        int id = resolveResId(attr);
        return id > 0 ? res.getString(id) : null;
    }

    private static int resolveResId(String attr) {
        if (attr == null || !attr.startsWith("@")) return 0;
        try {
            int id = Integer.parseInt(attr.substring(1));
            return Math.max(id, 0);
        } catch (NumberFormatException e) { return 0; }
    }
}

#!/usr/bin/env python3
"""Compile the production search scanner and XML preference against host stubs."""
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from hyperceiler_test_paths import SOURCE_ROOT, java_tool

APP = SOURCE_ROOT / "app/src/main/java/com/sevtinge/hyperceiler"
CORE = SOURCE_ROOT / "library/core/src/main/java/com/sevtinge/hyperceiler"

STUBS = {
    "org.xmlpull.v1.XmlPullParser": """public interface XmlPullParser {
        int START_DOCUMENT = 0, END_DOCUMENT = 1, START_TAG = 2, END_TAG = 3;
    }""",
    "org.xmlpull.v1.XmlPullParserException": "public class XmlPullParserException extends Exception {}",
    "android.content.res.XmlResourceParser": """public interface XmlResourceParser
            extends org.xmlpull.v1.XmlPullParser, AutoCloseable {
        int getEventType() throws org.xmlpull.v1.XmlPullParserException;
        int next() throws org.xmlpull.v1.XmlPullParserException, java.io.IOException;
        int getDepth(); String getName();
        String getAttributeValue(String ns, String name);
        int getAttributeResourceValue(String ns, String name, int fallback);
        void close();
    }""",
    "android.content.res.Resources": """public abstract class Resources {
        public abstract XmlResourceParser getXml(int id);
        public abstract String getString(int id);
        public Configuration getConfiguration() { return new Configuration(null); }
        public Resources withConfiguration(Configuration config) { return this; }
        public int getIdentifier(String name, String type, String pkg) { throw new AssertionError(); }
    }""",
    "android.content.res.Configuration": """import java.util.Locale;
    public class Configuration {
        public Locale locale;
        public int orientation;
        public Configuration(Configuration other) {
            locale = other == null ? Locale.ROOT : other.locale;
            orientation = other == null ? 0 : other.orientation;
        }
        public void setLocale(Locale locale) { this.locale = locale; }
        @Override public boolean equals(Object other) {
            return other instanceof Configuration c && locale.equals(c.locale) && orientation == c.orientation;
        }
        @Override public int hashCode() { return 31 * locale.hashCode() + orientation; }
    }""",
    "android.content.res.TypedArray": """public class TypedArray {
        private final int id;
        public TypedArray(int id) { this.id = id; }
        public int getResourceId(int index, int fallback) { return id; }
        public void recycle() {}
    }""",
    "android.util.AttributeSet": """public interface AttributeSet {
        int xml(); String fragment();
    }""",
    "android.content.Context": """import android.content.res.*;
    public record Context(Resources resources) {
        public Resources getResources() { return resources; }
        public String getPackageName() { return "fixture"; }
        public Context getApplicationContext() { return this; }
        public Context createConfigurationContext(Configuration cfg) {
            return new Context(resources.withConfiguration(cfg));
        }
        public TypedArray obtainStyledAttributes(android.util.AttributeSet attrs, int[] style, int a, int b) {
            return new TypedArray(attrs == null ? 0 : attrs.xml());
        }
    }""",
    "android.graphics.Color": "public class Color { public static int parseColor(String value) { return 0; } }",
    "android.text.TextUtils": """public class TextUtils {
        public static boolean isEmpty(CharSequence value) { return value == null || value.length() == 0; }
    }""",
    "androidx.preference.PreferenceGroup": "public class PreferenceGroup {}",
    "androidx.preference.PreferenceScreen": "public class PreferenceScreen extends PreferenceGroup {}",
    "androidx.preference.PreferenceCategory": "public class PreferenceCategory extends PreferenceGroup {}",
    "androidx.annotation.NonNull": "public @interface NonNull {}",
    "androidx.annotation.Nullable": "public @interface Nullable {}",
    "androidx.room.ColumnInfo": "public @interface ColumnInfo { String name(); }",
    "androidx.room.Entity": "public @interface Entity { String tableName(); }",
    "androidx.room.PrimaryKey": "public @interface PrimaryKey { boolean autoGenerate(); }",
    "androidx.preference.Preference": """public class Preference {
        private String fragment;
        public String getFragment() { return fragment; }
        public void setFragment(String value) { fragment = value; }
    }""",
    "fan.preference.TextPreference": """public class TextPreference extends androidx.preference.Preference {
        public TextPreference(android.content.Context context, android.util.AttributeSet attrs, int defStyle) {
            setFragment(attrs == null ? null : attrs.fragment());
        }
        public void setLayoutResource(int resource) {}
    }""",
    "com.sevtinge.hyperceiler.core.R": """public class R {
        public static class styleable {
            public static final int[] Preference = {};
            public static final int Preference_inflatedXml = 0;
        }
        public static class layout { public static final int preference_header = 1; }
        public static class xml { public static final int security_center = 2; }
    }""",
    "com.sevtinge.hyperceiler.dashboard.DashboardFragment": """public class DashboardFragment {
        public int getPreferenceScreenResId() { return 0; }
    }""",
    "com.sevtinge.hyperceiler.home.HomePageFragment": """public class HomePageFragment {
        public static int getHomeHeadersResourceId() { return 1; }
    }""",
    "com.sevtinge.hyperceiler.common.log.AndroidLog": """public class AndroidLog {
        public static void d(String tag, String msg) {}
        public static void e(String tag, String msg, Throwable... errors) {}
    }""",
    "com.sevtinge.hyperceiler.libhook.utils.api.ThreadPoolManager": """import java.util.concurrent.Executor;
    public class ThreadPoolManager {
        public static Executor executor = Runnable::run;
        public static ThreadPoolManager getInstance() { return new ThreadPoolManager(); }
        public void submit(Runnable action) { executor.execute(action); }
    }""",
    "com.sevtinge.hyperceiler.prefs.LayoutPreference": "public class LayoutPreference {}",
    "com.sevtinge.hyperceiler.search.data.ModDao": """import java.util.*;
    public class ModDao {
        private final List<ModEntity> rows = new ArrayList<>();
        public static Runnable beforeInsert = () -> {};
        public void deleteAll() { rows.clear(); }
        public void insertAll(List<ModEntity> entries) {
            beforeInsert.run();
            rows.addAll(entries);
        }
        void restore(List<ModEntity> previous) { rows.clear(); rows.addAll(previous); }
        public List<ModEntity> search(String query) {
            if (!query.endsWith("*")) throw new AssertionError("Expected a prefix query");
            return List.copyOf(rows);
        }
        public List<ModEntity> searchTitleSubstring(String query) {
            return rows.stream().filter(row -> row.title.contains(query)).toList();
        }
    }""",
    "com.sevtinge.hyperceiler.search.data.AppDatabase": """public class AppDatabase {
        private static final AppDatabase db = new AppDatabase();
        private final ModDao dao = new ModDao();
        public static Runnable beforeCommit = () -> {};
        public static AppDatabase getInstance(android.content.Context context) { return db; }
        public ModDao modDao() { return dao; }
        public void runInTransaction(Runnable action) {
            var previous = dao.search("*");
            try {
                action.run();
                beforeCommit.run();
            } catch (RuntimeException e) {
                dao.restore(previous);
                throw e;
            }
        }
    }""",
    "com.sevtinge.hyperceiler.utils.LanguageHelper": """import java.util.Locale;
    public class LanguageHelper {
        public static volatile Locale current = Locale.ROOT;
        public static Locale getCurrentLocale(android.content.Context context) {
            return current;
        }
    }""",
}


def tool(name):
    configured = java_tool(name)
    return str(configured if configured.is_file() else shutil.which(name) or name)


with TemporaryDirectory() as tmp:
    out = Path(tmp)
    stubs = []
    for name, text in STUBS.items():
        package, cls = name.rsplit(".", 1)
        path = out / f"{name.replace('.', '/')}.java"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(f"package {package};\n{text}", encoding="utf8")
        stubs.append(path)
    subprocess.run([tool("javac"), "-encoding", "UTF-8", "-d", out, *stubs,
                    APP / "search/SearchHelper.java", APP / "search/data/ModEntity.java",
                    CORE / "prefs/XmlPreference.java", CORE / "prefs/PreferenceHeader.java",
                    CORE / "hooker/SecurityCenterFragment.java",
                    HERE / "SearchRouteTest.java", HERE / "SearchIndexTest.java"], check=True, timeout=40)
    subprocess.run([tool("java"), "-cp", out, "SearchRouteTest", SOURCE_ROOT], check=True, timeout=15)
    subprocess.run([tool("java"), "-cp", out, "SearchIndexTest"], check=True, timeout=15)

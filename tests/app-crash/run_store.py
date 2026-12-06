# SPDX-License-Identifier: AGPL-3.0-or-later
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

PACKAGE = 'com.sevtinge.hyperceiler.home.safemode'
STUBS = {
    'android.content.SharedPreferences': '''import java.util.*;
        public class SharedPreferences {
            public final Map<String, Object> values = new HashMap<>();
            public boolean unreadable, editorUnavailable;
            public Map<String, ?> getAll() {
                if (unreadable) throw new IllegalStateException("store unavailable");
                return new HashMap<>(values);
            }
            public Editor edit() {
                if (editorUnavailable) throw new IllegalStateException("cannot acknowledge");
                return new Editor();
            }
            public class Editor {
                private final Map<String, Object> changes = new HashMap<>();
                private boolean clear;
                public Editor putBoolean(String k, boolean v) { changes.put(k, v); return this; }
                public Editor putString(String k, String v) { changes.put(k, v); return this; }
                public Editor putInt(String k, int v) { changes.put(k, v); return this; }
                public Editor putLong(String k, long v) { changes.put(k, v); return this; }
                public Editor clear() { clear = true; return this; }
                public Editor remove(String k) { changes.put(k, null); return this; }
                public boolean commit() {
                    if (clear) values.clear();
                    changes.forEach((k, v) -> { if (v == null) values.remove(k); else values.put(k, v); });
                    return true;
                }
                public void apply() { commit(); }
            }
        }''',
    'android.content.Context': '''public class Context {
        public static final int MODE_PRIVATE = 0;
        public final SharedPreferences prefs = new SharedPreferences();
        public Context getApplicationContext() { return this; }
        public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
    }''',
    'android.content.Intent': '''public class Intent {
        public static final int FLAG_ACTIVITY_NEW_TASK = 1, FLAG_ACTIVITY_CLEAR_TOP = 2;
        public final java.util.Map<String, Object> extras = new java.util.HashMap<>();
        public Intent(Context context, Class<?> target) {}
        public Intent addFlags(int flags) { return this; }
        public Intent putExtra(String key, Object value) { extras.put(key, value); return this; }
        public String getStringExtra(String key) { return (String) extras.get(key); }
    }''',
    PACKAGE + '.ExceptionCrashActivity': 'public class ExceptionCrashActivity {}',
}

ROOT = HERE.parents[1]
run_fixture([ROOT / ('app/src/main/java/' + PACKAGE.replace('.', '/') + '/AppCrashStore.java'),
             HERE / 'AppCrashStoreTest.java'], STUBS, PACKAGE + '.AppCrashStoreTest')

from xml.etree.ElementTree import parse
android = '{http://schemas.android.com/apk/res/android}'
activities = {node.get(android + 'name'): node for node in parse(ROOT / 'app/src/main/AndroidManifest.xml').iter('activity')}
assert activities['.home.safemode.ExceptionCrashActivity'].get(android + 'exported') == 'false'
assert activities['.home.safemode.CrashActivity'].get(android + 'exported') == 'true'
print('PASS: app recovery reads private records; hook recovery entry is unchanged')

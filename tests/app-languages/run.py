# SPDX-License-Identifier: AGPL-3.0-or-later
"""Check bilingual preferences and migration."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

ROOT = HERE.parents[1]
COMMON = 'com.sevtinge.hyperceiler.common.'
STUBS = {
    'android.os.LocaleList': '''import java.util.Locale; public class LocaleList {
        private final Locale[] values; public LocaleList(Locale... locales){ values=locales; }
        public Locale get(int i){return values[i];} public int size(){return values.length;}
        public boolean isEmpty(){return size()==0;} public static LocaleList getEmptyLocaleList(){return new LocaleList();}
    }''',
    'android.app.LocaleManager': '''import android.os.LocaleList; public class LocaleManager {
        public LocaleList selected=new LocaleList(); public int writes; public boolean reject;
        public LocaleList getApplicationLocales(){return selected;}
        public void setApplicationLocales(LocaleList v){if(reject)throw new IllegalStateException();selected=v;writes++;}
    }''',
    'android.content.Context': '''import android.app.LocaleManager; import android.os.LocaleList; public class Context {
        public final LocaleManager manager=new LocaleManager(); public boolean service=true; public String resource="en";
        public LocaleList system=new LocaleList(); public <T> T getSystemService(Class<T> c){return service?c.cast(manager):null;}
        public String getString(int key){return resource;} public CharSequence getText(int key){return key==1?"English":"简体中文";}
        public Context getResources(){return this;} public Context getConfiguration(){return this;} public LocaleList getLocales(){return system;}
    }''',
    'android.app.Activity': 'public class Activity extends android.content.Context {}',
    COMMON + 'R': 'public class R { public static class string { public static int settings_app_en=1, settings_app_zh_cn=2, app_content_locale=3; } }',
    COMMON + 'log.AndroidLog': 'public class AndroidLog {public static void w(String tag,String msg){} }',
    COMMON + 'utils.AppSettingsStore': '''import android.content.Context; public class AppSettingsStore {
        public static int stored=-1; public static int getAppLanguageIndex(Context c,int d){return stored;}
        public static void clearAppLanguageIndex(Context c){stored=-1;} public static void setAppLanguageIndex(Context c,int value){stored=value;}
    }''',
}

config = ROOT / 'app/src/main/res/xml/locales_config.xml'
assert [n.get('{http://schemas.android.com/apk/res/android}name') for n in ET.parse(config).getroot()] == ['en','zh-CN']
run_fixture([ROOT / 'library/common/src/main/java/com/sevtinge/hyperceiler/common/utils/AppLanguageHelper.java',
             HERE / 'LanguageMigrationTest.java'], STUBS, 'LanguageMigrationTest')

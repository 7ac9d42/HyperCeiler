# SPDX-License-Identifier: AGPL-3.0-or-later
"""Host fixture: exercise real Camera entry, page, lock helper and compatibility rules."""
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

ROOT = HERE.parents[1]
PKG = 'com.sevtinge.hyperceiler.'
CORE = ROOT / 'library/core/src/main/java/com/sevtinge/hyperceiler'
LIB = ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
STUBS = {
    'androidx.annotation.NonNull': 'public @interface NonNull {}',
    'androidx.annotation.Nullable': 'public @interface Nullable {}',
    'android.text.TextUtils': '''public class TextUtils {
        public static boolean isEmpty(String s){ return s==null || s.isEmpty(); }
        public static boolean equals(String a,String b){ return java.util.Objects.equals(a,b); }
    }''',
    'android.content.pm.PackageInfo': '''public class PackageInfo {public static long version;
        public long getLongVersionCode(){return version;}}''',
    'android.content.pm.PackageManager': '''public class PackageManager {
        public static class NameNotFoundException extends Exception {}
        public PackageInfo getPackageInfo(String pkg,int flags) throws NameNotFoundException {
            if (!pkg.equals("com.android.camera") || PackageInfo.version == -1) throw new NameNotFoundException();
            return new PackageInfo();
        }}''',
    'android.content.Context': '''public class Context {public android.content.pm.PackageManager getPackageManager(){
        return new android.content.pm.PackageManager();}}''',
    'androidx.preference.Preference': '''public class Preference {
        public String key; public boolean enabled=true; public int summary;
        public void setEnabled(boolean value){enabled=value;} public void setSummary(int v){summary=v;}
        public void setKey(String k){key=k;} public String getKey(){return key;}
        public void setVisible(boolean v){} public void setTitle(int id){} public void setOrder(int i){} }''',
    'androidx.preference.SwitchPreference': 'public class SwitchPreference extends Preference {}',
    'androidx.preference.PreferenceGroup': '''public class PreferenceGroup extends Preference {
        public java.util.List<Preference> children=new java.util.ArrayList<>();
        public void addPreference(Preference p){children.add(p);} public int getPreferenceCount(){return children.size();}
        public Preference getPreference(int n){return children.get(n);} }''',
    'androidx.preference.PreferenceScreen': 'public class PreferenceScreen extends PreferenceGroup {}',
    'com.hchen.database.HookBase': 'public @interface HookBase {String targetPackage();}',
    PKG+'core.R': '''public class R {public static class string {public static final int unsupported_system_func=1,
        supported_app_version_func=2,unsupported_app_version_func=3,
        app_version_unavailable_read_only=5;} public static class layout {public static final int headtip_warn=1;}
        public static class xml { public static final int camera_new=1, aiasst=2; }}''',
    PKG+'prefs.LayoutPreference': '''public class LayoutPreference extends androidx.preference.Preference {
        public LayoutPreference(android.content.Context ctx,int id){} }''',
    PKG+'common.utils.PrefsBridge': '''public class PrefsBridge {
        public static final java.util.Set<String> saved=new java.util.HashSet<>();
        public static boolean getBoolean(String key){return saved.contains(key.startsWith("prefs_key_")?key:"prefs_key_"+key);} }''',
    PKG+'dashboard.DashboardFragment': '''import androidx.preference.*;
        public class DashboardFragment {
        public static long displayVersion; public PreferenceScreen screen=new PreferenceScreen();
        public int getPreferenceScreenResId(){return 0;} public void initPrefs(){} public PreferenceScreen getPreferenceScreen(){return screen;}
        public android.content.Context requireContext(){return new android.content.Context();}
        @SuppressWarnings("unchecked")
        public <T extends Preference> T findPreference(String k){return (T) screen.children.stream().filter(p->k.equals(p.key)).findFirst().orElse(null);}
        protected long getDisplayVersionOrLockReadOnly(String pkg){if(displayVersion<=0)new DashboardPreferencePageLockHelper(this,"warning").showReadOnlyVersionWarning();return displayVersion;}
    }''',
    PKG+'libhook.utils.api.DeviceHelper': '''public class DeviceHelper {public static class Miui {
        public static boolean pad;public static boolean isPad(){return pad;}}}''',
    PKG+'libhook.utils.api.ContextUtils': '''public class ContextUtils {public static final int FlAG_ONLY_ANDROID=2;
        public static boolean missing; public static android.content.Context getContextNoError(int flag){
        if(flag!=2)throw new AssertionError();return missing?null:new android.content.Context();}}''',
    PKG+'libhook.base.BaseLoad': '''public abstract class BaseLoad {
        public java.util.Set<String> registered=new java.util.HashSet<>();public abstract void onPackageLoaded();
        protected static String getTarget(){return "com.xiaomi.aiasst.vision";}
        protected void initHook(Object rule,boolean allow){if(allow)registered.add(rule.getClass().getSimpleName());}}''',
    PKG+'libhook.utils.hookapi.tool.AppsTool': '''public class AppsTool {
        public static int getPackageVersionCode(String target) {
            if (!"com.xiaomi.aiasst.vision".equals(target)) throw new AssertionError("wrong host");
            return (int) android.content.pm.PackageInfo.version;
        }
    }''',
}
for rule in ('BlackLeica CloudWatermark CustomCameraColor CustomWatermark EnableLabOptions '
             'MaxScreenBrightness Unlock4k60 UnlockLeica UnlockSuperHighQuality UnlockTrackEyes').split():
    STUBS[PKG+'libhook.rules.camera.'+rule] = f'public class {rule} {{public static final {rule} INSTANCE=new {rule}();}}'

for rule in ('NewAiCaptions', 'UnlockSplitTranslation'):
    STUBS[PKG+'libhook.rules.aiasst.'+rule] = f'public class {rule} {{public static final {rule} INSTANCE=new {rule}();}}'

if __name__ == '__main__':
    compat = ROOT/'library/common/src/main/java/com/sevtinge/hyperceiler/common/compat'
    run_fixture([compat/'CameraCapability.java', compat/'AiAsstCapability.java', CORE/'hooker/AiasstFragment.java',
                 CORE/'hooker/CameraNewFragment.java', CORE/'dashboard/DashboardPreferencePageLockHelper.java',
                 LIB/'app/Camera.java', LIB/'app/AiAsst.java', HERE/'CameraCapabilityTest.java'],
                STUBS, PKG+'dashboard.CameraCapabilityTest')

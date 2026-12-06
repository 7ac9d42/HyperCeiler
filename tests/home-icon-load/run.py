"""Current icon cache and generation regressions: real loader/cache, stubbed Android and explicit worker/main queues."""
from pathlib import Path
import subprocess
import tempfile
import textwrap

ROOT = Path(__file__).resolve().parents[2]
HOME = Path('app/src/main/java/com/sevtinge/hyperceiler/home')
CORE = Path('library/core/src/main/java/com/sevtinge/hyperceiler/utils')
STUBS = {
    'android/content/Context': '''
        public class Context {
            public static final int RECEIVER_NOT_EXPORTED = 4;
            public static final android.content.pm.PackageManager PM = new android.content.pm.PackageManager();
            public static BroadcastReceiver receiver;
            public static int registrations;
            public java.util.Locale locale;
            public String pkg;
            public Context(java.util.Locale locale) { this.locale = locale; }
            public Context getApplicationContext() { return this; }
            public android.content.pm.PackageManager getPackageManager() { return PM; }
            public android.content.pm.ApplicationInfo getApplicationInfo() { return new android.content.pm.ApplicationInfo("self", 0); }
            public android.content.res.Resources getResources() { return new android.content.res.Resources(); }
            public Context createPackageContext(String pkg, int flags) { Context ctx = new Context(locale); ctx.pkg = pkg; return ctx; }
            public Context createConfigurationContext(android.content.res.Configuration configuration) {
                Context ctx = new Context(configuration.locale); ctx.pkg = pkg; return ctx;
            }
            public CharSequence getText(int id) { return pkg + ":v" + id + ":" + locale.toLanguageTag(); }
            public Intent registerReceiver(BroadcastReceiver value, IntentFilter filter, int flags) {
                filter.check();
                if (flags != RECEIVER_NOT_EXPORTED) throw new AssertionError("receiver must not be exported");
                registrations++;
                receiver = value;
                return null;
            }
        }
    ''',
    'android/content/Intent': '''
        public class Intent {
            public static final String ACTION_PACKAGE_ADDED = "add", ACTION_PACKAGE_REMOVED = "remove",
                ACTION_PACKAGE_REPLACED = "replace", ACTION_PACKAGE_CHANGED = "change";
            private final String pkg;
            public Intent(String pkg) { this.pkg = pkg; }
            public android.net.Uri getData() { return new android.net.Uri(pkg); }
        }
    ''',
    'android/content/BroadcastReceiver': 'public abstract class BroadcastReceiver { public abstract void onReceive(Context context, Intent intent); }',
    'android/content/IntentFilter': '''
        public class IntentFilter {
            private final java.util.Set<String> actions = new java.util.HashSet<>();
            private String scheme;
            public void addAction(String action) { actions.add(action); }
            public void addDataScheme(String value) { scheme = value; }
            void check() {
                if (!actions.equals(java.util.Set.of("add", "remove", "replace", "change")) || !"package".equals(scheme))
                    throw new AssertionError("wrong package filter");
            }
        }
    ''',
    'android/net/Uri': 'public record Uri(String pkg) { public String getSchemeSpecificPart() { return pkg; } }',
    'android/content/pm/ApplicationInfo': '''
        public class ApplicationInfo {
            public final String packageName;
            public final int labelRes;
            public CharSequence nonLocalizedLabel;
            public ApplicationInfo(String pkg, int version) { this.packageName = pkg; this.labelRes = version; }
            public CharSequence loadLabel(PackageManager pm) { return packageName; }
            public android.graphics.drawable.Drawable loadIcon(PackageManager pm) {
                return new android.graphics.drawable.Drawable(labelRes);
            }
        }
    ''',
    'android/content/pm/PackageManager': '''
        public class PackageManager {
            public final java.util.Map<String, Integer> versions = new java.util.concurrent.ConcurrentHashMap<>();
            public final java.util.concurrent.atomic.AtomicInteger queries = new java.util.concurrent.atomic.AtomicInteger();
            public ApplicationInfo getApplicationInfo(String pkg, int flags) throws NameNotFoundException {
                queries.incrementAndGet();
                Integer version = versions.get(pkg);
                if (version == null) throw new NameNotFoundException();
                return new ApplicationInfo(pkg, version);
            }
            public static class NameNotFoundException extends Exception {}
        }
    ''',
    'android/content/res/Resources': '''
        public class Resources {
            public Configuration getConfiguration() { return new Configuration(null); }
            public Object getDisplayMetrics() { return null; }
            public int getDimensionPixelSize(int id) { return 40; }
        }
    ''',
    'android/content/res/Configuration': '''
        public class Configuration {
            public java.util.Locale locale;
            public Configuration(Configuration source) {}
            public void setLocales(android.os.LocaleList locales) { locale = locales.locale(); }
            public void setLocale(java.util.Locale value) { locale = value; }
        }
    ''',
    'android/os/LocaleList': 'public record LocaleList(java.util.Locale locale) {}',
    'android/text/TextUtils': 'public class TextUtils { public static boolean isEmpty(CharSequence text) { return text == null || text.length() == 0; } }',
    'android/graphics/Bitmap': '''
        public class Bitmap {
            public enum Config { ARGB_8888 }
            public int version;
            public final int width;
            public Bitmap(int width, int version) { this.width = width; this.version = version; }
            public int getWidth() { return width; }
            public int getHeight() { return width; }
            public int getByteCount() { return width * width * 4; }
            public static Bitmap createBitmap(int width, int height, Config config) { return new Bitmap(width, 0); }
        }
    ''',
    'android/graphics/Canvas': '''
        public class Canvas {
            public final Bitmap output;
            public Canvas(Bitmap output) { this.output = output; }
            public void drawBitmap(Bitmap source, float x, float y, Paint paint) { output.version = source.version; }
        }
    ''',
    'android/graphics/Paint': '''
        public class Paint {
            public static final int ANTI_ALIAS_FLAG = 1, FILTER_BITMAP_FLAG = 2, DITHER_FLAG = 4;
            public Paint(int flags) {}
        }
    ''',
    'android/graphics/drawable/Drawable': '''
        public class Drawable {
            public final int version;
            public int right;
            public Drawable(int version) { this.version = version; }
            public Drawable mutate() { return this; }
            public void setBounds(int left, int top, int right, int bottom) { this.right = right; }
            public void draw(android.graphics.Canvas canvas) { canvas.output.version = version; }
        }
    ''',
    'android/graphics/drawable/BitmapDrawable': '''
        public class BitmapDrawable extends Drawable {
            public final android.graphics.Bitmap bitmap;
            public BitmapDrawable(android.content.res.Resources resources, android.graphics.Bitmap bitmap) {
                super(bitmap.version);
                this.bitmap = bitmap;
            }
        }
    ''',
    'android/graphics/drawable/AdaptiveIconDrawable': 'public class AdaptiveIconDrawable extends Drawable { public AdaptiveIconDrawable() { super(0); } }',
    'android/util/TypedValue': '''
        public class TypedValue {
            public static final int COMPLEX_UNIT_DIP = 1;
            public static float applyDimension(int unit, float value, Object metrics) { return value; }
        }
    ''',
    'androidx/annotation/NonNull': 'public @interface NonNull {}',
    'androidx/annotation/Nullable': 'public @interface Nullable {}',
    'androidx/collection/LruCache': '''
        public class LruCache<K, V> {
            private final java.util.Map<K, V> values = new java.util.concurrent.ConcurrentHashMap<>();
            public LruCache(int maxSize) {}
            protected int sizeOf(K key, V value) { return 1; }
            public V get(K key) { return values.get(key); }
            public V put(K key, V value) { return values.put(key, value); }
        }
    ''',
    'me/zhanghai/android/appiconloader/AppIconLoader': '''
        public class AppIconLoader {
            public static final java.util.concurrent.atomic.AtomicInteger decodes = new java.util.concurrent.atomic.AtomicInteger();
            public static volatile java.util.function.Consumer<android.content.pm.ApplicationInfo> duringDecode = unused -> {};
            private final int size;
            public AppIconLoader(int size, boolean shrink, android.content.Context context) { this.size = size; }
            public android.graphics.Bitmap loadIcon(android.content.pm.ApplicationInfo info, boolean badge) {
                decodes.incrementAndGet();
                duringDecode.accept(info);
                return new android.graphics.Bitmap(size, info.labelRes);
            }
        }
    ''',
    'com/sevtinge/hyperceiler/utils/LanguageHelper': '''
        public class LanguageHelper {
            public static java.util.Locale getCurrentLocale(android.content.Context context) { return context.locale; }
        }
    ''',
    'com/sevtinge/hyperceiler/utils/ThreadUtils': '''
        public class ThreadUtils {
            public static final java.util.concurrent.ConcurrentLinkedDeque<Runnable> background = new java.util.concurrent.ConcurrentLinkedDeque<>();
            public static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> main = new java.util.concurrent.ConcurrentLinkedQueue<>();
            public static final java.util.concurrent.atomic.AtomicInteger posts = new java.util.concurrent.atomic.AtomicInteger();
            public static java.util.concurrent.Executor getBackgroundExecutor() { return background::add; }
            public static void postOnMainThread(Runnable callback) { posts.incrementAndGet(); main.add(callback); }
        }
    ''',
}


def verify():
    with tempfile.TemporaryDirectory(prefix='home-icon-load-') as directory:
        tmp = Path(directory)
        files = []
        for qualified, body in STUBS.items():
            path = tmp / (qualified + '.java')
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(f'package {qualified.rsplit("/", 1)[0].replace("/", ".")};\n' + textwrap.dedent(body), encoding='utf-8')
            files.append(path)
        files += [ROOT / HOME / 'IconTitleLoader.java', ROOT / CORE / 'AppIconCache.java',
                  Path(__file__).with_name('HomeIconLoadTest.java')]
        subprocess.run(['javac', '--release', '17', '-d', str(tmp), *map(str, files)], check=True, timeout=30)
        subprocess.run(['java', '-cp', str(tmp), 'HomeIconLoadTest'], check=True, timeout=20)


if __name__ == '__main__':
    verify()

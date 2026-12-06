#!/usr/bin/env python3
"""Compile production log refresh workers and the real clear-method bodies on a JDK.

Views, DAO and importer are controlled host boundaries; this tests UI ordering, not logcat.
"""
import argparse
from pathlib import Path
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
APP = Path('app/src/main/java/com/sevtinge/hyperceiler')
LOG = APP / 'log'
PKG = 'com.sevtinge.hyperceiler.log'

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('--case', default='', help='Run only cases whose label contains this text')
a = p.parse_args()


def read(path):
    return (ROOT / path).read_text(encoding='utf-8')


def method(source, declaration):
    start = source.index('    ' + declaration)
    end = source.index('\n    }', start)
    return source[start:end + len('\n    }')] + '\n'


def replace_once(source, old, new):
    assert source.count(old) == 1, old
    return source.replace(old, new)


stubs = {
    'android.R': 'public final class R { public static final class string { public static final int ok = 1, cancel = 2; } }',
    'android.content.Context': '''public class Context {
        public Context getApplicationContext() { return this; }
        public String getString(int res) { return Integer.toString(res); }
    }''',
    'android.os.Bundle': '''public class Bundle {
        private int module;
        public void putInt(String k,int n) { module=n; }
        public int getInt(String k,int n) { return module; }
    }''',
    'android.os.Looper': 'public final class Looper { public static Looper getMainLooper() { return new Looper(); } }',
    'android.os.Handler': '''public final class Handler {
        public Handler(Looper looper) {}
        public void post(Runnable task) { Host.UI.add(task); }
    }''',
    'android.util.Log': '''public final class Log {
        public static int e(String a,String b,Throwable c) { Host.errors.add(c); return 0; }
    }''',
    'android.view.View': '''public class View {
        public static final int VISIBLE=0, GONE=8;
        public void setVisibility(int v) {}
        private final java.util.Map<Integer,View> children=new java.util.HashMap<>();
        @SuppressWarnings("unchecked")
        public <T extends View> T findViewById(int id) {
            return (T)children.computeIfAbsent(id, key -> switch (key) {
                case R.id.spring_back -> new fan.springback.view.SpringBackLayout();
                case R.id.recyclerView -> new androidx.recyclerview.widget.RecyclerView();
                case R.id.empty_text -> new android.widget.TextView();
                case R.id.empty_icon -> new android.widget.ImageView();
                default -> new View();
            });
        }
    }''',
    'android.view.ViewGroup': 'public class ViewGroup extends View {}',
    'android.view.LayoutInflater': '''public final class LayoutInflater {
        public View inflate(int id, ViewGroup parent, boolean attach) { return new View(); }
    }''',
    'android.widget.ImageView': 'public class ImageView extends android.view.View { public void setImageResource(int res) {} }',
    'android.widget.TextView': '''public class TextView extends android.view.View {
        public int text;
        public void setText(int res) { text=res; }
    }''',
    'androidx.lifecycle.ViewModel': 'public class ViewModel {}',
    'androidx.lifecycle.MutableLiveData': '''public class MutableLiveData<T> {
        private final java.util.Map<LogViewerActivity, java.util.function.Consumer<T>> observers = new java.util.LinkedHashMap<>();
        private T value;
        public T getValue() { return value; }
        public void observe(LogViewerActivity owner, java.util.function.Consumer<T> observer) {
            observers.put(owner, observer);
            owner.onStartStop(() -> {
                if (owner.started && value != null) observer.accept(value);
                if (owner.destroyed) observers.remove(owner);
            });
            if (owner.started && value != null) observer.accept(value);
        }
        public void setValue(T next) {
            value = next;
            for (var e : observers.entrySet()) if (e.getKey().started) e.getValue().accept(next);
        }
    }''',
    'androidx.fragment.app.Fragment': '''public class Fragment {
        private android.view.View view;
        private LogViewerActivity activity;
        private android.os.Bundle args;
        private boolean added, visible;
        public void setArguments(android.os.Bundle args) { this.args=args; }
        public android.os.Bundle getArguments() { return args; }
        public android.view.View getView() { return view; }
        public void setUserVisibleHint(boolean value) { visible=value; }
        public boolean getUserVisibleHint() { return visible; }
        public boolean isAdded() { return added; }
        public boolean isDetached() { return !added; }
        public Object getActivity() { return added ? activity : null; }
        public void setHostActivity(LogViewerActivity owner) { activity = owner; }
        public android.content.Context requireActivity() { return requireContext(); }
        public android.content.Context requireContext() {
            if (!added) throw new IllegalStateException("Fragment is detached");
            return Host.CONTEXT;
        }
        public android.view.View onCreateView(android.view.LayoutInflater i, android.view.ViewGroup p, android.os.Bundle b) { return null; }
        public void onViewCreated(android.view.View v, android.os.Bundle b) {}
        public void onDestroyView() {}
        public void mount() {
            added=true;
            view=onCreateView(new android.view.LayoutInflater(),null,null);
            onViewCreated(view,null);
        }
        public void unmount() { onDestroyView(); view=null; added=false; }
    }''',
    'androidx.fragment.app.FragmentManager': '''public final class FragmentManager {
        private final Fragment[] pages;
        public FragmentManager(Fragment[] pages) { this.pages = pages; }
        public Fragment findFragmentByTag(String tag) { return pages[Integer.parseInt(tag.substring(1))]; }
    }''',
    'androidx.recyclerview.widget.LinearLayoutManager': 'public class LinearLayoutManager { public LinearLayoutManager(android.content.Context c) {} }',
    'androidx.recyclerview.widget.RecyclerView': '''public class RecyclerView extends android.view.View {
        public void setLayoutManager(Object o) {}
        public void addItemDecoration(Object o) {}
        public void setAdapter(Object o) {}
    }''',
    'fan.recyclerview.card.CardItemDecoration': 'public class CardItemDecoration { public CardItemDecoration(android.content.Context c) {} }',
    'fan.springback.view.SpringBackLayout': 'public class SpringBackLayout extends android.view.View {}',
    'fan.appcompat.app.AlertDialog': '''public final class AlertDialog {
        public static final class Builder {
            private Runnable yes;
            public Builder(Object c) {}
            public Builder setTitle(int n) { return this; }
            public Builder setMessage(int n) { return this; }
            public Builder setPositiveButton(int n, java.util.function.BiConsumer<Object,Integer> cb) { yes=() -> cb.accept(null,n); return this; }
            public Builder setNegativeButton(int n, java.util.function.BiConsumer<Object,Integer> cb) { return this; }
            public void show() { yes.run(); }
        }
    }''',
    f'{PKG}.LogSyncDiagnostics': '''class LogSyncDiagnostics {
        static boolean checkRoot(Object dao) { return Host.probe(); }
        static void context(Object c,Object dao) {}
        static void record(Object dao,String tag,String level,String msg) {}
    }''',
    f'{PKG}.LogcatLogLoader': 'class LogcatLogLoader { static void sync(Object c,Object dao) { Host.collect(); } }',
    f'{PKG}.XposedLogLoader': '''import android.content.Context;
        import com.sevtinge.hyperceiler.log.db.*;
        class XposedLogLoader {
        static final String TAG = "fixture";
        static boolean sSyncDeferredUntilNextLaunch;
        static class AndroidLog { static void i(String tag,String msg) {} }
        static XposedLogLoader getInstance(Context c) { return new XposedLogLoader(); }
        void importLspdLogs() {}
        static synchronized void clearAllSync(Context c) { sSyncDeferredUntilNextLaunch = true; }
    ''' + method(read(LOG / 'XposedLogLoader.java'), 'public static synchronized boolean syncLogsToDatabaseSync(') + '}',
    'com.sevtinge.hyperceiler.widget.PullViewHelper': '''public class PullViewHelper {
        public PullToRefreshListener listener;
        public int completions;
        public PullViewHelper(android.content.Context c, PullToRefreshListener l) { listener=l; }
        public void attachSpringBackLayout(Object o) {}
        public void setEnablePullRefresh(boolean on) {}
        public void setPullListener(PullToRefreshListener l) { listener=l; }
        public void onPullRefreshComplete() { completions++; }
    }''',
    f'{PKG}.LogPagerAdapter': '''public class LogPagerAdapter {
        public int getItemCount() { return Host.pages.length; }
        public String getFragmentTag(int i) { return "f" + i; }
    }''',
    f'{PKG}.LogDetailBottomSheet': '''public final class LogDetailBottomSheet {
        public LogDetailBottomSheet(android.content.Context c) {}
        public void showRecord(com.sevtinge.hyperceiler.log.db.LogEntry row) {}
    }''',
    f'{PKG}.LogAdapter': '''public final class LogAdapter {
        public java.util.List<LogEntry> rows=java.util.List.of();
        public int updates;
        public LogAdapter(android.content.Context c,java.util.function.Consumer<LogEntry> cb) {}
        public void updateData(java.util.List<LogEntry> r,String key) { rows=r; updates++; }
        public int getItemCount() { return rows.size(); }
    }''',
    f'{PKG}.db.LogRepository': f'''public final class LogRepository {{
        public static LogRepository getInstance() {{ return new LogRepository(); }}
        public LogDao getDao() {{ return Host.DAO; }}
        public java.util.concurrent.ExecutorService getIoExecutor() {{ return Host.IO; }}
        public android.content.Context getContext() {{ return Host.CONTEXT; }}
    }}''',
}
for name in ('NonNull', 'Nullable', 'StringRes', 'ColorRes'):
    stubs['androidx.annotation.' + name] = 'public @interface ' + name + ' {}'
for name, body in {
    'ColumnInfo': 'String name() default ""; String defaultValue() default "";',
    'Entity': 'String tableName(); Index[] indices() default {};',
    'Ignore': '', 'Index': 'String[] value();', 'PrimaryKey': 'boolean autoGenerate() default false;',
    'Dao': '', 'Insert': 'int onConflict() default 0;', 'Query': 'String value();',
}.items():
    stubs['androidx.room.' + name] = f'public @interface {name} {{ {body} }}'
stubs['androidx.room.OnConflictStrategy'] = 'public final class OnConflictStrategy { public static final int IGNORE=1, REPLACE=2; }'

with tempfile.TemporaryDirectory(prefix='hc-log-clear-') as tmp:
    work = Path(tmp)
    sources = []

    def add(name, text):
        path = work / (name.replace('.', '/') + '.java')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding='utf-8')
        sources.append(str(path))

    for name, body in stubs.items():
        package = name.rsplit('.', 1)[0]
        imports = (f'import {PKG}.Host; import {PKG}.LogViewerActivity; import {PKG}.db.LogEntry; import com.sevtinge.hyperceiler.R;'
                   if name not in ('android.R',) else '')
        add(name, f'package {package}; {imports}\n{body}\n')

    activity = read(LOG / 'LogViewerActivity.java')
    state_fields = '\n'.join(line for line in activity.splitlines() if re.match(
        r'    private (?:static final (?:MutableLiveData<|Handler MAIN_HANDLER)|(?:final )?LogListFragment.ClearRefresh m\w+|int mUiGeneration)', line))
    methods = ('private void clearCurrentLogs(', 'private void onTabChanged(', 'public void onDestroy(',
               'public void onStop(', 'private void observeClear(', 'private void onClearChanged(',
               'private static LogListFragment.ClearRefresh settledClearAtCreation(',
               'boolean refreshInitialPageAfterClear(', 'private static void performClear(',
               'public static final class ViewerState', 'private void initClearState(',
               'private LogListFragment clearPageAt(', 'private boolean hasClearPage(', 'private void refreshAllFragments(')
    activity_methods = ''.join(method(activity, declaration) for declaration in methods)
    tags = method(activity, 'private void updateTagsForModule(')
    tags = replace_once(tags, 'new Thread(() -> {', 'Host.startTagWorker(() -> {')
    tags = replace_once(tags, '}).start();', '});')
    tags = replace_once(tags, 'dispatchFilter();', 'Host.tagUpdates.add(List.copyOf(mCurrentAvailableTags)); dispatchFilter();')
    add(PKG + '.LogViewerActivity', f'''package {PKG};
import com.sevtinge.hyperceiler.R;
import {PKG}.db.LogRepository;
import android.os.Handler;
import android.os.Looper;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
class HostActivity extends android.content.Context {{
    public void onStop() {{}}
    public void onDestroy() {{}}
}}
public class LogViewerActivity extends HostActivity {{
{state_fields}
    private static final String ALL_TAG_VALUE = "";
    private List<String> mCurrentAvailableTags = List.of(ALL_TAG_VALUE);
    private int mSelectedTagPos;
    private final LogPagerAdapter mPagerAdapter = new LogPagerAdapter();
    private final java.util.Map<Integer, Boolean[]> mPopupCheckedState = new java.util.HashMap<>();
    private final HostTab mLogType = new HostTab();
    private static class HostTab {{ void setFilteredTab(int type) {{}} }}
    private int mCurrentType;
    private Runnable lifecycle = () -> {{}};
    public boolean started = true, destroyed, finishing;
    public final ViewerState viewerState;
    public LogViewerActivity() {{ this(new ViewerState()); }}
    private final FragmentManager fragments;
    public LogViewerActivity(ViewerState state) {{ this(state, Host.pages.clone()); }}
    public LogViewerActivity(ViewerState state, LogListFragment[] pages) {{
        viewerState = state;
        fragments = new FragmentManager(pages);
        for (var page : pages) if (page != null) page.setHostActivity(this);
        initClearState(state);
        Host.activities.add(this);
        observeClear();
    }}
    public void onStartStop(Runnable observer) {{ lifecycle = observer; }}
    public void clickClear() {{ clearCurrentLogs(); }}
    public void destroyActivity() {{ started = false; destroyed = true; onDestroy(); lifecycle.run(); }}
    public void selectTab(int type) {{ onTabChanged(type); }}
    public void requestTags() {{ updateTagsForModule(mCurrentType == 0 ? "App" : "Xposed"); }}
    public void runOnUiThread(Runnable task) {{ Host.UI.add(task); }}
    private void resetFilters() {{ Host.resets++; }}
    private void dispatchFilter() {{}}
    private void showToast(String text) {{ Host.toasts.add(text); }}
    public android.content.Context getApplicationContext() {{ return Host.CONTEXT; }}
    public boolean isDestroyed() {{ return destroyed; }}
    public boolean isFinishing() {{ return finishing; }}
    public FragmentManager getSupportFragmentManager() {{ return fragments; }}
    public List<String> menuTags() {{ return List.copyOf(mCurrentAvailableTags); }}
{activity_methods}
{tags}
}}''')
    manager = method(read(LOG / 'LogManager.java'), 'public void clearAllLogs(')
    manager = replace_once(manager, 'public void clearAllLogs() {', 'public void clearAllLogs() {\n        Host.clearEntered();')
    add(PKG + '.LogManager', f'''package {PKG};
import android.content.Context;
import {PKG}.db.LogRepository;
class LogManager {{
    private final Context mAppContext = Host.CONTEXT;
    static LogManager getInstance() {{ return new LogManager(); }}
    static void startHealthCheck(Context context,Runnable syncer) {{}}
    static class CrashRecordStore {{ static void clearAll(Context c) {{}} }}
    static class AppCrashStore {{ static void clear(Context c) {{}} }}
{manager}
}}''')

    all_source = activity + manager
    for name in ('LogListFragment', 'LogLevelFilter', 'HomeLayoutEngineLogNames', 'db.LogEntry', 'db.LogDao'):
        source = read(LOG / (name.replace('.', '/') + '.java'))
        all_source += source
        add(PKG + '.' + name, source)
    add(PKG + '.Host', Path(__file__).with_name('Host.java').read_text(encoding='utf-8'))
    add('com.sevtinge.hyperceiler.widget.PullToRefreshListener', read(APP / 'widget/PullToRefreshListener.java'))
    ids = {}
    for owner, key in re.findall(r'(?<!android\.)\bR\.(\w+)\.(\w+)', all_source):
        ids.setdefault(owner, set()).add(key)
    r = ['package com.sevtinge.hyperceiler; public final class R {']
    for owner, keys in sorted(ids.items()):
        r.append('public static class ' + owner + ' {')
        for i, key in enumerate(sorted(keys), 100):
            r.append(f'public static final int {key}={i};')
        r.append('}')
    add('com.sevtinge.hyperceiler.R', '\n'.join(r + ['}']))
    classes = work / 'classes'
    subprocess.run(['javac', '--release', '21', '-encoding', 'UTF-8', '-d', str(classes), *sources], check=True, timeout=60)
    subprocess.run(['java', '-ea', '-cp', str(classes), PKG + '.Host', a.case], check=True, timeout=50)

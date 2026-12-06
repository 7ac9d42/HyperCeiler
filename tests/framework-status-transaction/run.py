#!/usr/bin/env python3
"""Compile complete production framework-status writer and bridge; Android/service fixtures."""
from pathlib import Path
import subprocess, tempfile, re

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

b=Path(__file__).resolve().parent;r=b.parents[1]
def java_tool(name):
 tool=test_paths.java_tool(name)
 return str(tool) if tool.is_file() else name
application=r/'app/src/main/java/com/sevtinge/hyperceiler/Application.java'
source=application.read_text(encoding='utf-8')
fields=source[source.index('    private static final String TAG'):source.index('    @Override')]
callbacks=source[source.index('    @Override\n    public void onServiceBind'):source.index('    private void syncHookAvailabilityIfUnlocked')]
fixture=(b/'ApplicationCallbacks.java.in').read_text(encoding='utf-8').replace('/* APPLICATION_FIELDS */',fields).replace('/* SERVICE_CALLBACKS */',callbacks)
manager=r/'app/src/main/java/com/sevtinge/hyperceiler/utils/FrameworkStatusManager.java'
prod=[manager,r/'library/common/src/main/java/com/sevtinge/hyperceiler/common/utils/PrefsBridge.java',r/'library/common/src/main/java/com/sevtinge/hyperceiler/common/utils/prefs/PrefType.java',r/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/base/FrameworkHookGate.java']
stubs=[x for x in (r/'tests/dock-style-refresh/stubs').rglob('*.java') if x.name not in ('Context.java','ContentResolver.java','AndroidLog.java')]
gen={
'ApplicationCallbacks.java':fixture,
'android/annotation/SuppressLint.java':'package android.annotation; public @interface SuppressLint { String[] value(); }',
'android/content/Context.java':'''package android.content; public class Context { public static final int MODE_PRIVATE=0; public final SharedPreferences prefs; public final ContentResolver resolver=new ContentResolver(); public Context(SharedPreferences p){prefs=p;} public Context createDeviceProtectedStorageContext(){return this;} public SharedPreferences getSharedPreferences(String n,int m){return prefs;} public ContentResolver getContentResolver(){return resolver;} public String getString(int id,Object...v){return "resource";} }''',
'android/content/ContentResolver.java':'''package android.content; import android.net.Uri; import java.util.*; public class ContentResolver { public final List<String> events=Collections.synchronizedList(new ArrayList<>()); public volatile Runnable observer=()->{}; public void notifyChange(Uri u,Object o){events.add(u.toString());observer.run();} }''',
'com/sevtinge/hyperceiler/common/log/AndroidLog.java':'package com.sevtinge.hyperceiler.common.log; public class AndroidLog { public static void d(Object...v){} public static void w(Object...v){} public static void e(Object...v){} }',
'io/github/libxposed/service/XposedService.java':'''package io.github.libxposed.service; public interface XposedService { android.content.SharedPreferences getRemotePreferences(String group); String getFrameworkName(); String getFrameworkVersion(); long getFrameworkVersionCode(); int getApiVersion(); }''',
'com/sevtinge/hyperceiler/R.java':'package com.sevtinge.hyperceiler; public final class R { public static final class string {'+''.join('public static final int '+v+'='+str(i)+';' for i,v in enumerate(sorted(set(re.findall(r'R.string.(\w+)',manager.read_text())))))+'} }'}
with tempfile.TemporaryDirectory(prefix='hc-framework-status-') as t:
 t=Path(t)
 for f,s in gen.items():
  x=t/f;x.parent.mkdir(parents=True,exist_ok=True);x.write_text(s);stubs.append(x)
 subprocess.run([java_tool('javac'),'--release','21','-encoding','UTF-8','-d',str(t),
                 *map(str,stubs+prod+[b/'FrameworkStatusTransactionTest.java'])],check=True,timeout=60)
 subprocess.run([java_tool('java'),'-ea','-cp',str(t),'FrameworkStatusTransactionTest'],check=True,timeout=60)

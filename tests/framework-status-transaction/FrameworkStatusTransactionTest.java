import android.content.*;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.utils.FrameworkStatusManager;
import com.sevtinge.hyperceiler.libhook.base.FrameworkHookGate;
import io.github.libxposed.service.XposedService;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class FrameworkStatusTransactionTest {
 static String key(String k){return "prefs_key_framework_"+k;}
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static class Prefs implements SharedPreferences {
  final Map<String,Object> values=new HashMap<>(); final List<Set<String>> committedKeys=new ArrayList<>(); int commits; boolean fail,throwCommit,readOnly,publishBeforeFailure,throwRead; Runnable after=()->{},before=()->{};
  public synchronized Map<String,?> getAll(){if(throwRead)throw new IllegalStateException("read failure");return new HashMap<>(values);}
  Object v(String k,Object d){return getAll().getOrDefault(k,null)==null?d:getAll().get(k);}
  public String getString(String k,String d){return (String)v(k,d);} public Set<String> getStringSet(String k,Set<String>d){return (Set<String>)v(k,d);}
  public int getInt(String k,int d){return (Integer)v(k,d);}public long getLong(String k,long d){return (Long)v(k,d);}public float getFloat(String k,float d){return (Float)v(k,d);}public boolean getBoolean(String k,boolean d){return (Boolean)v(k,d);}public boolean contains(String k){return getAll().containsKey(k);}
  public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
  public Editor edit(){if(readOnly)throw new UnsupportedOperationException();return new E();}
  class E implements Editor {
   final Map<String,Object> pending=new HashMap<>();boolean clear;
   Editor put(String k,Object v){pending.put(k,v);return this;}
   public Editor putString(String k,String v){return put(k,v);}public Editor putStringSet(String k,Set<String>v){return put(k,v);}public Editor putInt(String k,int v){return put(k,v);}public Editor putLong(String k,long v){return put(k,v);}public Editor putFloat(String k,float v){return put(k,v);}public Editor putBoolean(String k,boolean v){return put(k,v);}public Editor remove(String k){return put(k,null);}public Editor clear(){clear=true;return this;}public void apply(){commit();}
   void applyTo(Map<String,Object> target) {
    if (clear) target.clear();
    pending.forEach((k,v) -> { if (v == null) target.remove(k); else target.put(k,v); });
   }
   public boolean commit(){before.run();synchronized(Prefs.this){commits++;committedKeys.add(Set.copyOf(pending.keySet()));if(throwCommit)throw new IllegalStateException("commit failure");if(!fail||publishBeforeFailure)applyTo(values);}after.run();return !fail;}
  }
 }

 // The App handle updates its cache before sending only the Editor delta.
 static final class Mirror extends Prefs {
  final Map<String,Object> backend = new HashMap<>();
  boolean throwAfterCache;

  Mirror() { publishBeforeFailure = true; }

  @Override public Editor edit() {
   if (readOnly) throw new UnsupportedOperationException();
   return new E() {
    @Override public boolean commit() {
     boolean success = super.commit();
     if (throwAfterCache) throw new IllegalStateException("transport failed after cache publication");
     if (success) applyTo(backend);
     return success;
    }
   };
  }
 }

 record Service(String name,String version,long code,int api,boolean error,Prefs mirror) implements XposedService {
  Service(String name,String version,long code,int api,boolean error){this(name,version,code,api,error,new Prefs());}
  public SharedPreferences getRemotePreferences(String group){check(PrefsBridge.REMOTE_PREFS_GROUP.equals(group),"wrong group");return mirror;}
  public String getFrameworkName(){return name;}public String getFrameworkVersion(){return version;}public long getFrameworkVersionCode(){return code;}public int getApiVersion(){if(error)throw new IllegalStateException("offline");return api;}
 }
 static final Service OLD=new Service("Old", "v1", 1,100,false), NEW=new Service("New","v2",4294967300L,100,false), OK=new Service("New","v2",4294967300L,102,false);
 static Prefs local,remote;static Context context;
 static void setup(boolean bind) {
  PrefsBridge.setRemotePrefs(null);
  local=new Prefs();remote=new Prefs();context=new Context(local);PrefsBridge.initForApp(context);
  if(bind) PrefsBridge.setRemotePrefs(remote);
  remote.commits=0;remote.committedKeys.clear();context.resolver.events.clear();
 }
 static void seed(Service s){FrameworkStatusManager.onServiceBound(s);local.commits=remote.commits=0;local.committedKeys.clear();remote.committedKeys.clear();context.resolver.events.clear();}
 static void status(Map<String,?> m,Service s){check(Objects.equals(m.get(key("api_allow_hook")),s.api>=101&&!s.error),"allow mismatch "+m);check(Objects.equals(m.get(key("check_reason")),s.error?"SERVICE_ERROR":s.api>=101?"COMPATIBLE":"API_TOO_LOW"),"reason mismatch "+m);check(Objects.equals(m.get(key("check_name")),s.name==null?null:s.name.trim()),"name mismatch "+m);check(Objects.equals(m.get(key("check_version")),s.version==null?null:s.version.trim()),"version mismatch "+m);check(Objects.equals(m.get(key("check_version_code")),s.code),"code mismatch "+m);check(Objects.equals(m.get(key("check_api_version")),s.error?-1:s.api),"api mismatch "+m);}
 static boolean gate(Map<String,?> m,Service s){return FrameworkHookGate.isAllowed((Boolean)m.getOrDefault(key("api_allow_hook"),null),(String)m.get(key("check_reason")),()->new FrameworkHookGate.Fingerprint(s.name,s.version,s.code),()->new FrameworkHookGate.Fingerprint((String)m.get(key("check_name")),(String)m.get(key("check_version")),(Long)m.get(key("check_version_code"))));}
 static void await(CountDownLatch l){try{check(l.await(5,TimeUnit.SECONDS),"latch timeout");}catch(InterruptedException e){throw new AssertionError(e);}}
 interface Task {void run()throws Exception;}static int passed,failed;
 static void test(String n,Task t){try{setup(true);t.run();System.out.println("PASS "+n);passed++;}catch(Throwable t1){System.out.println("FAIL "+n+": "+t1);failed++;}}
 static final String ORDINARY = "prefs_key_ordinary";
 static final String ALLOW = key("api_allow_hook");

 static Mirror seedMirror(Service initial) {
  Mirror mirror = new Mirror();
  remote = mirror;
  PrefsBridge.setRemotePrefs(mirror);
  seed(initial);
  status(local.getAll(), initial);
  status(mirror.getAll(), initial);
  status(mirror.backend, initial);
  return mirror;
 }

 static String mirrorState(Mirror mirror) {
  return "physical=" + local.getAll() + ", handle=" + mirror.getAll() + ", backend=" + mirror.backend;
 }

 static void recoverStatus(Service from, Service to, boolean throwAfterCache) {
  Mirror mirror = seedMirror(from);
  mirror.fail = !throwAfterCache;
  mirror.throwAfterCache = throwAfterCache;
  FrameworkStatusManager.onServiceBound(to);
  status(local.getAll(), to);
  status(mirror.getAll(), to);
  status(mirror.backend, from);
  check(gate(mirror.backend, to) != gate(local.getAll(), to), "fixture did not diverge: " + mirrorState(mirror));
  check(context.resolver.events.size() == 26, "failed mirror hid changed local status");

  mirror.fail = mirror.throwAfterCache = false;
  context.resolver.events.clear();
  FrameworkStatusManager.onServiceBound(to);
  check(gate(mirror.backend, to) == gate(local.getAll(), to), "retry left gate diverged: " + mirrorState(mirror));
  status(mirror.backend, to);
  check(mirror.commits == 2 && mirror.committedKeys.getLast().contains(ALLOW), "retry omitted allow from its only editor");
  check(context.resolver.events.size() == 24, "remote repair caused changed-allow Provider notifications");

  FrameworkStatusManager.onServiceBound(to);
  check(mirror.commits == 3 && !mirror.committedKeys.getLast().contains(ALLOW), "healthy repeat rewrote allow");
 }

 static void failMirrorUpdate(Mirror mirror) {
  mirror.fail = true;
  FrameworkStatusManager.onServiceBound(OK);
  mirror.fail = false;
  check(Boolean.TRUE.equals(mirror.values.get(ALLOW)) && Boolean.FALSE.equals(mirror.backend.get(ALLOW)),
   "fixture did not lose allow write: " + mirrorState(mirror));
 }

 static void assertAllowRepaired(Mirror mirror) {
  check(Objects.equals(local.getAll().get(ALLOW), mirror.backend.get(ALLOW)), "allow not repaired: " + mirrorState(mirror));
 }

 static final class Worker extends Thread {
  final Runnable operation;
  Throwable failure;

  Worker(Runnable operation) {
   this.operation = operation;
   setDaemon(true);
   start();
  }

  @Override public void run() {
   try { operation.run(); } catch (Throwable t) { failure = t; }
  }

  // Let an unordered contender finish, or a serialized contender reach the monitor,
  // before unpausing the first operation. No fixed sleep to guess at the interleaving.
  boolean finishedOrBlocked() throws InterruptedException {
   long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
   while (isAlive() && getState() != State.BLOCKED) {
    check(System.nanoTime() < deadline, "worker neither finished nor blocked");
    Thread.sleep(1);
   }
   return !isAlive();
  }

  void finish() throws InterruptedException {
   join(5_000);
   check(!isAlive(), "worker did not finish");
   if (failure != null) throw new AssertionError(failure);
  }
 }

 static final class PauseOnce implements Runnable {
  final AtomicBoolean first = new AtomicBoolean(true);
  final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
  @Override public void run() {
   if (first.getAndSet(false)) {
    entered.countDown();
    await(release);
   }
  }
 }

 static void interleave(PauseOnce pause, Runnable first, Runnable second) throws Exception {
  Worker earlier = new Worker(first);
  Worker later;
  try {
   await(pause.entered);
   later = new Worker(second);
   later.finishedOrBlocked();
  } finally {
   pause.release.countDown();
  }
  earlier.finish();
  later.finish();
 }

 static void assertMirrored(Prefs mirror, String expected) {
  String physical = local.getString(ORDINARY, null), mirrored = mirror.getString(ORDINARY, null);
  check(Objects.equals(expected, physical) && Objects.equals(physical, mirrored),
   "expected=" + expected + ", physical=" + physical + ", mirror=" + mirrored);
 }

 static void bindSnapshotRace(Runnable mutation, String expected) throws Exception {
  PrefsBridge.putString(ORDINARY, "old");
  PauseOnce pause = new PauseOnce();
  Prefs fresh = new Prefs() {
   @Override public Map<String, ?> getAll() {
    Map<String, ?> snapshot = super.getAll();
    pause.run(); // Binding already captured its physical snapshot.
    return snapshot;
   }
  };
  interleave(pause, () -> PrefsBridge.setRemotePrefs(fresh), mutation);
  assertMirrored(fresh, expected);
 }

 static void remoteCommitRace(Runnable mutation, String expected) throws Exception {
  PrefsBridge.putString(ORDINARY, "old");
  PauseOnce pause = new PauseOnce();
  remote.before = pause;
  interleave(pause, () -> PrefsBridge.putString(ORDINARY, "first"), mutation);
  assertMirrored(remote, expected);
 }

 static void rebindAfterPhysicalCommit(boolean sameHandle) throws Exception {
  PrefsBridge.putString(ORDINARY, "old");
  PauseOnce pause = new PauseOnce();
  local.after = pause; // The old physical commit is visible but has not returned.
  Prefs fresh = sameHandle ? remote : new Prefs();
  interleave(pause, () -> PrefsBridge.putString(ORDINARY, "first"), () -> {
   PrefsBridge.setRemotePrefs(null);
   PrefsBridge.putString("while_detached", "kept");
   PrefsBridge.setRemotePrefs(fresh);
   PrefsBridge.putString(ORDINARY, "newest");
  });
  assertMirrored(fresh, "newest");
  check("kept".equals(fresh.getString("prefs_key_while_detached", null)), "rebind missed local-only write");
  if (!sameHandle) check("first".equals(remote.getString(ORDINARY, null)), "old write targeted new binding");
 }

 static void observerOutsideMirrorLock(Runnable operation) throws Exception {
  AtomicReference<Worker> detach = new AtomicReference<>();
  AtomicBoolean detachedInObserver = new AtomicBoolean();
  context.resolver.observer = () -> {
   if (detach.get() != null) return;
   Worker worker = new Worker(() -> PrefsBridge.setRemotePrefs(null));
   detach.set(worker);
   try { detachedInObserver.set(worker.finishedOrBlocked()); }
   catch (InterruptedException e) { throw new AssertionError(e); }
  };
  operation.run();
  check(detach.get() != null, "observer never notified");
  detach.get().finish();
  check(detachedInObserver.get(), "provider observer ran under the mirror monitor");
 }

 static void assertDeathIgnored(ApplicationCallbacks app, Service service) {
  int refreshes = ApplicationCallbacks.HomePageBannerManager.refreshes;
  var status = FrameworkStatusManager.getCurrentStatus();
  app.onServiceDied(service);
  check(refreshes == ApplicationCallbacks.HomePageBannerManager.refreshes, "ignored death refreshed banner");
  check(status == FrameworkStatusManager.getCurrentStatus(), "ignored death restored framework status");
 }

 static void assertCurrentDeath(ApplicationCallbacks app, Service service, String mirrored) {
  int refreshes = ApplicationCallbacks.HomePageBannerManager.refreshes;
  var boundStatus = FrameworkStatusManager.getCurrentStatus();
  app.onServiceDied(service);
  check(!ApplicationCallbacks.isModuleActivated && !ApplicationCallbacks.PermissionSettingsFragment.isModuleActive,
   "current death left module active");
  check(ApplicationCallbacks.ScopeManager.bound == null, "current death retained scope");
  check(ApplicationCallbacks.HomePageBannerManager.refreshes == refreshes + 1, "current death did not refresh once");
  check(FrameworkStatusManager.getCurrentStatus() != boundStatus, "current death did not restore status");
  PrefsBridge.putString(ORDINARY, "detached");
  check("detached".equals(local.getString(ORDINARY, null)) && mirrored.equals(service.mirror.getString(ORDINARY, null)),
   "current death did not detach mirror");
 }

 public static void main(String[] args)throws Exception {
  test("service_death_before_first_bind_is_ignored", () -> {
   setup(false);
   assertDeathIgnored(new ApplicationCallbacks(), OLD);
  });
  test("late_death_keeps_current_activation_scope_status_and_mirror", () -> {
   setup(false);
   var app = new ApplicationCallbacks();
   var a = new Service("A", "v1", 1, 102, false);
   var b = new Service("B", "v2", 2, 102, false);
   app.onServiceBind(a);
   app.onServiceBind(b);
   PrefsBridge.putString(ORDINARY, "before");
   assertMirrored(b.mirror, "before");
   var boundStatus = FrameworkStatusManager.getCurrentStatus();
   int refreshes = ApplicationCallbacks.HomePageBannerManager.refreshes;
   app.onServiceDied(a);
   PrefsBridge.putString(ORDINARY, "after");
   check(ApplicationCallbacks.isModuleActivated && "after".equals(local.getString(ORDINARY, null))
    && "after".equals(b.mirror.getString(ORDINARY, null)), "active=" + ApplicationCallbacks.isModuleActivated
    + " local=" + local.getString(ORDINARY, null) + " B=" + b.mirror.getString(ORDINARY, null));
   check(!a.mirror.contains(ORDINARY) && ApplicationCallbacks.PermissionSettingsFragment.isModuleActive
    && ApplicationCallbacks.ScopeManager.bound == b, "old death affected scope, activation or old mirror");
   check(FrameworkStatusManager.getCurrentStatus() == boundStatus && ApplicationCallbacks.HomePageBannerManager.refreshes == refreshes,
    "old death restored status or refreshed banner");
   assertCurrentDeath(app, b, "after");
  });
  test("repeated_death_is_ignored_and_reused_service_can_die_again", () -> {
   setup(false);
   var app = new ApplicationCallbacks();
   var service = new Service("A", "v1", 1, 102, false);
   for (String value : List.of("first", "rebound")) {
    app.onServiceBind(service);
    PrefsBridge.putString(ORDINARY, value);
    assertMirrored(service.mirror, value);
    assertCurrentDeath(app, service, value);
    assertDeathIgnored(app, service);
   }
  });
  test("blocked_revision_atomic_local",()->{seed(OLD);local.after=()->status(local.getAll(),NEW);FrameworkStatusManager.onServiceBound(NEW);check(local.commits==1,"expected 1 local revision");});
  test("blocked_revision_atomic_remote",()->{seed(OLD);remote.after=()->status(remote.getAll(),NEW);FrameworkStatusManager.onServiceBound(NEW);check(remote.commits==1,"expected 1 remote revision");});
  test("compatible_to_blocked_gate_not_mixed",()->{seed(new Service("New","v1",1,102,false));local.after=()->{status(local.getAll(),NEW);check(!gate(local.getAll(),NEW),"partial status allowed blocked current framework");};FrameworkStatusManager.onServiceBound(NEW);});
  test("old_false_with_new_identity_never_temporarily_authorizes",()->{seed(new Service("Old","v1",1,102,false));AtomicBoolean leaked=new AtomicBoolean();local.after=()->{Map<String,?> m=local.getAll();if(Boolean.FALSE.equals(m.get(key("api_allow_hook")))&&gate(m,NEW))leaked.set(true);};FrameworkStatusManager.onServiceBound(NEW);check(!leaked.get(),"new blocked gate combined with old identity authorized current framework");});
  test("blocked_to_compatible_atomic",()->{seed(OLD);local.after=()->status(local.getAll(),OK);FrameworkStatusManager.onServiceBound(OK);check(gate(local.getAll(),OK),"compatible denied");});
  test("observers_only_see_complete_both_stores",()->{seed(OLD);AtomicReference<Throwable> mixed=new AtomicReference<>();context.resolver.observer=()->{try{status(local.getAll(),NEW);status(remote.getAll(),NEW);}catch(Throwable t){mixed.set(t);}};FrameworkStatusManager.onServiceBound(NEW);check(mixed.get()==null,"observer saw mixed revision: "+mixed.get());});
  test("unchanged_allow_notifications_preserved",()->{seed(OLD);FrameworkStatusManager.onServiceBound(NEW);check(context.resolver.events.size()==24,"expected 24 legacy typed URI notifications: "+context.resolver.events.size());check(context.resolver.events.stream().noneMatch(x->x.endsWith("framework_api_allow_hook")),"unchanged allow notified");});
  test("remote_unchanged_allow_not_added_to_editor",()->{seed(OLD);FrameworkStatusManager.onServiceBound(NEW);check(remote.committedKeys.stream().noneMatch(keys->keys.contains(key("api_allow_hook"))),"extra remote listener event for unchanged allow");});
  test("failed_allow_grant_repaired_in_single_retry_revision", () -> recoverStatus(NEW, OK, false));
  test("failed_allow_revocation_repaired_in_single_retry_revision", () -> recoverStatus(OK, NEW, true));
  test("same_handle_full_sync_repairs_unknown_allow_after_detach", () -> {
   Mirror mirror = seedMirror(NEW);
   failMirrorUpdate(mirror);
   PrefsBridge.setRemotePrefs(null);
   context.resolver.events.clear();
   PrefsBridge.setRemotePrefs(mirror);
   assertAllowRepaired(mirror);
   check(context.resolver.events.isEmpty(), "cache-equal repair emitted Provider diffs");
   int commits = mirror.commits;
   PrefsBridge.setRemotePrefs(mirror);
   check(mirror.commits == commits, "healthy equal full sync rewrote allow");
  });
  test("failed_full_sync_cannot_make_allow_cache_authoritative", () -> {
   Mirror mirror = seedMirror(NEW);
   PrefsBridge.setRemotePrefs(null);
   FrameworkStatusManager.onServiceBound(OK);
   mirror.fail = true;
   context.resolver.events.clear();
   PrefsBridge.setRemotePrefs(mirror);
   status(mirror.getAll(), OK);
   status(mirror.backend, NEW);
   check(context.resolver.events.isEmpty(), "failed full sync emitted Provider diffs");
   mirror.fail = false;
   FrameworkStatusManager.onServiceBound(OK);
   assertAllowRepaired(mirror);
  });
  test("failed_bind_snapshot_does_not_vouch_for_a_new_handle", () -> {
   Mirror mirror = seedMirror(OK);
   Mirror replacement = new Mirror();
   replacement.values.putAll(mirror.values);
   replacement.backend.putAll(mirror.backend);
   replacement.backend.put(ALLOW, false);
   replacement.throwRead = true;
   PrefsBridge.setRemotePrefs(replacement);
   replacement.throwRead = false;
   FrameworkStatusManager.onServiceBound(OK);
   assertAllowRepaired(replacement);
  });
  test("failed_single_allow_write_is_repaired_but_success_restores_deduplication", () -> {
   Mirror mirror = seedMirror(NEW);
   mirror.throwAfterCache = true;
   PrefsBridge.putBoolean(ALLOW, true);
   mirror.throwAfterCache = false;
   FrameworkStatusManager.onServiceBound(OK);
   assertAllowRepaired(mirror);
   mirror.fail = true;
   PrefsBridge.putBoolean(ALLOW, false);
   mirror.fail = false;
   PrefsBridge.putBoolean(ALLOW, true);
   FrameworkStatusManager.onServiceBound(OK);
   check(!mirror.committedKeys.getLast().contains(ALLOW), "acknowledged single allow put did not restore deduplication");
  });
  test("failed_allow_remove_is_repaired_even_when_handle_and_disk_are_empty_for_allow", () -> {
   Mirror mirror = seedMirror(OK);
   mirror.fail = true;
   PrefsBridge.removeByApp(ALLOW);
   mirror.fail = false;
   check(!mirror.values.containsKey(ALLOW) && mirror.backend.containsKey(ALLOW), "fixture did not lose remove");
   PrefsBridge.setRemotePrefs(mirror);
   assertAllowRepaired(mirror);
  });
  test("retry_clear_removes_unknown_allow_even_when_handle_is_empty", () -> {
   Mirror mirror = seedMirror(OK);
   mirror.fail = true;
   PrefsBridge.clearAllByApp();
   check(local.values.isEmpty() && mirror.values.isEmpty() && mirror.backend.containsKey(ALLOW), "fixture did not lose clear");
   mirror.fail = false;
   context.resolver.events.clear();
   PrefsBridge.clearAllByApp();
   assertAllowRepaired(mirror);
   check(context.resolver.events.isEmpty(), "repair of unknown key emitted Provider diffs");
   int commits = mirror.commits;
   PrefsBridge.clearAllByApp();
   check(mirror.commits == commits, "healthy empty clear rewrote allow");
  });
  test("remote_stale_allow_repaired_in_same_revision",()->{seed(OLD);remote.values.put(key("api_allow_hook"),true);remote.after=()->status(remote.getAll(),NEW);FrameworkStatusManager.onServiceBound(NEW);check(remote.commits==1&&remote.committedKeys.getFirst().contains(key("api_allow_hook")),"stale remote gate not repaired");});
  test("remote_read_failure_keeps_local_observers",()->{seed(OLD);remote.throwRead=true;FrameworkStatusManager.onServiceBound(NEW);status(local.getAll(),NEW);check(remote.commits==0&&context.resolver.events.size()==24,"local change hidden by failed remote getAll");});
  test("changed_allow_notifications_preserved",()->{seed(OLD);FrameworkStatusManager.onServiceBound(OK);check(context.resolver.events.size()==26,"expected 26 URI notifications");});
  test("missing_allow_notifications_preserved",()->{FrameworkStatusManager.onServiceBound(OK);check(context.resolver.events.size()==26,"missing allow not notified");status(local.getAll(),OK);});
  test("repeat_status_one_commit_per_store",()->{seed(NEW);FrameworkStatusManager.onServiceBound(NEW);check(local.commits==1&&remote.commits==1,"repeat revision split");check(context.resolver.events.size()==24,"repeat notifications changed");});
  test("long_code_exact",()->{FrameworkStatusManager.onServiceBound(NEW);check(local.getAll().get(key("check_version_code")) instanceof Long,"code type");status(remote.getAll(),NEW);});
  test("null_metadata_removes_previous",()->{seed(OLD);Service s=new Service(null,null,-1,100,false);FrameworkStatusManager.onServiceBound(s);status(local.getAll(),s);check(!local.contains(key("check_name"))&&!remote.contains(key("check_version")),"null not removed");check(context.resolver.events.size()==24,"deletion typed notifications changed");});
  test("service_exception_records_denial",()->{seed(OK);Service s=new Service("X","v3",4,0,true);FrameworkStatusManager.onServiceBound(s);status(local.getAll(),s);check(local.getString(key("check_detail"),"").contains("offline"),"error detail");check(FrameworkStatusManager.hasBlockingIssue(),"status denial lost");});
  test("name_normalization",()->{Service s=new Service(" New "," v2 ",2,102,false);FrameworkStatusManager.onServiceBound(s);status(local.getAll(),s);});
  test("physical_read_failure_skips_publication",()->{seed(OLD);local.throwRead=true;FrameworkStatusManager.onServiceBound(NEW);check(local.commits==0&&remote.commits==0&&context.resolver.events.isEmpty(),"unavailable physical snapshot propagated");check(FrameworkStatusManager.getCurrentStatus().getFrameworkName().equals("New"),"service status not updated after preference read failure");});
  test("physical_commit_false_skips_remote_notifications",()->{seed(OLD);local.fail=true;FrameworkStatusManager.onServiceBound(NEW);check(remote.commits==0&&context.resolver.events.isEmpty(),"failed physical propagated");status(local.getAll(),OLD);});
  test("physical_commit_false_after_memory_publish_is_whole",()->{seed(OLD);local.fail=local.publishBeforeFailure=true;local.after=()->status(local.getAll(),NEW);FrameworkStatusManager.onServiceBound(NEW);status(local.getAll(),NEW);check(remote.commits==0&&context.resolver.events.isEmpty(),"failure propagated");});
  test("physical_commit_throw_skips_remote_notifications",()->{seed(OLD);local.throwCommit=true;FrameworkStatusManager.onServiceBound(NEW);check(remote.commits==0&&context.resolver.events.isEmpty(),"exception propagated");status(local.getAll(),OLD);});
  test("physical_read_only_no_partial_status",()->{seed(OLD);local.readOnly=true;FrameworkStatusManager.onServiceBound(NEW);check(remote.commits==0&&context.resolver.events.isEmpty(),"readonly propagated");status(local.getAll(),OLD);});
  test("remote_failure_keeps_local_observers",()->{seed(OLD);remote.fail=true;FrameworkStatusManager.onServiceBound(NEW);status(local.getAll(),NEW);status(remote.getAll(),OLD);check(context.resolver.events.size()==24,"local change hidden");});
  test("remote_throw_keeps_local_observers",()->{seed(OLD);remote.throwCommit=true;FrameworkStatusManager.onServiceBound(NEW);status(local.getAll(),NEW);check(context.resolver.events.size()==24,"local change hidden");});
  test("remote_read_only_keeps_local_observers",()->{seed(OLD);remote.readOnly=true;FrameworkStatusManager.onServiceBound(NEW);status(local.getAll(),NEW);check(context.resolver.events.size()==24,"local change hidden");});
  test("no_remote_local_revision_and_notifications",()->{setup(false);seed(OLD);FrameworkStatusManager.onServiceBound(NEW);status(local.getAll(),NEW);check(local.commits==1&&context.resolver.events.size()==24,"local only behavior");});
  test("hook_process_read_only",()->{seed(OLD);PrefsBridge.initForHook(remote);FrameworkStatusManager.onServiceBound(NEW);check(local.commits==0&&remote.commits==0&&context.resolver.events.isEmpty(),"hook wrote status");});
  test("bootstrap_gate_default_unchanged",()->{FrameworkStatusManager.init();check(local.getBoolean(key("api_allow_hook"),false),"default absent");check(local.commits==1,"init writes");FrameworkStatusManager.init();check(local.commits==1,"init rewrote present");});
  test("single_pref_write_behavior_unchanged",()->{PrefsBridge.putByApp("ordinary",7);check(local.commits==1&&remote.commits==1&&context.resolver.events.size()==2,"normal write changed");check(local.getInt("prefs_key_ordinary",0)==7,"normal value");});
  test("concurrent_status_callbacks_ordered",()->{seed(OLD);CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);AtomicReference<Throwable> error=new AtomicReference<>();AtomicInteger once=new AtomicInteger();remote.before=()->{if(once.getAndIncrement()==0){entered.countDown();await(release);}};Thread a=new Thread(()->{try{FrameworkStatusManager.onServiceBound(NEW);}catch(Throwable t){error.set(t);}});Thread b=new Thread(()->{try{FrameworkStatusManager.onServiceBound(OK);}catch(Throwable t){error.set(t);}});a.start();await(entered);b.start();release.countDown();a.join(5000);b.join(5000);check(!a.isAlive()&&!b.isAlive()&&error.get()==null,"threads failed "+error.get());status(local.getAll(),OK);status(remote.getAll(),OK);check(FrameworkStatusManager.getCurrentStatus().isHookAllowed(),"UI status reordered");});
  test("remote_bind_sync_waits_for_complete_revision",()->{seed(OLD);CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);Prefs fresh=new Prefs();AtomicReference<Throwable> error=new AtomicReference<>();remote.before=()->{entered.countDown();await(release);};Thread a=new Thread(()->{try{FrameworkStatusManager.onServiceBound(NEW);}catch(Throwable t){error.set(t);}});Thread b=new Thread(()->{try{PrefsBridge.setRemotePrefs(fresh);}catch(Throwable t){error.set(t);}});a.start();await(entered);b.start();release.countDown();a.join(5000);b.join(5000);check(!a.isAlive()&&!b.isAlive()&&error.get()==null,"bind race "+error.get());status(fresh.getAll(),NEW);check(fresh.commits==1,"new remote split");});
  test("bind_snapshot_cannot_overwrite_put", () -> bindSnapshotRace(() -> PrefsBridge.putString(ORDINARY, "new"), "new"));
  test("slow_remote_put_cannot_restore_later_clear", () -> remoteCommitRace(PrefsBridge::clearAllByApp, null));
  test("old_increment_cannot_pollute_new_binding", () -> rebindAfterPhysicalCommit(false));
  test("old_increment_cannot_pollute_reused_binding_handle", () -> rebindAfterPhysicalCommit(true));
  test("slow_framework_revision_cannot_restore_cleared_state", () -> {
   seed(OLD);
   PauseOnce pause = new PauseOnce();
   remote.before = pause;
   interleave(pause, () -> FrameworkStatusManager.onServiceBound(NEW), PrefsBridge::clearAllByApp);
   check(local.getAll().isEmpty() && remote.getAll().isEmpty(), "reset restored stale framework status");
  });
  test("bind_only_notifies_successfully_mirrored_diffs", () -> {
   PrefsBridge.putString(ORDINARY, "old");
   Prefs fresh = new Prefs();
   fresh.values.put("prefs_key_remote_only", 3);
   fresh.fail = true;
   context.resolver.events.clear();
   PrefsBridge.setRemotePrefs(fresh);
   check(context.resolver.events.isEmpty(), "failed full sync notified observers");
   fresh.fail = false;
   PrefsBridge.setRemotePrefs(fresh);
   check(context.resolver.events.size() == 4, "full sync emitted wrong URI count");
   check(context.resolver.events.get(0).endsWith("/integer/prefs_key_remote_only"), "remote removal lost its URI type");
   check(context.resolver.events.get(2).endsWith("/string/" + ORDINARY), "remote update lost its URI type");
   context.resolver.events.clear();
   PrefsBridge.setRemotePrefs(fresh);
   check(context.resolver.events.isEmpty(), "unchanged full sync notified observers");
  });
  test("bind_observer_runs_outside_mirror_monitor", () -> {
   PrefsBridge.putString(ORDINARY, "old");
   observerOutsideMirrorLock(() -> PrefsBridge.setRemotePrefs(new Prefs()));
  });
  test("status_observer_runs_outside_mirror_monitor", () -> observerOutsideMirrorLock(() -> FrameworkStatusManager.onServiceBound(NEW)));
  System.out.println("RESULT "+passed+" passed, "+failed+" failed");if(failed!=0)System.exit(1);
 }
}

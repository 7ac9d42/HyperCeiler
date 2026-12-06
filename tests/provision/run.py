"""Compile the production OOBE transitions against independent CE/DE in-memory files."""
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

SOURCE = HERE.parents[1] / 'library/provision/src/main/java/fan/provision/OobeUtils.java'

stubs = {
    'android.content.Context': '''import java.util.*;
public class Context {
    public static final int MODE_PRIVATE=0;
    private final Map<String,SharedPreferences> files=new HashMap<>();
    private Context dp;
    public SharedPreferences getSharedPreferences(String name,int mode){return files.computeIfAbsent(name,k->new SharedPreferences());}
    public Context createDeviceProtectedStorageContext(){if(dp==null)dp=new Context();return dp;}
}''',
    'android.content.SharedPreferences': '''import java.util.*;
public class SharedPreferences {
    private final Map<String,Object> data=new HashMap<>();
    public boolean getBoolean(String k,boolean d){return (boolean)data.getOrDefault(k,d);}
    public String getString(String k,String d){return (String)data.getOrDefault(k,d);}
    public Editor edit(){return new Editor();}
    public class Editor {
        private final Map<String,Object> puts=new HashMap<>(); private boolean clear;
        public Editor clear(){clear=true;return this;}
        public Editor putBoolean(String k,boolean v){puts.put(k,v);return this;}
        public Editor putString(String k,String v){puts.put(k,v);return this;}
        public void apply(){if(clear)data.clear();data.putAll(puts);}
    }
}''',
    'android.content.Intent': 'public class Intent { public boolean getBooleanExtra(String k,boolean d){return true;} }',
    'android.app.Activity': 'public class Activity extends android.content.Context { public android.content.Intent getIntent(){return new android.content.Intent();} }',
}
run_fixture([SOURCE, HERE / 'ProvisionTest.java'], stubs, 'ProvisionTest')

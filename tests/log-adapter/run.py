#!/usr/bin/env python3
"""Exercise the adapter's real diff callback; no Android views, device or database."""
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

LOG = HERE.parents[1] / 'app/src/main/java/com/sevtinge/hyperceiler/log'
annotations = {'Entity': 'String tableName(); Index[] indices();', 'Index': 'String[] value();',
               'PrimaryKey': 'boolean autoGenerate();', 'Ignore': '',
               'ColumnInfo': 'String name(); String defaultValue() default "";'}
stubs = {f'androidx.room.{name}': f'public @interface {name} {{ {body} }}' for name, body in annotations.items()}
stubs['androidx.recyclerview.widget.DiffUtil'] = '''public class DiffUtil { public abstract static class Callback {
    public abstract int getOldListSize(); public abstract int getNewListSize();
    public abstract boolean areItemsTheSame(int a, int b); public abstract boolean areContentsTheSame(int a, int b);
} }'''
run_fixture([LOG / 'db/LogEntry.java', LOG / 'HomeLayoutEngineLogNames.java', LOG / 'LogRowDiff.java',
             HERE / 'LogRowDiffTest.java'], stubs, 'com.sevtinge.hyperceiler.log.LogRowDiffTest')

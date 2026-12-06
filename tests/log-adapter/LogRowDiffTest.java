/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.log;

import com.sevtinge.hyperceiler.log.db.LogEntry;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

public class LogRowDiffTest {
    private static final LogRowDiff.Presentation BASE = new LogRowDiff.Presentation("log", Locale.US, ZoneId.of("UTC"));

    private static LogEntry row(long id, String tag, String message, String group, String pids) {
        var entry = new LogEntry("Xposed", "I", tag, message, 100, group, pids);
        entry.setId(id);
        return entry;
    }

    public static void main(String[] args) {
        var a = row(1, null, "log", "log", "1");
        var fresh = row(1, null, "log", "log", "1");
        var metadata = row(1, null, "log", "log.old", "2");
        var changed = row(2, "tag", "before", "log", "1");
        var updated = row(2, "tag", "after", "log", "1");
        var next = List.of(updated, metadata);
        var diff = new LogRowDiff(List.of(a, changed), next, BASE, BASE);
        assert diff.areItemsTheSame(0, 1) && !diff.areItemsTheSame(0, 0);
        assert diff.areContentsTheSame(0, 1) : "moving a row or changing only detail metadata must not force a rebind";
        assert diff.areItemsTheSame(1, 0) && !diff.areContentsTheSame(1, 0) : "updated message on same ID";
        assert new LogRowDiff(List.of(a), List.of(fresh), BASE, BASE).areContentsTheSame(0, 0) : "fresh Room instance";
        for (var different : List.of(new LogEntry("App", "I", null, "log", 100),
                                     new LogEntry("Xposed", "W", null, "log", 100),
                                     new LogEntry("Xposed", "I", "new tag", "log", 100),
                                     new LogEntry("Xposed", "I", null, "log", 200))) {
            assert !a.hasSameListContent(different) : "row display field changed";
        }
        for (var p : List.of(new LogRowDiff.Presentation("other", BASE.locale(), BASE.zone()),
                             new LogRowDiff.Presentation("", BASE.locale(), BASE.zone()),
                             new LogRowDiff.Presentation("log", Locale.CHINA, BASE.zone()),
                             new LogRowDiff.Presentation("log", BASE.locale(), ZoneId.of("Asia/Shanghai")))) {
            assert !new LogRowDiff(List.of(a), List.of(a), BASE, p).areContentsTheSame(0, 0) : p;
        }
        System.out.println("PASS row identity, fresh query objects, metadata-only moves, edited rows and presentation changes");
    }
}

/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.log;

import androidx.recyclerview.widget.DiffUtil;

import com.sevtinge.hyperceiler.log.db.LogEntry;

import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

final class LogRowDiff extends DiffUtil.Callback {
    // Row text depends on the default locale and time zone, not just the query.
    record Presentation(String keyword, Locale locale, ZoneId zone) {
        static Presentation current(String keyword) {
            return new Presentation(keyword, Locale.getDefault(), ZoneId.systemDefault());
        }
    }

    private final List<LogEntry> before, after;
    private final boolean samePresentation;

    LogRowDiff(List<LogEntry> before, List<LogEntry> after, Presentation previous, Presentation next) {
        this.before = before;
        this.after = after;
        samePresentation = next.equals(previous);
    }

    @Override public int getOldListSize() { return before.size(); }
    @Override public int getNewListSize() { return after.size(); }

    @Override public boolean areItemsTheSame(int oldPos, int newPos) {
        return before.get(oldPos).getId() == after.get(newPos).getId();
    }

    @Override public boolean areContentsTheSame(int oldPos, int newPos) {
        return samePresentation && before.get(oldPos).hasSameListContent(after.get(newPos));
    }
}

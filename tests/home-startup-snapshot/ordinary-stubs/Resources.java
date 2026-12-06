/* SPDX-License-Identifier: AGPL-3.0-or-later */
package android.content.res;

import android.util.DisplayMetrics;

public class Resources {
    private static final Resources INSTANCE = new Resources();
    public static final DisplayMetrics metrics = new DisplayMetrics();

    public static Resources getSystem() { return INSTANCE; }
    public DisplayMetrics getDisplayMetrics() { return metrics; }
}

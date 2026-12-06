package com.sevtinge.hyperceiler.libhook.utils.api;

public class PropUtils {
    public static String name, value;
    public static boolean accept, persist;

    public static String getProp(String key, String fallback) {
        return key.equals(name) && value != null ? value : fallback;
    }
    public static boolean setProp(String key, Object next) {
        if (!accept || !key.equals(name)) return false;
        if (persist) value = next.toString();
        return true;
    }
}

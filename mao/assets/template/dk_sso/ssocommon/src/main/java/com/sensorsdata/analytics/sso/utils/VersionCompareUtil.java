package com.sensorsdata.analytics.sso.utils;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class VersionCompareUtil {
    public static int compareVersion(String v1, String v2) {
        if (v1.equals(v2)) {
            return 0;
        }
        String[] version1Array = v1.split("[._]");
        String[] version2Array = v2.split("[._]");
        int minLen = Math.min(version1Array.length, version2Array.length);
        long diff = 0L;
        int index = 0;
        for (; index < minLen && (diff = Long.parseLong(version1Array[index]) - Long.parseLong(version2Array[index])) == 0L; ++index) {
        }
        if (diff == 0L) {
            int i;
            for (i = index; i < version1Array.length; ++i) {
                if (Long.parseLong(version1Array[i]) <= 0L) continue;
                return 1;
            }
            for (i = index; i < version2Array.length; ++i) {
                if (Long.parseLong(version2Array[i]) <= 0L) continue;
                return -1;
            }
            return 0;
        }
        return diff > 0L ? 1 : -1;
    }

    public static boolean equ(String v1, String v2) {
        return VersionCompareUtil.compareVersion(v1, v2) == 0;
    }

    public static boolean neq(String v1, String v2) {
        return VersionCompareUtil.compareVersion(v1, v2) != 0;
    }

    public static boolean lss(String v1, String v2) {
        return VersionCompareUtil.compareVersion(v1, v2) == -1;
    }

    public static boolean leq(String v1, String v2) {
        return VersionCompareUtil.compareVersion(v1, v2) <= 0;
    }

    public static boolean gtr(String v1, String v2) {
        return VersionCompareUtil.compareVersion(v1, v2) == 1;
    }

    public static boolean geq(String v1, String v2) {
        return VersionCompareUtil.compareVersion(v1, v2) >= 0;
    }
}

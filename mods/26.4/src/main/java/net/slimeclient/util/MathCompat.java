package net.slimeclient.util;

/** 26.4 removed Mth.clamp: the same overloads. */
public final class MathCompat {
    private MathCompat() {}
    public static int clamp(int v, int lo, int hi) { return v < lo ? lo : Math.min(v, hi); }
    public static long clamp(long v, long lo, long hi) { return v < lo ? lo : Math.min(v, hi); }
    public static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }
    public static double clamp(double v, double lo, double hi) { return v < lo ? lo : Math.min(v, hi); }
}

package net.slimeclient.util;

import java.util.ArrayDeque;
import java.util.Deque;

/** Counts mouse clicks of the last second (polled every frame, so even fast clicking is caught). */
public final class ClickTracker {
    private ClickTracker() {}

    private static final Deque<Long> LEFT = new ArrayDeque<Long>(), RIGHT = new ArrayDeque<Long>();
    private static boolean leftDown, rightDown;

    public static void frame() {
        boolean l = org.lwjgl.input.Mouse.isButtonDown(0), r = org.lwjgl.input.Mouse.isButtonDown(1);
        long now = System.currentTimeMillis();
        if (l && !leftDown) LEFT.addLast(now);
        if (r && !rightDown) RIGHT.addLast(now);
        leftDown = l;
        rightDown = r;
        while (!LEFT.isEmpty() && now - LEFT.peekFirst() > 1000) LEFT.pollFirst();
        while (!RIGHT.isEmpty() && now - RIGHT.peekFirst() > 1000) RIGHT.pollFirst();
    }

    public static int left() {
        return LEFT.size();
    }

    public static int right() {
        return RIGHT.size();
    }
}

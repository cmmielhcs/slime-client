package net.slimeclient.util;

/**
 * Minecraft 26.3+ (SDL) numbers mouse buttons 1 = left, 2 = middle, 3 = right, 4/5 = side; the Slime code uses the
 * GLFW numbers (0 = left, 1 = right, 2 = middle, 3/4 = side). Every button the mod reads goes through {@link #btn}.
 */
public final class Mouse {
    private Mouse() {}

    public static int btn(int sdl) {
        return switch (sdl) {
            case 1 -> 0;
            case 2 -> 2;
            case 3 -> 1;
            default -> sdl - 1;
        };
    }
}

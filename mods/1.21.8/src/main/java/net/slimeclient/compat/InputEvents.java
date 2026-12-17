package net.slimeclient.compat;

/**
 * Minecraft 1.21.9+ hands screens input as event records; 1.21.6 – 1.21.8 pass the raw values. These records carry
 * them the same way, so the shared screen code reads {@code event.x()}, {@code event.key()} … on every version.
 */
public final class InputEvents {
    private InputEvents() {}

    public record MouseButtonEvent(double x, double y, int button) {}

    public record KeyEvent(int key, int scancode, int modifiers) {}

    public record CharacterEvent(int codepoint, int modifiers) {}
}

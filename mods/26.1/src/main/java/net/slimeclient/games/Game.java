package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * One minigame. The Minigames screen calls {@link #update} every frame with the time since the last one, and
 * {@link #draw} with the game's area; mouse positions are relative to that area.
 */
public abstract class Game {
    /** Raw GLFW key codes (26.3 has no GLFW class to name them). */
    public static final int LEFT = 263, RIGHT = 262, UP = 265, DOWN = 264, SPACE = 32, ENTER = 257, ESC = 256, R = 82, P = 80,
            W = 87, A = 65, S = 83, D = 68, C = 67, Z = 90, X = 88, F = 70, SHIFT = 340, RSHIFT = 344, BACKSPACE = 259;

    /** What the screen needs to know when a game ends. */
    public interface Host {
        /** An arcade game ended with this score (sent to the leaderboard). */
        void arcadeOver(Game game, int score);

        /** A versus game ended: "win", "loss" or "draw". */
        void versusOver(VersusGame game, String result);

        /** A move for the friend you play against. */
        void send(VersusGame game, String move);
    }

    public final Fx fx = new Fx();
    public Host host;
    public int score;
    public boolean over;
    /** The big line of the end card ("Game Over", "You win!"). */
    public String title = "Game Over";
    public String subtitle = "";
    protected float time;

    public abstract GameInfo info();

    /** Starts a fresh round. */
    public abstract void reset();

    public abstract void update(float dt);

    public abstract void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my);

    public boolean keyDown(int key) {
        return false;
    }

    public void keyUp(int key) {}

    public boolean mouseDown(float mx, float my, int button) {
        return false;
    }

    public void mouseUp(float mx, float my, int button) {}

    /** The controls, shown under the game. */
    public abstract String help();

    /** The number in the header, or null to show none. */
    public String scoreText() {
        return String.valueOf(score);
    }

    /** Ends an arcade round. */
    protected void gameOver() {
        if (over) return;
        over = true;
        if (host != null) host.arcadeOver(this, score);
    }

    /** The screen may pause the game (Esc menu, window lost focus). */
    public boolean pausable() {
        return true;
    }
}

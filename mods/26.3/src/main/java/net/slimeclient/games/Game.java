package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * One minigame. The Minigames screen calls {@link #update} every frame with the time since the last one, and
 * {@link #draw} with the game's area; mouse positions are relative to that area.
 */
public abstract class Game {
    /** Key codes of this Minecraft (26.3+: SDL scancodes), named once for all games. */
    public static final int LEFT = com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, RIGHT = com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT,
            UP = com.mojang.blaze3d.platform.InputConstants.KEY_UP, DOWN = com.mojang.blaze3d.platform.InputConstants.KEY_DOWN,
            SPACE = com.mojang.blaze3d.platform.InputConstants.KEY_SPACE, ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            ESC = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, R = com.mojang.blaze3d.platform.InputConstants.KEY_R,
            P = com.mojang.blaze3d.platform.InputConstants.KEY_P, W = com.mojang.blaze3d.platform.InputConstants.KEY_W,
            A = com.mojang.blaze3d.platform.InputConstants.KEY_A, S = com.mojang.blaze3d.platform.InputConstants.KEY_S,
            D = com.mojang.blaze3d.platform.InputConstants.KEY_D, C = com.mojang.blaze3d.platform.InputConstants.KEY_C,
            Z = com.mojang.blaze3d.platform.InputConstants.KEY_Z, X = com.mojang.blaze3d.platform.InputConstants.KEY_X,
            F = com.mojang.blaze3d.platform.InputConstants.KEY_F, SHIFT = com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT,
            RSHIFT = com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT, BACKSPACE = com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE;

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

package net.slimeclient.photo;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;

import static net.slimeclient.util.Render2D.*;

/**
 * The photo mode panel (bottom left): field of view, tilt, flying speed, freeze, your player, a grid – and the shutter.
 * Dragging anywhere else turns the camera; WASD / Space / Shift fly (see {@link PhotoMode#frame}). H hides the panel,
 * Enter takes the photo, Esc ends photo mode.
 */
public final class PhotoScreen extends Screen {
    private static final float PW = 168;
    private final Anim open = new Anim(0, 10);
    private boolean hidden, grid;
    /** Frames left to draw without the panel before the picture is taken (0 = no picture coming). */
    private int shutter;
    private long flashAt;
    /** The slider being dragged (0 fov, 1 tilt, 2 speed) or -1; the camera is being turned while {@code looking}. */
    private int dragging = -1;
    private boolean looking;
    private double lastX, lastY;
    private final float[][] sliderBox = new float[3][];
    private final float[][] toggleBox = new float[3][];
    private float[] shotBox, exitBox;

    public PhotoScreen() {
        super(Component.literal("Photo mode"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Never typing here, but kept so the camera keys could be paused for a text field. */
    boolean typing() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        if (shutter > 0) {
            // nothing on screen for a few frames, then the picture
            if (--shutter == 0) {
                PhotoMode.save(Minecraft.getInstance());
                flashAt = System.currentTimeMillis();
                UiSound.play(UiSound.Kind.CLICK);
            }
            return;
        }
        // the white flash of the shutter
        long since = System.currentTimeMillis() - flashAt;
        if (since < 260) roundRect(ctx, 0, 0, width, height, 0, alpha(0xFFFFFFFF, 0.55f * (1 - since / 260f)));
        if (grid) {
            int c = 0x55FFFFFF;
            for (int i = 1; i < 3; i++) {
                roundRect(ctx, width * i / 3f, 0, 1, height, 0, c);
                roundRect(ctx, 0, height * i / 3f, width, 1, 0, c);
            }
        }
        float p = Anim.easeOutCubic(Math.min(1, open.to(hidden ? 0 : 1)));
        if (p < 0.02f) {
            text(ctx, "H – show the panel", 8, height - 14, alpha(0xFFFFFFFF, 0.55f), 1, true);
            return;
        }
        float x = 10 - (1 - p) * (PW + 20), y = height - 236, w = PW;
        glass(ctx, x, y, w, 226, 10, p, true);
        text(ctx, "PHOTO MODE", x + 12, y + 10, alpha(ACCENT, p), 1, true);
        text(ctx, "only you see this", x + 12, y + 21, alpha(SUBTEXT, p), 0.75f, false);
        float yy = y + 36;
        String[] names = {"Field of view", "Tilt", "Speed"};
        float[] vals = {(PhotoMode.fov - 10) / 100f, (PhotoMode.roll + 45) / 90f, (PhotoMode.speed - 0.5f) / 19.5f};
        String[] shown = {Math.round(PhotoMode.fov) + "°", Math.round(PhotoMode.roll) + "°", String.format("%.1f", PhotoMode.speed)};
        for (int i = 0; i < 3; i++) {
            text(ctx, names[i], x + 12, yy, alpha(TEXT, p), 0.85f, false);
            text(ctx, shown[i], x + w - 12 - font.width(shown[i]) * 0.85f, yy, alpha(SUBTEXT, p), 0.85f, false);
            float bx = x + 12, by = yy + 11, bw = w - 24;
            roundRect(ctx, bx, by, bw, 4, 2, alpha(0x33FFFFFF, p));
            roundRect(ctx, bx, by, bw * clamp(vals[i]), 4, 2, alpha(ACCENT, p));
            roundRect(ctx, bx + bw * clamp(vals[i]) - 4, by - 2, 8, 8, 4, alpha(0xFFFFFFFF, p));
            sliderBox[i] = new float[]{bx - 4, by - 6, bw + 8, 16};
            yy += 26;
        }
        String[] tn = {"Freeze the world", "Show my player", "Grid"};
        boolean[] tv = {PhotoMode.freeze, PhotoMode.showPlayer, grid};
        for (int i = 0; i < 3; i++) {
            text(ctx, tn[i], x + 12, yy + 1, alpha(TEXT, p), 0.85f, false);
            toggle(ctx, x + w - 34, yy - 2, tv[i] ? 1 : 0, p);
            toggleBox[i] = new float[]{x + 8, yy - 4, w - 16, 16};
            yy += 18;
        }
        yy += 4;
        shotBox = new float[]{x + 12, yy, w - 24, 20};
        boolean hs = in(shotBox, mouseX, mouseY);
        roundRect(ctx, shotBox[0], shotBox[1], shotBox[2], shotBox[3], 6, alpha(hs ? ACCENT : ACCENT_DARK, p));
        centeredText(ctx, "Take photo  (Enter)", x + w / 2, yy + 6, alpha(0xFF06210A, p), 0.9f, false);
        yy += 24;
        exitBox = new float[]{x + 12, yy, w - 24, 16};
        boolean he = in(exitBox, mouseX, mouseY);
        roundRect(ctx, exitBox[0], exitBox[1], exitBox[2], exitBox[3], 6, alpha(he ? 0x44FFFFFF : 0x22FFFFFF, p));
        centeredText(ctx, "Exit  (Esc)", x + w / 2, yy + 4, alpha(TEXT, p), 0.85f, false);
        text(ctx, "WASD fly · Space/Shift up/down · drag to look · H hide", x + 2, y + 230, alpha(0xCCFFFFFF, p), 0.7f, true);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static boolean in(float[] b, double mx, double my) {
        return b != null && mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3];
    }

    private void setSlider(int i, double mx) {
        float[] b = sliderBox[i];
        float t = clamp((float) ((mx - b[0] - 4) / (b[2] - 8)));
        if (i == 0) PhotoMode.fov = 10 + t * 100;
        else if (i == 1) PhotoMode.roll = Math.round(-45 + t * 90);
        else PhotoMode.speed = 0.5f + t * 19.5f;
    }

    private boolean panelOn() {
        return !hidden && shutter == 0;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (panelOn()) {
            for (int i = 0; i < 3; i++) {
                if (in(sliderBox[i], mx, my)) {
                    dragging = i;
                    setSlider(i, mx);
                    return true;
                }
            }
            for (int i = 0; i < 3; i++) {
                if (in(toggleBox[i], mx, my)) {
                    UiSound.play(UiSound.Kind.CLICK);
                    if (i == 0) {
                        PhotoMode.freeze = !PhotoMode.freeze;
                        PhotoMode.setFrozen(Minecraft.getInstance(), PhotoMode.freeze, false);
                    } else if (i == 1) PhotoMode.showPlayer = !PhotoMode.showPlayer;
                    else grid = !grid;
                    return true;
                }
            }
            if (in(shotBox, mx, my)) {
                takePhoto();
                return true;
            }
            if (in(exitBox, mx, my)) {
                onClose();
                return true;
            }
        }
        looking = true;
        lastX = mx;
        lastY = my;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging >= 0) {
            setSlider(dragging, event.x());
            return true;
        }
        if (looking) {
            PhotoMode.look(event.x() - lastX, event.y() - lastY);
            lastX = event.x();
            lastY = event.y();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = -1;
        looking = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        // the wheel zooms (field of view)
        PhotoMode.fov = Math.max(10, Math.min(110, PhotoMode.fov - (float) vertical * 4));
        return true;
    }

    /** Dev test: the grid on. */
    public void devGrid() {
        grid = true;
    }

    public void takePhoto() {
        if (shutter == 0) shutter = 3;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int k = event.key();
        if (k == InputConstants.KEY_H) {
            hidden = !hidden;
            return true;
        }
        if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER || k == InputConstants.KEY_F2) {
            takePhoto();
            return true;
        }
        if (k == InputConstants.KEY_R) {
            PhotoMode.roll = 0;
            return true;
        }
        if (k == InputConstants.KEY_F6) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        super.onClose();
        PhotoMode.stop(Minecraft.getInstance());
    }

    @Override
    public void removed() {
        // any other way out (another screen, leaving the world) ends photo mode too
        if (PhotoMode.active) PhotoMode.stop(Minecraft.getInstance());
    }
}

package net.slimeclient.module.impl;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.slimeclient.SlimeClient;
import net.slimeclient.mixin.SimpleOptionAccessor;
import net.slimeclient.module.Module;
import net.slimeclient.module.PreviewScene;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Anim;
import net.slimeclient.util.Render2D;

/** Gameplay/render modules that are not HUD elements. */
public final class RenderModules {
    private RenderModules() {}

    public static final class Zoom extends Module {
        public final Setting.Number factor = add(new Setting.Number("Zoom Factor", 4, 2, 15, 0.5, "x"));
        public final Setting.Bool smooth = add(new Setting.Bool("Smooth Animation", true));
        public final Setting.Bool scroll = add(new Setting.Bool("Scroll to Adjust", true));
        public final Setting.Bool cinematic = add(new Setting.Bool("Cinematic Camera", true));
        private final Anim zoom = new Anim(1, 14);
        private double scrollMul = 1;
        private boolean wasActive, prevSmoothCam;

        public Zoom() {
            super("Zoom", "Hold C to zoom in. Scroll while zooming to change the level.", Category.RENDER, true);
        }

        public boolean active() {
            return isEnabled() && mc.screen == null && SlimeClient.zoomKey.isDown();
        }

        public double applyFov(double fov) {
            float target = active() ? (float) (factor.get() * scrollMul) : 1f;
            float z = smooth.on() ? zoom.to(target) : target;
            if (!smooth.on()) zoom.snap(target);
            return fov / Math.max(1f, z);
        }

        /** @return true if the scroll was consumed by zoom. */
        public boolean onScroll(double amount) {
            if (!active() || !scroll.on()) return false;
            scrollMul = Math.max(0.5, Math.min(4, scrollMul * (amount > 0 ? 1.15 : 1 / 1.15)));
            return true;
        }

        @Override
        public void onTick() {
            boolean a = active();
            if (a && !wasActive && cinematic.on()) {
                prevSmoothCam = mc.options.smoothCamera;
                mc.options.smoothCamera = true;
            } else if (!a && wasActive) {
                if (cinematic.on()) mc.options.smoothCamera = prevSmoothCam;
                scrollMul = 1;
            }
            wasActive = a;
        }
    }

    public static final class ItemPhysics extends Module {
        public final Setting.Number spin = add(new Setting.Number("Spin Speed", 1, 0.2, 3, 0.1, "x"));

        public ItemPhysics() {
            super("Item Physics", "Dropped items lie flat on the ground and tumble while falling.", Category.RENDER, true);
        }
    }

    public static final class Fullbright extends Module {
        private double previous = 0.5;

        public Fullbright() {
            super("Fullbright", "See clearly in caves and at night without torches.", Category.RENDER, false);
        }

        @Override
        public void onEnable() {
            previous = Math.min(1.0, mc.options.gamma().get());
        }

        @Override
        public void onTick() {
            if (mc.options.gamma().get() < 15) {
                ((SimpleOptionAccessor) (Object) mc.options.gamma()).slime$setValue(16.0);
            }
        }

        @Override
        public void onDisable() {
            ((SimpleOptionAccessor) (Object) mc.options.gamma()).slime$setValue(previous);
        }
    }

    public static final class LowFire extends Module {
        public final Setting.Number height = add(new Setting.Number("Lower By", 0.3, 0.1, 0.5, 0.05, ""));

        public LowFire() {
            super("Low Fire", "Lowers the fire overlay so you can see while burning.", Category.RENDER, false);
        }
    }

    public static final class LowShield extends Module {
        public final Setting.Number size = add(new Setting.Number("Size", 0.75, 0.4, 1, 0.05, "x"));
        public final Setting.Number lower = add(new Setting.Number("Lower By", 0.08, 0, 0.3, 0.02, ""));

        public LowShield() {
            super("Low Shield", "Makes the shield in your hand smaller and lower, so it covers less of the screen.", Category.RENDER, false);
        }
    }

    public static final class NoHurtCam extends Module {
        public NoHurtCam() {
            super("No Hurt Cam", "Removes the camera shake when you take damage.", Category.RENDER, false);
        }
    }

    public static final class Crosshair extends Module {
        public final Setting.Number size = add(new Setting.Number("Length", 4, 1, 12, 0.5, "px"));
        public final Setting.Number gap = add(new Setting.Number("Gap", 2, 0, 8, 0.5, "px"));
        public final Setting.Number thickness = add(new Setting.Number("Thickness", 1, 0.5, 3, 0.5, "px"));
        public final Setting.Bool dot = add(new Setting.Bool("Center Dot", false));
        public final Setting.Bool outline = add(new Setting.Bool("Outline", true));
        public final Setting.Bool colored = add(new Setting.Bool("Colored", false));
        public final Setting.Number hue = add(new Setting.Number("Hue", 110, 0, 360, 5, "°"));
        public final Setting.Bool rainbow = add(new Setting.Bool("Rainbow", false));

        public Crosshair() {
            super("Custom Crosshair", "A clean, configurable crosshair.", Category.RENDER, false);
        }

        public int color() {
            if (rainbow.on()) return Render2D.chroma(0);
            if (!colored.on()) return 0xFFFFFFFF;
            return 0xFF000000 | java.awt.Color.HSBtoRGB(hue.f() / 360f, 0.7f, 1f);
        }

        public void draw(GuiGraphics ctx) {
            drawAt(ctx, ctx.guiWidth() / 2f, ctx.guiHeight() / 2f);
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** Crosshair over a little scene, drawn 2x so every pixel setting is visible. */
        @Override
        public void drawPreview(GuiGraphics ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            PreviewScene.block(ctx, x + w / 2, y + h * 0.62f, 26, alpha);
            var m = ctx.pose();
            m.pushPose();
            m.translate(x + w / 2, y + h / 2, 0);
            m.scale(2, 2, 1);
            drawAt(ctx, 0, 0);
            m.popPose();
        }

        public void drawAt(GuiGraphics ctx, float cx, float cy) {
            float t = thickness.f(), l = size.f(), g = gap.f();
            int col = color();
            for (int pass = outline.on() ? 0 : 1; pass < 2; pass++) {
                float o = pass == 0 ? 0.5f : 0;
                int c = pass == 0 ? 0xC0000000 : col;
                Render2D.roundRect(ctx, cx - t / 2 - o, cy - g - l - o, t + 2 * o, l + 2 * o, 0, c);
                Render2D.roundRect(ctx, cx - t / 2 - o, cy + g - o, t + 2 * o, l + 2 * o, 0, c);
                Render2D.roundRect(ctx, cx - g - l - o, cy - t / 2 - o, l + 2 * o, t + 2 * o, 0, c);
                Render2D.roundRect(ctx, cx + g - o, cy - t / 2 - o, l + 2 * o, t + 2 * o, 0, c);
                if (dot.on()) Render2D.roundRect(ctx, cx - t / 2 - o, cy - t / 2 - o, t + 2 * o, t + 2 * o, 0, c);
            }
        }
    }

    public static final class TimeChanger extends Module {
        public final Setting.Number time = add(new Setting.Number("Time of Day", 12, 0, 24, 0.5, "h"));

        public TimeChanger() {
            super("Time Changer", "Choose your own time of day (only for you).", Category.RENDER, false);
        }

        /** Hours on the clock to world ticks (tick 0 is 6:00). */
        public long ticks() {
            return (long) (((time.get() - 6 + 24) % 24) * 1000);
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        @Override
        public void drawPreview(GuiGraphics ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, ticks());
            String label = String.format(java.util.Locale.ROOT, "%02d:%02d", (int) Math.floor(time.get()) % 24, (int) Math.round((time.get() % 1) * 60));
            Render2D.centeredText(ctx, label, x + w / 2, y + h - 14, Render2D.textAlpha(0xFFFFFFFF, alpha), 1, true);
        }
    }

    public static final class ClearWeather extends Module {
        public ClearWeather() {
            super("Clear Weather", "Hides rain, snow and thunderstorms on your screen.", Category.RENDER, false);
        }
    }

    public static final class BlockOutline extends Module {
        public final Setting.Number hue = add(new Setting.Number("Hue", 110, 0, 360, 5, "°"));
        public final Setting.Number opacity = add(new Setting.Number("Opacity", 0.8, 0.1, 1, 0.05, ""));
        public final Setting.Bool rainbow = add(new Setting.Bool("Rainbow", false));

        public BlockOutline() {
            super("Block Outline", "Colors the outline of the block you are looking at.", Category.RENDER, false);
        }

        public float[] rgba() {
            int c = rainbow.on() ? Render2D.chroma(0) : java.awt.Color.HSBtoRGB(hue.f() / 360f, 0.75f, 1f);
            return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, opacity.f()};
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** A block with the outline drawn in the chosen colour and opacity. */
        @Override
        public void drawPreview(GuiGraphics ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            float s = Math.min(w, h) * 0.42f, cx = x + w / 2, cy = y + h * 0.55f;
            PreviewScene.block(ctx, cx, cy, s, alpha);
            float[] c = rgba();
            int col = ((int) (c[3] * alpha * 255) << 24) | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
            Render2D.roundOutline(ctx, cx - s / 2 - 1, cy - s / 2 - 1, s + 2, s + 2, 0, 1, col);
        }
    }

    public static final class HideArmor extends Module {
        public final Setting.Bool helmet = add(new Setting.Bool("Hide Helmet", true));
        public final Setting.Bool chestplate = add(new Setting.Bool("Hide Chestplate", false));
        public final Setting.Bool leggings = add(new Setting.Bool("Hide Leggings", false));
        public final Setting.Bool boots = add(new Setting.Bool("Hide Boots", false));
        public final Setting.Bool others = add(new Setting.Bool("Also Hide on Other Players", false));

        public HideArmor() {
            super("Hide Armor", "Makes chosen armor pieces invisible – on you only, or on every player.", Category.RENDER, false);
        }

        /** Whether the armor piece in {@code slot} should be hidden on {@code player}. */
        public boolean hides(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.EquipmentSlot slot) {
            if (!isEnabled()) return false;
            if (!others.on() && (mc.player == null || !player.getUUID().equals(mc.player.getUUID()))) return false;
            return switch (slot) {
                case HEAD -> helmet.on();
                case CHEST -> chestplate.on();
                case LEGS -> leggings.on();
                case FEET -> boots.on();
                default -> false;
            };
        }
    }

    public static final class OwnNametag extends Module {
        public OwnNametag() {
            super("Show Own Nametag", "See your own nametag in third person (F5).", Category.RENDER, false);
        }
    }

    public static final class NametagLogo extends Module {
        public NametagLogo() {
            super("Slime Nametags", "Shows the Slime logo next to players who use Slime Client.", Category.RENDER, true);
        }
    }

    public static final class SlimeMenu extends Module {
        public SlimeMenu() {
            super("Slime Main Menu", "Replaces the title screen with the animated Slime Client menu.", Category.RENDER, true);
        }
    }

    public static final class Freelook extends Module {
        public final Setting.Bool invert = add(new Setting.Bool("Invert Pitch", false));
        public final Setting.Bool frontView = add(new Setting.Bool("Front View", false));
        public float yaw, pitch;
        private boolean active;
        private CameraType previous = CameraType.FIRST_PERSON;

        public Freelook() {
            super("Freelook", "Hold Left Alt to look around your player without turning.", Category.PLAYER, true);
        }

        public boolean active() {
            return active;
        }

        @Override
        public void onTick() {
            boolean want = mc.player != null && mc.screen == null && SlimeClient.freelookKey.isDown();
            if (want && !active) {
                active = true;
                yaw = mc.player.getYRot();
                pitch = mc.player.getXRot();
                previous = mc.options.getCameraType();
                mc.options.setCameraType(frontView.on() ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
            } else if (!want && active) {
                stop();
            }
        }

        @Override
        public void onDisable() {
            if (active) stop();
        }

        private void stop() {
            active = false;
            mc.options.setCameraType(previous);
        }

        public void look(double dx, double dy) {
            yaw += (float) dx * 0.15f;
            pitch = Mth.clamp(pitch + (float) (invert.on() ? -dy : dy) * 0.15f, -90f, 90f);
        }
    }

    public static final class ToggleSprint extends Module {
        public ToggleSprint() {
            super("Toggle Sprint", "Always sprint while moving forward.", Category.PLAYER, false);
        }

        @Override
        public void onTick() {
            if (mc.player != null && mc.screen == null) mc.options.keySprint.setDown(true);
        }

        @Override
        public void onDisable() {
            mc.options.keySprint.setDown(false);
        }
    }
}

package net.slimeclient.module.impl;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
            return isEnabled() && mc.gui.screen() == null && SlimeClient.zoomKey.isDown();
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
        public final Setting.Number height = add(new Setting.Number("Lower By", 0.3, 0.0, 0.5, 0.05, ""));
        // 2.38: how see-through the fire on your screen is (Minecraft: 90 %)
        public final Setting.Number opacity = add(new Setting.Number("Opacity", 0.6, 0.1, 1, 0.05, ""));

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
        /** 2.20: the shape of the crosshair. */
        public final Setting.Choice shape = add(shapeChoice());
        public final Setting.Number size = add(new Setting.Number("Length", 4, 1, 12, 0.5, "px"));
        public final Setting.Number gap = add(new Setting.Number("Gap", 2, 0, 8, 0.5, "px"));
        public final Setting.Number thickness = add(new Setting.Number("Thickness", 1, 0.5, 3, 0.5, "px"));
        public final Setting.Bool dot = add(new Setting.Bool("Center Dot", false));
        public final Setting.Bool rounded = add(new Setting.Bool("Rounded Ends", false));
        public final Setting.Bool outline = add(new Setting.Bool("Outline", true));
        public final Setting.Color crossColor = add(new Setting.Color("Color", 0xFFFFFFFF, true));
        /** 2.20: a small elytra under the crosshair while you wear one (its durability below it). */
        public final Setting.Bool elytra = add(new Setting.Bool("Elytra Indicator", true));
        public final Setting.Bool elytraDurability = add(new Setting.Bool("Elytra Durability", true));
        public final Setting.Bool hitFeedback = add(new Setting.Bool("Hit Feedback", true));
        public final Setting.Choice hitStyle = add(new Setting.Choice("Hit Style", "Hit Marker", "Hit Marker", "Expand", "Color Flash"));
        public final Setting.Color hitColor = add(new Setting.Color("Hit Color", 0xFFFFFFFF, true));
        public final Setting.Number hitLength = add(new Setting.Number("Hit Length", 4, 1, 10, 0.5, "px"));
        public final Setting.Number hitGap = add(new Setting.Number("Hit Gap", 3, 0, 10, 0.5, "px"));
        public final Setting.Number hitThickness = add(new Setting.Number("Hit Thickness", 1, 0.5, 3, 0.5, "px"));
        public final Setting.Number hitTime = add(new Setting.Number("Hit Duration", 280, 80, 800, 20, "ms"));
        private net.minecraft.world.entity.LivingEntity target;
        private int targetHurt;
        private long targetUntil, hitAt;

        public Crosshair() {
            super("Custom Crosshair", "A clean, configurable crosshair.", Category.RENDER, false);
        }

        public int color() {
            return crossColor.argb();
        }

        /** You swung at something. It counts as a hit once it really takes the damage, not on a miss or a blocked swing. */
        public void attacked(net.minecraft.world.entity.Entity entity) {
            if (!(entity instanceof net.minecraft.world.entity.LivingEntity living)) return;
            target = living;
            targetHurt = living.hurtTime;
            targetUntil = System.currentTimeMillis() + 600;
        }

        private void watchTarget() {
            if (target == null) return;
            if (target.hurtTime > targetHurt) {
                hitAt = System.currentTimeMillis();
                target = null;
            } else if (System.currentTimeMillis() > targetUntil) {
                target = null;
            } else {
                targetHurt = target.hurtTime;
            }
        }

        /** 1 right after a hit, fading to 0. */
        private float hitAmount() {
            if (!hitFeedback.on()) return 0;
            return Math.max(0, 1 - (System.currentTimeMillis() - hitAt) / hitTime.f());
        }

        /** Four short strokes going out diagonally from the crosshair. */
        private void hitMarker(GuiGraphicsExtractor ctx, float cx, float cy, float hit) {
            float t = hitThickness.f(), from = hitGap.f() + (1 - hit) * 1.5f, to = from + hitLength.f();
            for (int pass = outline.on() ? 0 : 1; pass < 2; pass++) {
                float o = pass == 0 ? 0.5f : 0;
                int c = Render2D.alpha(pass == 0 ? 0xC0000000 : hitColor.argb(), hit);
                for (float d = from; d < to; d += t / 2)
                    for (int corner = 0; corner < 4; corner++) {
                        float sx = corner % 2 == 0 ? -1 : 1, sy = corner < 2 ? -1 : 1;
                        Render2D.roundRect(ctx, cx + sx * d - t / 2 - o, cy + sy * d - t / 2 - o, t + 2 * o, t + 2 * o, 0, c);
                    }
            }
        }

        private static Setting.Choice shapeChoice() {
            Setting.Choice c = new Setting.Choice("Shape", "Cross", "Cross", "T-Shape", "X", "Circle", "Square", "Dot", "Circle + Cross", "Brackets");
            c.rows = 2;
            return c;
        }

        public void draw(GuiGraphicsExtractor ctx) {
            watchTarget();
            float cx = ctx.guiWidth() / 2f, cy = ctx.guiHeight() / 2f;
            drawAt(ctx, cx, cy);
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (elytra.on() && mc.player != null) {
                var chest = mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
                if (chest.has(net.minecraft.core.component.DataComponents.GLIDER)) drawElytra(ctx, cx, cy, chest, mc.player.isFallFlying());
            }
        }

        /** How far the crosshair reaches from its centre, so the elytra sits just below it. */
        private float extent() {
            float l = size.f(), g = gap.f(), t = thickness.f();
            return switch (shape.get()) {
                case "Dot" -> Math.max(1.5f, t);
                case "Circle", "Square", "Brackets" -> g + l / 2 + t;
                case "X" -> (g + l) * 0.75f;
                default -> g + l;
            };
        }

        /** The elytra icon under the crosshair: brighter while you glide, a thin durability bar below it. */
        private void drawElytra(GuiGraphicsExtractor ctx, float cx, float cy, net.minecraft.world.item.ItemStack stack, boolean flying) {
            float top = cy + extent() + 5, s = 0.62f;
            var m = ctx.pose();
            if (flying) Render2D.glow(ctx, cx - 4, top + 1, 8, 8, 4, Render2D.alpha(Render2D.ACCENT, 0.55f), 4);
            m.pushMatrix();
            m.translate(cx - 8 * s, top);
            m.scale(s, s);
            ctx.item(stack, 0, 0);
            m.popMatrix();
            if (elytraDurability.on() && stack.isDamageableItem()) {
                float left = 1 - stack.getDamageValue() / (float) stack.getMaxDamage(), w = 12, y = top + 16 * s + 1.5f;
                int col = left > 0.5f ? Render2D.lerpColor(0xFFFFD84D, 0xFF7CFF6B, (left - 0.5f) * 2) : Render2D.lerpColor(0xFFFF4D4D, 0xFFFFD84D, left * 2);
                Render2D.roundRect(ctx, cx - w / 2 - 0.5f, y - 0.5f, w + 1, 2.5f, 1, 0xB0000000);
                Render2D.roundRect(ctx, cx - w / 2, y, Math.max(1, w * left), 1.5f, 0.75f, col);
            }
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** Crosshair over a little scene, drawn 2x so every pixel setting is visible. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            PreviewScene.block(ctx, x + w / 2, y + h * 0.62f, 26, alpha);
            if (System.currentTimeMillis() - hitAt > 1400) hitAt = System.currentTimeMillis();
            var m = ctx.pose();
            m.pushMatrix();
            m.translate(x + w / 2, y + h / 2);
            m.scale(2, 2);
            drawAt(ctx, 0, 0);
            if (elytra.on()) {
                var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ELYTRA);
                stack.setDamageValue(stack.getMaxDamage() / 3);
                drawElytra(ctx, 0, 0, stack, false);
            }
            m.popMatrix();
        }

        public void drawAt(GuiGraphicsExtractor ctx, float cx, float cy) {
            float hit = hitAmount(), t = thickness.f(), l = size.f(), g = gap.f();
            if (hitStyle.is("Expand")) g += hit * hitGap.f();
            int col = hitStyle.is("Color Flash") ? Render2D.lerpColor(color(), hitColor.argb(), hit) : color();
            String sh = shape.get();
            for (int pass = outline.on() ? 0 : 1; pass < 2; pass++) {
                float o = pass == 0 ? 0.5f : 0;
                int c = pass == 0 ? 0xC0000000 : col;
                float r = rounded.on() ? t / 2 + o : 0;
                switch (sh) {
                    case "X" -> diagonal(ctx, cx, cy, g, l, t, o, c);
                    case "Circle" -> ring(ctx, cx, cy, g + l / 2, t, o, c);
                    case "Square" -> {
                        float R = g + l / 2;
                        Render2D.roundOutline(ctx, cx - R - t / 2 - o, cy - R - t / 2 - o, 2 * R + t + 2 * o, 2 * R + t + 2 * o, rounded.on() ? R / 2 : 0, t + 2 * o, c);
                    }
                    case "Dot" -> {
                        float d = Math.max(2, t * 2) + 2 * o;
                        Render2D.roundRect(ctx, cx - d / 2, cy - d / 2, d, d, rounded.on() ? d / 2 : 0, c);
                    }
                    case "Brackets" -> brackets(ctx, cx, cy, g + l / 2, l, t, o, r, c);
                    default -> { // Cross, T-Shape, Circle + Cross
                        if (!sh.equals("T-Shape")) Render2D.roundRect(ctx, cx - t / 2 - o, cy - g - l - o, t + 2 * o, l + 2 * o, r, c);
                        Render2D.roundRect(ctx, cx - t / 2 - o, cy + g - o, t + 2 * o, l + 2 * o, r, c);
                        Render2D.roundRect(ctx, cx - g - l - o, cy - t / 2 - o, l + 2 * o, t + 2 * o, r, c);
                        Render2D.roundRect(ctx, cx + g - o, cy - t / 2 - o, l + 2 * o, t + 2 * o, r, c);
                        if (sh.equals("Circle + Cross")) ring(ctx, cx, cy, g + l + t + 1.5f, Math.max(0.5f, t * 0.75f), o, c);
                    }
                }
                if (dot.on() && !sh.equals("Dot")) Render2D.roundRect(ctx, cx - t / 2 - o, cy - t / 2 - o, t + 2 * o, t + 2 * o, rounded.on() ? t / 2 + o : 0, c);
            }
            if (hit > 0 && hitStyle.is("Hit Marker")) hitMarker(ctx, cx, cy, hit);
        }

        /** A smooth circle line of radius {@code R} (to the middle of the line). */
        private static void ring(GuiGraphicsExtractor ctx, float cx, float cy, float R, float t, float o, int c) {
            float outer = R + t / 2 + o;
            Render2D.roundOutline(ctx, cx - outer, cy - outer, outer * 2, outer * 2, outer, t + 2 * o, c);
        }

        /** Four strokes going out diagonally, like an X with a gap in the middle. */
        private static void diagonal(GuiGraphicsExtractor ctx, float cx, float cy, float g, float l, float t, float o, int c) {
            float k = 0.7071f, from = g * k, to = (g + l) * k, step = Math.max(0.25f, t / 3);
            for (float d = from; d <= to; d += step)
                for (int corner = 0; corner < 4; corner++) {
                    float sx = corner % 2 == 0 ? -1 : 1, sy = corner < 2 ? -1 : 1;
                    Render2D.roundRect(ctx, cx + sx * d - t / 2 - o, cy + sy * d - t / 2 - o, t + 2 * o, t + 2 * o, 0, c);
                }
        }

        /** Four corners of a square around the centre: [ ]. */
        private static void brackets(GuiGraphicsExtractor ctx, float cx, float cy, float R, float l, float t, float o, float r, int c) {
            float arm = Math.max(t * 2, l * 0.6f);
            for (int corner = 0; corner < 4; corner++) {
                float sx = corner % 2 == 0 ? -1 : 1, sy = corner < 2 ? -1 : 1;
                float x = cx + sx * R, y = cy + sy * R;
                // horizontal arm towards the middle, vertical arm towards the middle
                float hx = sx < 0 ? x - t / 2 : x - arm + t / 2, vy = sy < 0 ? y - t / 2 : y - arm + t / 2;
                Render2D.roundRect(ctx, hx - o, y - t / 2 - o, arm + 2 * o, t + 2 * o, r, c);
                Render2D.roundRect(ctx, x - t / 2 - o, vy - o, t + 2 * o, arm + 2 * o, r, c);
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
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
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
        public final Setting.Color outlineColor = add(new Setting.Color("Color", 0xCC7CFF6B, true));
        // 2.38: the whole outline seen through the blocks in front of it, and the block filled with a colour
        public final Setting.Bool throughWalls = add(new Setting.Bool("Through Walls", false));
        public final Setting.Bool fill = add(new Setting.Bool("Fill", false));
        public final Setting.Color fillColor = add(new Setting.Color("Fill Color", 0x307CFF6B, true));
        // 2.38: the outline slides over when you look from one block to the next
        public final Setting.Bool animated = add(new Setting.Bool("Animated", false));

        public BlockOutline() {
            super("Block Outline", "Colors the outline of the block you are looking at.", Category.RENDER, false);
        }

        public float[] rgba() {
            return outlineColor.rgba();
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** A block with the outline drawn in the chosen colour and opacity. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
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
        /** 2.28: [TAG] of a player's clan in front of their name (each player can also hide their own in the launcher). */
        public final Setting.Bool clanTags = add(new Setting.Bool("Clan Tags", true));

        public NametagLogo() {
            super("Slime Nametags", "Shows the Slime logo and clan tags next to players who use Slime Client.", Category.RENDER, true);
        }
    }

    public static final class SlimeMenu extends Module {
        // 2.37: more backgrounds (Interactive ones and your own photo with Slime+), darkness, cubes, button layout –
        // all also set in the Customize screen on the title screen
        public final Setting.Choice background = add(new Setting.Choice("Background", "Panorama", ids()));
        public final Setting.Number darkness = add(new Setting.Number("Darkness", 55, 0, 90, 5, "%"));
        public final Setting.Bool particles = add(new Setting.Bool("Floating Cubes", true));
        public final Setting.Choice layout = add(new Setting.Choice("Buttons", "Center", "Center", "Left"));

        public SlimeMenu() {
            super("Slime Main Menu", "Replaces the title screen with the animated Slime Client menu. Pick its background – Interactive ones that move to your music and your own photo come with Slime+.", Category.RENDER, true);
        }

        private static String[] ids() {
            var all = net.slimeclient.gui.MenuBackgrounds.ALL;
            String[] r = new String[all.length];
            for (int i = 0; i < all.length; i++) r[i] = all[i].id();
            return r;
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
            boolean want = mc.player != null && mc.gui.screen() == null && SlimeClient.freelookKey.isDown();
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
            pitch = net.slimeclient.util.MathCompat.clamp(pitch + (float) (invert.on() ? -dy : dy) * 0.15f, -90f, 90f);
        }
    }

    /** 2.38: the animal you ride is see-through in first person, so it does not cover the view. */
    public static final class MountOpacity extends Module {
        public final Setting.Number opacity = add(new Setting.Number("Opacity", 0.3, 0.05, 1, 0.05, ""));
        public final Setting.Bool thirdPerson = add(new Setting.Bool("Also in Third Person", false));

        public MountOpacity() {
            super("Mount Opacity", "Makes the horse, pig or camel you ride see-through, so you can see past it.", Category.RENDER, false);
        }

        /** Whether the entity with this render id is your mount and should be see-through now. */
        public boolean applies(int id) {
            if (!isEnabled() || mc.player == null || mc.player.getVehicle() == null || mc.player.getVehicle().getId() != id) return false;
            return thirdPerson.on() || mc.options.getCameraType().isFirstPerson();
        }
    }

    /** 2.38: grass blocks green on every side (a small built-in pack), like in Bedrock's "fancy" look. */
    public static final class BetterGrass extends Module {
        public BetterGrass() {
            super("Better Grass", "Grass blocks are green on their sides too, so hills look smooth and full.", Category.RENDER, false);
        }

        @Override
        public void onEnable() {
            net.slimeclient.render.BetterGrassPack.apply(true);
        }

        @Override
        public void onDisable() {
            net.slimeclient.render.BetterGrassPack.apply(false);
        }
    }

    public static final class ToggleSprint extends Module {
        public ToggleSprint() {
            super("Toggle Sprint", "Always sprint while moving forward.", Category.PLAYER, false);
        }

        @Override
        public void onTick() {
            if (mc.player != null && mc.gui.screen() == null) mc.options.keySprint.setDown(true);
        }

        @Override
        public void onDisable() {
            mc.options.keySprint.setDown(false);
        }
    }
}

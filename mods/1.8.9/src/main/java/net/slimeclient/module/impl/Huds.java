package net.slimeclient.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Setting;
import net.slimeclient.util.ClickTracker;
import net.slimeclient.util.Draw;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/** The HUD modules for 1.8.9. */
public final class Huds {
    private Huds() {}

    public static final class Fps extends HudModule {
        public Fps() {
            super("FPS", "Frames per second.", true, 0.05f, 0.03f);
        }

        private String text() {
            return MinecraftClient.getCurrentFps() + " FPS";
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Cps extends HudModule {
        public Cps() {
            super("CPS", "Clicks per second, left | right.", true, 0.05f, 0.08f);
        }

        private String text() {
            return ClickTracker.left() + " | " + ClickTracker.right() + " CPS";
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Keystrokes extends HudModule {
        public final Setting.Bool mouse = add(new Setting.Bool("Mouse Buttons", true));
        public final Setting.Color pressed = add(new Setting.Color("Pressed Color", 0xFF7CFF6B));
        private final float[] glow = new float[6];

        public Keystrokes() {
            super("Keystrokes", "Shows W A S D and the mouse buttons as you press them.", true, 0.07f, 0.62f);
        }

        @Override
        public float width() {
            return 3 * 20 + 4;
        }

        @Override
        public float height() {
            return mouse.on() ? 2 * 22 + 18 : 2 * 22;
        }

        private void key(int i, String label, boolean down, float x, float y, float w, float h) {
            glow[i] += ((down ? 1 : 0) - glow[i]) * 0.35f;
            int bg = Draw.lerp(background.on() ? 0x9A0C100E : 0x00000000, Draw.alpha(pressed.argb(), 0.85f), glow[i]);
            Draw.round(x, y, w, h, 3, bg);
            Draw.centered(label, x + w / 2f, y + h / 2f - 4, Draw.lerp(color.argb(), 0xFF0C100E, glow[i]), 1, false);
        }

        @Override
        public void draw(boolean editing) {
            net.minecraft.client.option.GameOptions o = mc.options;
            key(0, "W", o.forwardKey.isPressed(), 22, 0, 20, 20);
            key(1, "A", o.leftKey.isPressed(), 0, 22, 20, 20);
            key(2, "S", o.backKey.isPressed(), 22, 22, 20, 20);
            key(3, "D", o.rightKey.isPressed(), 44, 22, 20, 20);
            if (mouse.on()) {
                key(4, "LMB", org.lwjgl.input.Mouse.isButtonDown(0), 0, 44, 31, 16);
                key(5, "RMB", org.lwjgl.input.Mouse.isButtonDown(1), 33, 44, 31, 16);
            }
        }
    }

    public static final class Ping extends HudModule {
        public Ping() {
            super("Ping", "Your connection's latency to the server.", false, 0.05f, 0.13f);
        }

        private String text() {
            if (mc.player == null || mc.getNetworkHandler() == null) return "0 ms";
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            return (e == null ? 0 : e.getLatency()) + " ms";
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Coordinates extends HudModule {
        public Coordinates() {
            super("Coordinates", "Your position in the world.", true, 0.07f, 0.18f);
        }

        private String text() {
            if (mc.player == null) return "XYZ 0, 64, 0";
            return String.format(java.util.Locale.ROOT, "XYZ %.0f, %.0f, %.0f", Math.floor(mc.player.x), Math.floor(mc.player.y), Math.floor(mc.player.z));
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Clock extends HudModule {
        public final Setting.Bool seconds = add(new Setting.Bool("Seconds", false));

        public Clock() {
            super("Clock", "The time of day on your computer.", false, 0.95f, 0.03f);
        }

        private String text() {
            return new SimpleDateFormat(seconds.on() ? "HH:mm:ss" : "HH:mm").format(new Date());
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class ArmorStatus extends HudModule {
        public final Setting.Bool durability = add(new Setting.Bool("Durability", true));

        public ArmorStatus() {
            super("Armor Status", "Your armor and held item with their durability.", true, 0.93f, 0.55f);
        }

        private List<ItemStack> items() {
            List<ItemStack> out = new ArrayList<ItemStack>();
            if (mc.player == null) return out;
            for (int i = 3; i >= 0; i--) if (mc.player.inventory.armor[i] != null) out.add(mc.player.inventory.armor[i]);
            if (mc.player.getStackInHand() != null) out.add(mc.player.getStackInHand());
            return out;
        }

        @Override
        public float width() {
            return durability.on() ? 50 : 22;
        }

        @Override
        public float height() {
            return Math.max(1, items().size()) * 18 + 4;
        }

        @Override
        public void draw(boolean editing) {
            List<ItemStack> list = items();
            if (list.isEmpty() && !editing) return;
            panel(width(), height());
            int y = 2;
            for (ItemStack s : list) {
                DiffuseLighting.enable();
                mc.getItemRenderer().renderInGuiWithOverrides(s, 3, y + 1);
                DiffuseLighting.disable();
                if (durability.on() && s.isDamageable()) {
                    int left = s.getMaxDamage() - s.getDamage();
                    float f = left / (float) Math.max(1, s.getMaxDamage());
                    int c = f > 0.5f ? 0xFF8CFF7A : f > 0.2f ? 0xFFFFD34D : 0xFFFF5A5A;
                    Draw.text(String.valueOf(left), 22, y + 5, c, 1, true);
                }
                y += 18;
            }
            if (list.isEmpty() && editing) Draw.text("Armor", 4, 5, color.argb(), 1, true);
        }
    }

    public static final class Potions extends HudModule {
        public Potions() {
            super("Potion Effects", "Your active effects and how long they last.", true, 0.93f, 0.3f);
        }

        private Collection<StatusEffectInstance> effects() {
            return mc.player == null ? new ArrayList<StatusEffectInstance>() : mc.player.getStatusEffectInstances();
        }

        @Override
        public float width() {
            float w = 70;
            for (StatusEffectInstance e : effects()) w = Math.max(w, Draw.width(name(e)) + 12);
            return w;
        }

        @Override
        public float height() {
            return Math.max(1, effects().size()) * 22 + 2;
        }

        private static String name(StatusEffectInstance e) {
            String n = I18n.translate(e.getTranslationKey());
            if (e.getAmplifier() > 0) n += " " + (e.getAmplifier() + 1);
            return n;
        }

        private static String time(StatusEffectInstance e) {
            int s = e.getDuration() / 20;
            return s > 3600 ? "**:**" : String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
        }

        @Override
        public void draw(boolean editing) {
            Collection<StatusEffectInstance> list = effects();
            if (list.isEmpty() && !editing) return;
            panel(width(), height());
            int y = 2;
            for (StatusEffectInstance e : list) {
                StatusEffect effect = StatusEffect.STATUS_EFFECTS[e.getEffectId()];
                int c = effect == null ? color.argb() : 0xFF000000 | effect.getColor();
                Draw.rect(3, y + 2, 2, 16, c);
                Draw.text(name(e), 8, y + 2, color.argb(), 1, true);
                Draw.text(time(e), 8, y + 11, 0xFF9AA59D, 1, true);
                y += 22;
            }
            if (list.isEmpty() && editing) Draw.text("Speed II  1:30", 8, 7, color.argb(), 1, true);
        }
    }

    public static final class Direction extends HudModule {
        public Direction() {
            super("Direction", "Which way you are facing.", false, 0.5f, 0.03f);
        }

        private String text() {
            if (mc.player == null) return "N";
            float yaw = ((mc.player.yaw % 360) + 360) % 360;
            String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
            return dirs[Math.round(yaw / 45f) % 8] + "  " + Math.round(yaw) + "°";
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Speed extends HudModule {
        public Speed() {
            super("Speed", "How fast you move, in blocks per second.", false, 0.95f, 0.08f);
        }

        private String text() {
            if (mc.player == null) return "0.00 b/s";
            double dx = mc.player.x - mc.player.prevX, dz = mc.player.z - mc.player.prevZ;
            return String.format(java.util.Locale.ROOT, "%.2f b/s", Math.sqrt(dx * dx + dz * dz) * 20);
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Memory extends HudModule {
        public Memory() {
            super("Memory", "How much RAM the game is using.", false, 0.95f, 0.13f);
        }

        private String text() {
            Runtime r = Runtime.getRuntime();
            long used = (r.totalMemory() - r.freeMemory()) / 1048576, max = r.maxMemory() / 1048576;
            return "RAM " + (used * 100 / Math.max(1, max)) + "% (" + used + " / " + max + " MB)";
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class ServerAddress extends HudModule {
        public ServerAddress() {
            super("Server Address", "The server you are playing on.", false, 0.5f, 0.08f);
        }

        private String text() {
            if (mc.isInSingleplayer() || mc.getCurrentServerEntry() == null) return "Singleplayer";
            return mc.getCurrentServerEntry().address;
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Reach extends HudModule {
        public float last;
        private long at;

        public Reach() {
            super("Reach Display", "How far away your last hit landed.", false, 0.5f, 0.6f);
        }

        public void onAttack(net.minecraft.entity.Entity target) {
            if (mc.player == null) return;
            double dx = target.x - mc.player.x, dy = target.y + target.height / 2 - (mc.player.y + mc.player.getEyeHeight()), dz = target.z - mc.player.z;
            last = (float) Math.max(0, Math.sqrt(dx * dx + dy * dy + dz * dz) - target.width / 2);
            at = System.currentTimeMillis();
        }

        private String text() {
            return System.currentTimeMillis() - at > 3000 ? "0.00 blocks" : String.format(java.util.Locale.ROOT, "%.2f blocks", last);
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }

    public static final class Combo extends HudModule {
        private int combo;
        private long lastHit;
        private int lastHurt;

        public Combo() {
            super("Combo Counter", "How many hits in a row you landed without being hit back.", false, 0.5f, 0.65f);
        }

        public void onAttack(net.minecraft.entity.Entity target) {
            if (System.currentTimeMillis() - lastHit > 2500) combo = 0;
            combo++;
            lastHit = System.currentTimeMillis();
        }

        @Override
        public void onTick() {
            if (mc.player == null) return;
            if (mc.player.hurtTime > 0 && lastHurt == 0) combo = 0;
            lastHurt = mc.player.hurtTime;
            if (System.currentTimeMillis() - lastHit > 2500) combo = 0;
        }

        private String text() {
            return combo + " combo";
        }

        @Override
        public float width() {
            return lineWidth(text());
        }

        @Override
        public void draw(boolean editing) {
            line(text());
        }
    }
}

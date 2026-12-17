package net.slimeclient.module.impl;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.TextHudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Anim;
import net.slimeclient.util.ClickTracker;
import net.slimeclient.util.Render2D;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class HudModules {
    private HudModules() {}

    public static final class Fps extends TextHudModule {
        public Fps() {
            super("FPS", "Shows your current frames per second.", true, 0.005f, 0.01f);
        }

        @Override
        protected String[][] lines() {
            return new String[][]{{"FPS", String.valueOf(mc.getFps())}};
        }
    }

    public static final class Cps extends TextHudModule {
        public Cps() {
            super("CPS", "Shows your left and right clicks per second.", true, 0.005f, 0.085f);
        }

        @Override
        protected String[][] lines() {
            return new String[][]{{"CPS", ClickTracker.left() + " | " + ClickTracker.right()}};
        }
    }

    public static final class Ping extends TextHudModule {
        public Ping() {
            super("Ping", "Shows your latency to the server.", false, 0.005f, 0.16f);
        }

        @Override
        protected String[][] lines() {
            int ping = 0;
            if (mc.player != null && mc.getConnection() != null) {
                PlayerInfo e = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                if (e != null) ping = e.getLatency();
            }
            return new String[][]{{"Ping", ping + " ms"}};
        }
    }

    public static final class Coordinates extends TextHudModule {
        public Coordinates() {
            super("Coordinates", "Shows your position and the direction you are facing.", false, 0.005f, 0.235f);
        }

        @Override
        protected String[][] lines() {
            if (mc.player == null) return new String[][]{{"XYZ", "0, 64, 0"}, {"Facing", "North"}};
            if (net.slimeclient.module.ModuleManager.STREAMER != null && net.slimeclient.module.ModuleManager.STREAMER.hideCoords()) {
                return new String[][]{{"XYZ", "Hidden"}, {"Facing", "—"}};
            }
            var p = mc.player.blockPosition();
            String dir = mc.player.getDirection().getSerializedName();
            dir = Character.toUpperCase(dir.charAt(0)) + dir.substring(1);
            return new String[][]{{"XYZ", p.getX() + ", " + p.getY() + ", " + p.getZ()}, {"Facing", dir}};
        }
    }

    public static final class Clock extends TextHudModule {
        private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

        public Clock() {
            super("Clock", "Shows your local time.", false, 0.005f, 0.36f);
        }

        @Override
        protected String[][] lines() {
            return new String[][]{{"Time", LocalTime.now().format(FMT)}};
        }
    }

    /**
     * Effect list with icons. Rows are sorted by remaining time, the box keeps a stable width while
     * timers count down, effects blink during their last 10 seconds, and the preview row only shows
     * up inside the HUD editor.
     */
    public static final class PotionEffects extends HudModule {
        private static final String[] ROMAN = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};
        private static final float ROW = 22, PAD = 3;
        public final Setting.Bool hideVanilla = add(new Setting.Bool("Hide Vanilla Icons", true));
        private float stableWidth;

        private record Row(Identifier sprite, String name, String time, int color, float alpha) {}

        public PotionEffects() {
            super("Potion Effects", "Lists your active effects with icons and remaining time.", false, 0.995f, 0.36f);
        }

        private List<Row> rows(boolean editing) {
            List<Row> out = new ArrayList<>();
            if (mc.player != null && mc.level != null) {
                float tickRate = mc.level.tickRateManager().tickrate();
                List<MobEffectInstance> list = new ArrayList<>(mc.player.getActiveEffects());
                list.removeIf(e -> !e.showIcon());
                list.sort(Comparator.comparingInt((MobEffectInstance e) -> e.isInfiniteDuration() ? Integer.MAX_VALUE : e.getDuration()).reversed());
                for (MobEffectInstance e : list) {
                    int amp = e.getAmplifier();
                    String name = e.getEffect().value().getDisplayName().getString() + (amp < ROMAN.length ? ROMAN[amp] : " " + (amp + 1));
                    float a = 1;
                    if (!e.isInfiniteDuration() && e.getDuration() < 200) a = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.cos(e.getDuration() * 0.35));
                    int col = switch (e.getEffect().value().getCategory()) {
                        case BENEFICIAL -> 0xFF8CFF7A;
                        case HARMFUL -> 0xFFFF6B6B;
                        default -> 0xFFB8C2BC;
                    };
                    out.add(new Row(net.minecraft.client.gui.Hud.getMobEffectSprite(e.getEffect()), name,
                            MobEffectUtil.formatDuration(e, 1.0f, tickRate).getString(), col, a));
                }
            }
            if (out.isEmpty() && editing) {
                out.add(new Row(net.minecraft.client.gui.Hud.getMobEffectSprite(MobEffects.SPEED), "Speed II", "1:30", 0xFF8CFF7A, 1));
                out.add(new Row(net.minecraft.client.gui.Hud.getMobEffectSprite(MobEffects.STRENGTH), "Strength", "0:45", 0xFF8CFF7A, 1));
            }
            return out;
        }

        private boolean editing() {
            // the HUD editor and the settings preview show sample effects when none are active
            return mc.gui.screen() instanceof net.slimeclient.gui.HudEditorScreen || mc.gui.screen() instanceof net.slimeclient.gui.ClickGuiScreen;
        }

        @Override
        public float width() {
            float w = 0;
            for (Row r : rows(editing())) w = Math.max(w, Math.max(Render2D.width(r.name()), Render2D.width(r.time())));
            w += 18 + 5 + PAD * 2 + 4;
            // Grow immediately, shrink slowly – stops the box from jittering every second.
            stableWidth = w > stableWidth ? w : stableWidth + (w - stableWidth) * 0.05f;
            return Math.max(60, stableWidth);
        }

        @Override
        public float height() {
            int n = rows(editing()).size();
            return n == 0 ? 0 : n * ROW + PAD * 2 - 2;
        }

        @Override
        public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
            if (rows(editing).isEmpty()) return;
            super.render(ctx, sw, sh, editing);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            List<Row> rows = rows(editing);
            panel(ctx, width(), height());
            float y = PAD;
            for (Row r : rows) {
                ctx.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, r.sprite(), (int) PAD + 1, (int) y + 1, 18, 18, ARGB.white(r.alpha()));
                float tx = PAD + 18 + 5;
                Render2D.text(ctx, r.name(), tx, y + 2, Render2D.textAlpha(chroma.on() ? valueColor(y / 100f) : r.color(), r.alpha()), 1, true);
                Render2D.text(ctx, r.time(), tx, y + 11.5f, Render2D.textAlpha(0xFFB8C2BC, r.alpha()), 1, true);
                y += ROW;
            }
        }
    }

    // ------------------------------------------------------------------ new HUD elements

    public static final class Direction extends HudModule {
        private static final String[] LABELS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

        public Direction() {
            super("Direction", "A compass strip showing where you are heading.", false, 0.354f, 0.01f);
        }

        @Override
        public float width() {
            return 140;
        }

        @Override
        public float height() {
            return 20;
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            float w = width(), h = height();
            panel(ctx, w, h);
            float yaw = mc.player == null ? 180 : Mth.wrapDegrees(mc.player.getYRot());
            // the scissor box is transformed by the current pose, so local coordinates are enough
            ctx.enableScissor(2, 0, (int) (w - 2), (int) h);
            float pxPerDeg = 1.4f;
            for (int deg = -180; deg <= 540; deg += 15) {
                float dx = Mth.wrapDegrees(deg - yaw) * pxPerDeg;
                float x = w / 2 + dx;
                if (x < -10 || x > w + 10) continue;
                if (deg % 45 == 0) {
                    String l = LABELS[Math.floorMod(deg / 45, 8)];
                    boolean cardinal = l.length() == 1;
                    Render2D.centeredText(ctx, l, x, 4, cardinal ? (l.equals("N") ? 0xFFFF6B6B : valueColor(0)) : Render2D.SUBTEXT, cardinal ? 1 : 0.75f, true);
                } else {
                    Render2D.roundRect(ctx, x - 0.5f, 7, 1, 5, 0.5f, 0x80FFFFFF);
                }
            }
            ctx.disableScissor();
            Render2D.roundRect(ctx, w / 2 - 0.75f, h - 5, 1.5f, 4, 0.75f, labelColor());
            String deg = Math.floorMod(Math.round(yaw + 180), 360) + "°";
            Render2D.centeredText(ctx, deg, w / 2, h + 2, Render2D.SUBTEXT, 0.7f, true);
        }
    }

    public static final class Speed extends TextHudModule {
        private double bps;

        public Speed() {
            super("Speed", "Shows how fast you are moving in blocks per second.", false, 0.995f, 0.02f);
        }

        @Override
        public void onTick() {
            if (mc.player == null) return;
            double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
            bps += (Math.sqrt(dx * dx + dz * dz) * 20 - bps) * 0.35;
        }

        @Override
        protected String[][] lines() {
            return new String[][]{{"Speed", String.format(Locale.ROOT, "%.2f b/s", bps)}};
        }
    }

    public static final class Memory extends TextHudModule {
        public Memory() {
            super("Memory", "Shows how much RAM Minecraft is using.", false, 0.995f, 0.085f);
        }

        @Override
        protected String[][] lines() {
            Runtime rt = Runtime.getRuntime();
            long used = (rt.totalMemory() - rt.freeMemory()) >> 20, max = rt.maxMemory() >> 20;
            return new String[][]{{"RAM", (used * 100 / Math.max(1, max)) + "% (" + used + " / " + max + " MB)"}};
        }
    }

    public static final class ServerAddress extends TextHudModule {
        public ServerAddress() {
            super("Server Address", "Shows the server you are playing on.", false, 0.995f, 0.15f);
        }

        @Override
        protected String[][] lines() {
            ServerData s = mc.getCurrentServer();
            String v = s != null ? s.ip : mc.isLocalServer() ? "Singleplayer" : "Not connected";
            if (s != null && net.slimeclient.module.ModuleManager.STREAMER != null && net.slimeclient.module.ModuleManager.STREAMER.hideAddress()) v = "Hidden";
            return new String[][]{{"Server", v}};
        }
    }

    public static final class ReachDisplay extends TextHudModule {
        private double last = -1;
        private long at;

        public ReachDisplay() {
            super("Reach Display", "Shows the distance of your last hit.", false, 0.995f, 0.215f);
        }

        public void onAttack(Entity target) {
            if (mc.player == null) return;
            if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
                last = hit.getLocation().distanceTo(mc.player.getEyePosition());
            } else {
                last = Math.sqrt(target.getBoundingBox().distanceToSqr(mc.player.getEyePosition()));
            }
            at = System.currentTimeMillis();
        }

        @Override
        protected String[][] lines() {
            boolean fresh = last >= 0 && System.currentTimeMillis() - at < 5000;
            return new String[][]{{"Reach", fresh ? String.format(Locale.ROOT, "%.2f blocks", last) : "—"}};
        }
    }

    public static final class ComboCounter extends TextHudModule {
        private int combo;
        private long lastHit;
        private Entity lastTarget;
        private int prevHurt;

        public ComboCounter() {
            super("Combo Counter", "Counts hits in a row without getting hit back.", false, 0.995f, 0.28f);
        }

        public void onAttack(Entity target) {
            long now = System.currentTimeMillis();
            combo = (target == lastTarget && now - lastHit < 2500) ? combo + 1 : 1;
            lastTarget = target;
            lastHit = now;
        }

        @Override
        public void onTick() {
            if (mc.player == null) return;
            int hurt = mc.player.hurtTime;
            if (hurt > prevHurt) combo = 0;
            prevHurt = hurt;
            if (System.currentTimeMillis() - lastHit > 2500) combo = 0;
        }

        @Override
        protected String[][] lines() {
            return new String[][]{{"Combo", combo == 0 ? "No combo" : combo + (combo == 1 ? " hit" : " hits")}};
        }
    }

    public static final class Keystrokes extends HudModule {
        private static final float K = 22, G = 2;
        private final Anim[] anims = new Anim[7];

        public Keystrokes() {
            super("Keystrokes", "Shows WASD, mouse buttons and space as you press them.", true, 0.005f, 0.66f);
            for (int i = 0; i < anims.length; i++) anims[i] = new Anim(0, 22);
        }

        @Override
        public float width() {
            return K * 3 + G * 2;
        }

        @Override
        public float height() {
            return K * 2 + G + G + 18 + G + 10;
        }

        private void key(GuiGraphicsExtractor ctx, int i, KeyMapping bind, String label, float x, float y, float w, float h) {
            float p = anims[i].to(bind.isDown() ? 1 : 0);
            int bg = Render2D.lerpColor(background.on() ? 0x90101512 : 0x00101512, 0xE8000000 | (Render2D.ACCENT & 0xFFFFFF), p);
            Render2D.roundRect(ctx, x, y, w, h, 4, bg);
            int fg = Render2D.lerpColor(chroma.on() ? Render2D.chroma(x / 100f) : Render2D.TEXT, 0xFF0B1A0E, p);
            if (!label.isEmpty()) {
                Render2D.centeredText(ctx, label, x + w / 2, y + h / 2 - 3.5f, fg, 1, p < 0.5f);
            } else {
                Render2D.roundRect(ctx, x + w * 0.25f, y + h / 2 - 1, w * 0.5f, 2, 1, fg);
            }
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            var o = mc.options;
            float row2 = K + G, row3 = row2 + K + G, row4 = row3 + 18 + G;
            float half = (width() - G) / 2;
            key(ctx, 0, o.keyUp, "W", K + G, 0, K, K);
            key(ctx, 1, o.keyLeft, "A", 0, row2, K, K);
            key(ctx, 2, o.keyDown, "S", K + G, row2, K, K);
            key(ctx, 3, o.keyRight, "D", (K + G) * 2, row2, K, K);
            key(ctx, 4, o.keyAttack, "LMB", 0, row3, half, 18);
            key(ctx, 5, o.keyUse, "RMB", half + G, row3, half, 18);
            key(ctx, 6, o.keyJump, "", 0, row4, width(), 10);
        }
    }

    public static final class ArmorStatus extends HudModule {
        public ArmorStatus() {
            super("Armor Status", "Shows your armor and held item with durability.", false, 0.995f, 0.99f);
        }

        private List<ItemStack> items() {
            List<ItemStack> list = new ArrayList<>();
            if (mc.player == null) {
                list.add(new ItemStack(Items.DIAMOND_HELMET));
                list.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
                list.add(new ItemStack(Items.DIAMOND_LEGGINGS));
                list.add(new ItemStack(Items.DIAMOND_BOOTS));
                return list;
            }
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
                ItemStack st = mc.player.getItemBySlot(s);
                if (!st.isEmpty()) list.add(st);
            }
            return list;
        }

        @Override
        public float width() {
            return 60;
        }

        @Override
        public float height() {
            return Math.max(1, items().size()) * 18 + 4;
        }

        @Override
        public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
            if (!editing && items().isEmpty()) return; // nothing equipped: no empty box
            super.render(ctx, sw, sh, editing);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            List<ItemStack> list = items();
            if (list.isEmpty()) list = List.of(new ItemStack(Items.DIAMOND_CHESTPLATE));
            panel(ctx, width(), height());
            float y = 2;
            for (ItemStack st : list) {
                ctx.item(st, 3, (int) y + 1);
                String txt;
                int col;
                if (st.isDamageableItem()) {
                    int left = st.getMaxDamage() - st.getDamageValue();
                    float pct = left / (float) st.getMaxDamage();
                    txt = String.valueOf(left);
                    col = Render2D.lerpColor(0xFFFF5555, Render2D.ACCENT, pct);
                } else {
                    txt = String.valueOf(st.getCount());
                    col = valueColor(0);
                }
                Render2D.text(ctx, txt, 23, y + 5, col, 1, true);
                y += 18;
            }
        }
    }
}

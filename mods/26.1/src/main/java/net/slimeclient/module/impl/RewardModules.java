package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.TextHudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.net.Party;
import net.slimeclient.net.Rewards;
import net.slimeclient.util.ClipRecorder;
import net.slimeclient.util.Render2D;

/** The 2.18 modules: Shop Timer, Party HUD, Waypoints and Clips. The same code on every Minecraft version. */
public final class RewardModules {
    private RewardModules() {}

    /** How long until the Item Shop changes (and your Battle Pass level). */
    public static final class ShopTimer extends TextHudModule {
        public final Setting.Bool showPass = add(new Setting.Bool("Show Pass Level", true));

        public ShopTimer() {
            super("Shop Timer", "A countdown to the next Item Shop; when it changes you get a toast, and another one if an item from your wishlist is in it.", false, 0.01f, 0.56f);
        }

        @Override
        protected String[][] lines() {
            String t = Rewards.shopCountdown();
            String[] shop = {"Shop", t.isEmpty() ? "–" : t};
            if (!showPass.on()) return new String[][]{shop};
            return new String[][]{shop, {Rewards.apex ? "Apex" : "Pass", "Lv " + Rewards.level + (Rewards.claimLite + Rewards.claimApex > 0 ? " ★" : "")}};
        }
    }

    /** Your party on the HUD: members, where they are, and a warp waiting for you. */
    public static final class PartyHud extends HudModule {
        public PartyHud() {
            super("Party HUD", "Shows your party on screen: who is in it, where they play and when the leader warps everyone to a server.", true, 0.01f, 0.40f);
        }

        private boolean demo(boolean editing) {
            return editing && !Party.inParty;
        }

        @Override
        public float width() {
            float w = 90;
            for (Party.Member m : Party.members) w = Math.max(w, Render2D.width(m.name()) + 14 + Render2D.width(m.where()) * 0.7f);
            if (Party.offer != null) w = Math.max(w, Render2D.width("Warp: " + Party.offer.server()) * 0.8f + 12);
            return Math.min(w + 10, 220);
        }

        @Override
        public float height() {
            if (!Party.inParty) return 30;
            return 14 + Party.members.size() * 11 + (Party.offer != null ? 22 : 2);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            if (!Party.inParty && !editing) return;
            float w = width(), h = height();
            panel(ctx, w, h);
            Render2D.text(ctx, "Party", 6, 4, labelColor(), 1, true);
            if (demo(editing)) {
                Render2D.text(ctx, "Not in a party", 6, 16, Render2D.SUBTEXT, 0.8f, false);
                return;
            }
            float y = 15;
            for (Party.Member m : Party.members) {
                boolean on = !"Offline".equals(m.where());
                Render2D.roundRect(ctx, 6, y + 2.5f, 4, 4, 2, on ? 0xFF7CFF6B : 0xFF55605A);
                Render2D.text(ctx, (m.leader() ? "★ " : "") + m.name(), 13, y, valueColor(0), 0.85f, true);
                Render2D.text(ctx, m.where(), 13 + Render2D.width((m.leader() ? "★ " : "") + m.name()) * 0.85f + 5, y + 1, Render2D.SUBTEXT, 0.7f, false);
                y += 11;
            }
            if (Party.offer != null) {
                float pulse = 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 220.0);
                Render2D.roundRect(ctx, 4, y + 2, w - 8, 17, 4, Render2D.alpha(0xFF2FB24A, 0.35f + 0.25f * pulse));
                Render2D.text(ctx, "Warp: " + Party.offer.server(), 8, y + 4, 0xFFFFFFFF, 0.8f, true);
                Render2D.text(ctx, "Slime menu → Party → Join", 8, y + 12, 0xFFD8FFD0, 0.55f, false);
            }
        }
    }

    /** Waypoints on the HUD (the marks themselves are drawn by world.Waypoints). */
    public static final class Waypoints extends Module {
        public final Setting.Bool beams = add(new Setting.Bool("Beams", true));
        public final Setting.Bool distance = add(new Setting.Bool("Show Distance", true));
        public final Setting.Bool deathPoints = add(new Setting.Bool("Death Waypoint", true));
        public final Setting.Number maxDistance = add(new Setting.Number("Max Distance", 0, 0, 10000, 250, " m"));

        public Waypoints() {
            super("Waypoints", "Mark places with the Add Waypoint key (N), see them through walls with a beam and the distance, share them with a friend or your party (U opens the list). Your last death gets one too.", Category.RENDER, true);
        }
    }

    /** Clips: always keeps the last seconds; the Save Clip key (F8, change it in Controls) writes them to the clips folder. */
    public static final class Clips extends Module {
        public final Setting.Number seconds = add(new Setting.Number("Length", 20, 5, 60, 5, " s"));
        public final Setting.Choice quality = add(new Setting.Choice("Quality", "Normal", "Low", "Normal", "High"));
        public final Setting.Number fps = add(new Setting.Number("Frames per second", 30, 5, 100, 5, ""));
        public final Setting.Bool gameSound = add(new Setting.Bool("Game Sound", true));
        public final Setting.Bool voice = add(new Setting.Bool("Voice Chat Audio", true));

        public Clips() {
            super("Clips", "Records the last seconds in the background. Press the Save Clip key (default F8, change it in Options → Controls) and they are saved – watch and export them in the launcher's Clips page. Up to 100 FPS, with the game's sound (Windows 10 and newer) and – with Simple Voice Chat – the voice chat, your microphone included.", Category.PLAYER, false);
        }

        @Override
        public void onDisable() {
            ClipRecorder.clear();
        }
    }
}

package net.slimeclient.module.impl;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.TextHudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 2.28 HUD elements: Inventory HUD, Mob Health, Kill Feed, Session Timer and the Scoreboard. */
public final class InfoHud {
    private InfoHud() {}

    // ------------------------------------------------------------------ Inventory HUD
    public static final class InventoryHud extends HudModule {
        public final Setting.Bool hotbar = add(new Setting.Bool("Show Hotbar Too", false));

        public InventoryHud() {
            super("Inventory HUD", "Shows what is in your inventory on screen, without opening it.", false, 0.5f, 0.76f);
        }

        private int rows() {
            return hotbar.on() ? 4 : 3;
        }

        @Override
        public float width() {
            return 9 * 18 + 4;
        }

        @Override
        public float height() {
            return rows() * 18 + 4;
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            panel(ctx, width(), height());
            for (int row = 0; row < rows(); row++) {
                for (int col = 0; col < 9; col++) {
                    int slot = row < 3 ? 9 + row * 9 + col : col;
                    int x = 2 + col * 18, y = 2 + row * 18;
                    Render2D.roundRect(ctx, x + 0.5f, y + 0.5f, 17, 17, 2, 0x30FFFFFF);
                    ItemStack s = mc.player == null ? sample(slot) : mc.player.getInventory().getItem(slot);
                    if (s.isEmpty()) continue;
                    ctx.item(s, x + 1, y + 1);
                    ctx.itemDecorations(mc.font, s, x + 1, y + 1);
                }
            }
        }

        private static ItemStack sample(int slot) {
            return switch (slot % 7) {
                case 0 -> new ItemStack(Items.COBBLESTONE, 64);
                case 2 -> new ItemStack(Items.TORCH, 23);
                case 4 -> new ItemStack(Items.IRON_INGOT, 12);
                default -> ItemStack.EMPTY;
            };
        }
    }

    // ------------------------------------------------------------------ Mob Health
    /**
     * The health of the mob you look at. Only in singleplayer / your own LAN world and on servers the Slime team lists as
     * allowed – never anywhere else, so it can't get anybody banned on servers that forbid it.
     */
    public static final class MobHealth extends HudModule {
        public final Setting.Bool players = add(new Setting.Bool("Players Too", true));
        private LivingEntity target;
        private long seenAt;

        public MobHealth() {
            super("Mob Health", "Shows the health of the mob you look at. Works in singleplayer and on servers that allow it.", false, 0.5f, 0.06f);
        }

        /** May it show anything here? */
        public static boolean allowed() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.hasSingleplayerServer()) return true;
            var server = mc.getCurrentServer();
            if (server == null || server.ip == null) return false;
            String host = server.ip.toLowerCase(Locale.ROOT).replaceAll(":\\d+$", "").replaceAll("\\.$", "");
            for (String ok : net.slimeclient.net.SlimeNet.account.mobHealthServers) {
                if (host.equals(ok) || host.endsWith("." + ok)) return true;
            }
            return false;
        }

        @Override
        public void onTick() {
            if (mc.player == null || !allowed()) {
                target = null;
                return;
            }
            Entity e = mc.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
            if (e instanceof LivingEntity le && le.isAlive() && (players.on() || !(le instanceof Player))) {
                target = le;
                seenAt = System.currentTimeMillis();
            } else if (target != null && (System.currentTimeMillis() - seenAt > 1500 || !target.isAlive())) {
                target = null;
            }
        }

        @Override
        public float width() {
            return 130;
        }

        @Override
        public float height() {
            return 28;
        }

        @Override
        public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
            if (!editing && target == null) return;
            super.render(ctx, sw, sh, editing);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            String name = target != null ? target.getDisplayName().getString() : "Zombie";
            float hp = target != null ? target.getHealth() : 14, max = target != null ? target.getMaxHealth() : 20;
            float abs = target != null ? target.getAbsorptionAmount() : 0;
            float w = width();
            panel(ctx, w, height());
            Render2D.text(ctx, name, 6, 4, valueColor(0), 1, true);
            String v = String.format(Locale.ROOT, "%.1f / %.0f", hp, max) + (abs > 0 ? String.format(Locale.ROOT, " +%.0f", abs) : "");
            Render2D.text(ctx, v, w - 6 - Render2D.width(v) * 0.75f, 5, Render2D.SUBTEXT, 0.75f, true);
            float pct = Math.max(0, Math.min(1, hp / Math.max(1, max)));
            Render2D.roundRect(ctx, 6, 17, w - 12, 6, 3, 0x60000000);
            int col = Render2D.lerpColor(0xFFFF4D4D, 0xFF4DFF6A, pct);
            if (pct > 0) Render2D.roundRect(ctx, 6, 17, Math.max(6, (w - 12) * pct), 6, 3, col);
            if (abs > 0) Render2D.roundRect(ctx, 6, 17, Math.max(6, (w - 12) * Math.min(1, abs / Math.max(1, max))), 2, 1, 0xFFFFD84D);
            if (editing && !allowed()) Render2D.text(ctx, "Singleplayer & allowed servers only", 6, height() + 2, Render2D.SUBTEXT, 0.6f, true);
        }
    }

    // ------------------------------------------------------------------ Kill Feed
    public static final class KillFeed extends HudModule {
        private static final Pattern PLAIN = Pattern.compile("^(\\w{2,16}) was (?:slain|shot|killed|blown up|fireballed|pummeled|impaled|skewered|squashed|knocked into the void|doomed to fall|struck by lightning) by (\\w{2,16})");
        public final Setting.Number rows = add(new Setting.Number("Rows", 5, 1, 10, 1, ""));
        public final Setting.Number seconds = add(new Setting.Number("Show For", 8, 3, 30, 1, " s"));
        public final Setting.Bool deaths = add(new Setting.Bool("Deaths Without Killer", true));
        public final Setting.Color mine = add(new Setting.Color("My Kills Color", 0xFF7CFF6B));

        private record Kill(String killer, String victim, long at) {}

        private final List<Kill> feed = new ArrayList<>();
        /** Your kills since you joined, for the Session Timer. */
        public static int myKills;

        public KillFeed() {
            super("Kill Feed", "Shows who killed whom in a list in the corner, from the death messages.", false, 0.995f, 0.5f);
        }

        /** Every game message from the server (Hooks.GAME_MESSAGE). */
        public void onMessage(Component msg, boolean overlay) {
            if (overlay || msg == null) return;
            String killer = null, victim = null;
            if (msg.getContents() instanceof TranslatableContents t && t.getKey().startsWith("death.")) {
                Object[] args = t.getArgs();
                if (args.length > 0) victim = text(args[0]);
                if (args.length > 1) killer = text(args[1]);
            } else {
                Matcher m = PLAIN.matcher(msg.getString());
                if (m.find()) {
                    victim = m.group(1);
                    killer = m.group(2);
                }
            }
            if (victim == null) return;
            if (killer == null && !deaths.on()) {
                return;
            }
            String me = mc.player != null ? mc.player.getName().getString() : "";
            if (killer != null && killer.equals(me) && !victim.equals(me)) myKills++;
            if (!isEnabled()) return;
            feed.add(new Kill(killer, victim, System.currentTimeMillis()));
            while (feed.size() > 20) feed.remove(0);
        }

        private static String text(Object o) {
            return o instanceof Component c ? c.getString() : String.valueOf(o);
        }

        private List<Kill> shown(boolean editing) {
            long now = System.currentTimeMillis(), keep = (long) (seconds.get() * 1000);
            feed.removeIf(k -> now - k.at() > keep);
            List<Kill> out = new ArrayList<>(feed);
            if (out.isEmpty() && editing) {
                out.add(new Kill("Steve", "Alex", now));
                out.add(new Kill(mc.player != null ? mc.player.getName().getString() : "You", "Notch", now));
            }
            int n = (int) Math.round(rows.get());
            return out.size() > n ? out.subList(out.size() - n, out.size()) : out;
        }

        @Override
        public float width() {
            float w = 90;
            for (Kill k : shown(true)) w = Math.max(w, Render2D.width((k.killer() == null ? "" : k.killer()) + "  ⚔  " + k.victim()) + 12);
            return w;
        }

        @Override
        public float height() {
            return Math.max(1, shown(true).size()) * 12 + 4;
        }

        @Override
        public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
            if (!editing && shown(false).isEmpty()) return;
            super.render(ctx, sw, sh, editing);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            List<Kill> list = shown(editing);
            float w = width();
            String me = mc.player != null ? mc.player.getName().getString() : "You";
            long now = System.currentTimeMillis(), keep = (long) (seconds.get() * 1000);
            float y = 2;
            for (Kill k : list) {
                float a = Math.min(1, (keep - (now - k.at())) / 600f);
                if (editing) a = 1;
                boolean mineRow = me.equals(k.killer());
                if (background.on()) Render2D.roundRect(ctx, 0, y, w, 11, 3, Render2D.textAlpha(mineRow ? 0x60000000 | (mine.argb() & 0xFFFFFF) : 0x90101512, a * 0.8f));
                String victim = k.victim(), killer = k.killer() == null ? "" : k.killer();
                float vx = w - 6 - Render2D.width(victim);
                Render2D.text(ctx, victim, vx, y + 2, Render2D.textAlpha(me.equals(victim) ? 0xFFFF6B6B : Render2D.TEXT, a), 1, true);
                String sword = k.killer() == null ? "☠" : "⚔";
                float sx = vx - 4 - Render2D.width(sword);
                Render2D.text(ctx, sword, sx, y + 2, Render2D.textAlpha(0xFFB8C2BC, a), 1, true);
                if (!killer.isEmpty()) Render2D.text(ctx, killer, sx - 4 - Render2D.width(killer), y + 2,
                        Render2D.textAlpha(mineRow ? mine.argb() : valueColor(y / 60f), a), 1, true);
                y += 12;
            }
        }
    }

    // ------------------------------------------------------------------ Session Timer
    public static final class SessionTimer extends TextHudModule {
        public final Setting.Bool stats = add(new Setting.Bool("Kills & Deaths", true));
        public final Setting.Number remind = add(new Setting.Number("Break Reminder", 0, 0, 180, 15, " min"));
        private long start;
        private int deaths, killsAtStart;
        private boolean dead;
        private long reminded;

        public SessionTimer() {
            super("Session Timer", "How long you have been playing since you joined, with your kills and deaths.", false, 0.005f, 0.43f);
            net.slimeclient.platform.Hooks.DISCONNECT.add(() -> start = 0);
        }

        @Override
        public void onTick() {
            if (mc.player == null) return;
            if (start == 0) {
                start = System.currentTimeMillis();
                deaths = 0;
                reminded = 0;
                killsAtStart = KillFeed.myKills;
            }
            boolean d = mc.player.isDeadOrDying();
            if (d && !dead) deaths++;
            dead = d;
            long every = (long) (remind.get() * 60_000);
            long played = System.currentTimeMillis() - start;
            if (every > 0 && played / every > reminded) {
                reminded = played / every;
                net.slimeclient.util.McCompat.toast(3, "Time for a break?", "You have played for " + time(played) + ".");
            }
        }

        private static String time(long ms) {
            long s = ms / 1000;
            return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
        }

        @Override
        protected String[][] lines() {
            String t = start == 0 ? "0:00" : time(System.currentTimeMillis() - start);
            if (!stats.on()) return new String[][]{{"Session", t}};
            return new String[][]{{"Session", t}, {"K / D", (KillFeed.myKills - killsAtStart) + " / " + deaths}};
        }
    }

    // ------------------------------------------------------------------ Scoreboard
    /** Replaces the sidebar scoreboard: move it, scale it, hide the red numbers. ScoreboardMixin stops the vanilla one. */
    public static final class ScoreboardHud extends HudModule {
        public final Setting.Bool numbers = add(new Setting.Bool("Show Numbers", false));
        public final Setting.Bool title = add(new Setting.Bool("Show Title", true));
        public final Setting.Bool shadow = add(new Setting.Bool("Text Shadow", true));
        public final Setting.Number lines = add(new Setting.Number("Max Lines", 15, 3, 15, 1, ""));

        private record Row(Component name, Component score) {}

        public ScoreboardHud() {
            super("Scoreboard", "Move and scale the sidebar scoreboard, hide its red numbers and pick its background.", false, 0.995f, 0.42f);
        }

        private Objective objective() {
            if (mc.level == null) return null;
            return mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        }

        private Component header(boolean editing) {
            Objective o = objective();
            return o != null ? o.getDisplayName() : Component.literal(editing ? "Slime Server" : "");
        }

        private List<Row> rows(boolean editing) {
            List<Row> out = new ArrayList<>();
            Objective o = objective();
            if (o == null) {
                if (editing) {
                    out.add(new Row(Component.literal("Kills: 12"), Component.literal("3")));
                    out.add(new Row(Component.literal("Coins: 1,250"), Component.literal("2")));
                    out.add(new Row(Component.literal("slimeclient.net"), Component.literal("1")));
                }
                return out;
            }
            Scoreboard sb = o.getScoreboard();
            var fmt = o.numberFormatOrDefault(net.minecraft.network.chat.numbers.StyledFormat.SIDEBAR_DEFAULT);
            List<PlayerScoreEntry> list = new ArrayList<>(sb.listPlayerScores(o));
            list.removeIf(PlayerScoreEntry::isHidden);
            list.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER));
            int max = (int) Math.round(lines.get());
            for (PlayerScoreEntry e : list.subList(0, Math.min(max, list.size()))) {
                PlayerTeam team = sb.getPlayersTeam(e.owner());
                out.add(new Row(PlayerTeam.formatNameForTeam(team, e.ownerName()), e.formatValue(fmt)));
            }
            return out;
        }

        private boolean editingNow() {
            var s = net.slimeclient.util.McCompat.screen();
            return s instanceof net.slimeclient.gui.HudEditorScreen || s instanceof net.slimeclient.gui.ClickGuiScreen;
        }

        @Override
        public float width() {
            Font f = mc.font;
            boolean ed = editingNow();
            float w = title.on() ? f.width(header(ed)) : 0;
            for (Row r : rows(ed)) w = Math.max(w, f.width(r.name()) + (numbers.on() ? 8 + f.width(r.score()) : 0));
            return w + 8;
        }

        @Override
        public float height() {
            int n = rows(editingNow()).size();
            return n * 9 + (title.on() ? 11 : 0) + 4;
        }

        @Override
        public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
            if (!editing && objective() == null) return;
            super.render(ctx, sw, sh, editing);
        }

        @Override
        public void draw(GuiGraphicsExtractor ctx, boolean editing) {
            Font f = mc.font;
            float w = width();
            panel(ctx, w, height());
            int y = 2;
            if (title.on()) {
                Component h = header(editing);
                ctx.text(f, h, (int) (w / 2 - f.width(h) / 2f), y + 1, 0xFFFFFFFF, shadow.on());
                y += 11;
            }
            for (Row r : rows(editing)) {
                ctx.text(f, r.name(), 4, y, 0xFFFFFFFF, shadow.on());
                if (numbers.on()) ctx.text(f, r.score(), (int) (w - 4 - f.width(r.score())), y, 0xFFFF5555, shadow.on());
                y += 9;
            }
        }
    }
}

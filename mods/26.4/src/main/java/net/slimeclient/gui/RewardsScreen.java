package net.slimeclient.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Fx;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.Rewards;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Rewards in game: the Battle Pass (Lite and Apex track, claim with an animation – a bigger one for the milestones 25, 50
 * and 75 and the biggest for level 100 – and unlocking Apex), the login streak with the coming days, your crates (opened
 * with a show, Choice crates let you pick) and your saved outfits. The same code on every Minecraft version.
 */
public class RewardsScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, APEX = 0xFF5CF2FF, GOLD = 0xFFFFD65C, RED = 0xFFFF5D5D;
    private static final String[] TABS = {"Battle Pass", "Streak", "Crates", "Outfits"};
    private static final float COL = 50;

    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final Fx fx = new Fx();
    private int tab;
    private float open, time, scrollX = -1, scrollTo = -1;
    private long lastNanos;
    private JsonObject pass;
    private boolean busy, confirmBuy, typing;
    private String message;
    private boolean messageBad;
    private long messageAt;
    private final StringBuilder input = new StringBuilder();
    private String confirmDelete;
    // a crate being opened / a Choice crate's options
    private Rewards.Crate opening;
    private JsonArray choices;
    private int choiceScroll;
    // the big shows over everything
    private Show show;
    private float px, py, pw, ph;

    private static final class Show {
        String kind, kicker, title, sub, num;
        int color;
        float t;
        List<String> chips = new ArrayList<>();
        boolean bursted;
    }

    public RewardsScreen(Screen parent, int tab) {
        super("Rewards");
        this.parent = parent;
        this.tab = tab;
        reload();
        SlimeNet.refresh();
    }

    public static void open(Screen parent) {
        show(new RewardsScreen(parent, 0));
    }

    private void reload() {
        if (!SlimeNet.configured()) return;
        Rewards.fetchPass(p -> {
            if (p != null) pass = p;
        });
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void say(String text, boolean bad) {
        message = text;
        messageBad = bad;
        messageAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        time += dt;
        open = Math.min(1, open + dt * 5);
        fx.update(dt);
        areas.clear();
        actions.clear();

        float w = Math.min(width - 16, 470), h = Math.min(height - 16, 300);
        float x = (width - w) / 2 + fx.shakeX(), y = (height - h) / 2 + (1 - open) * 10 + fx.shakeY();
        px = x;
        py = y;
        pw = w;
        ph = h;
        int sc = Rewards.seasonArgb();
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(sc, 0.3f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);

        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, "Rewards", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        Gfx.text(ctx, SlimeNet.account.points + " SP", x + 38, y + 22, ACCENT, 0.65f);
        // tabs
        float tx = x + w - 10;
        for (int i = TABS.length - 1; i >= 0; i--) {
            String label = TABS[i] + (i == 2 && !Rewards.crates.isEmpty() ? " " + Rewards.crates.size() : "")
                    + (i == 0 && Rewards.claimLite + Rewards.claimApex > 0 ? " ★" : "");
            float bw = Gfx.width(label, 0.75f) + 14;
            tx -= bw;
            int idx = i;
            boolean on = tab == i, hv = Gfx.in(mx, my, tx, y + 10, bw, 16);
            Gfx.round(ctx, tx, y + 10, bw, 16, 6, on ? 0xFF223A26 : hv ? 0xFF1C241F : 0xFF141A16);
            if (on) Gfx.outline(ctx, tx, y + 10, bw, 16, 6, 1, Gfx.alpha(ACCENT, 0.6f));
            Gfx.center(ctx, label, tx + bw / 2, y + 14.5f, on ? 0xFFFFFFFF : 0xFF9AA79E, 0.75f);
            hit(tx, y + 10, bw, 16, () -> {
                tab = idx;
                typing = false;
                confirmBuy = false;
            });
            tx -= 4;
        }

        float cy = y + 36, ch = h - 46;
        if (!SlimeNet.configured()) {
            Gfx.center(ctx, "Start Minecraft from the Slime launcher", x + w / 2, y + h / 2 - 10, 0xFFE8F0EA, 1);
            Gfx.center(ctx, "to collect your rewards here.", x + w / 2, y + h / 2 + 4, 0xFF8C9A90, 0.85f);
        } else if (tab == 0) drawPass(ctx, mx, my, x + 10, cy, w - 20, ch);
        else if (tab == 1) drawStreak(ctx, mx, my, x + 10, cy, w - 20, ch);
        else if (tab == 2) drawCrates(ctx, mx, my, x + 10, cy, w - 20, ch);
        else drawOutfits(ctx, mx, my, x + 10, cy, w - 20, ch);

        fx.draw(ctx, 0, 0);
        drawMessage(ctx, x, y, w, h);
        if (show != null) drawShow(ctx, dt);
        fx.drawFlash(ctx, 0, 0, width, height);
    }

    // ------------------------------------------------------------------ battle pass
    private void drawPass(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        int sc = Rewards.seasonArgb();
        // the hero
        Gfx.round(ctx, x, y, w, 46, 9, 0xFF101713);
        Gfx.gradient(ctx, x + 1, y + 1, w * 0.45f, 44, Gfx.alpha(sc, 0.18f), 0x00000000, 6);
        Gfx.outline(ctx, x, y, w, 46, 9, 1, Gfx.alpha(sc, 0.35f));
        Gfx.text(ctx, "SEASON " + Rewards.seasonNumber + " · BATTLE PASS", x + 9, y + 6, sc, 0.55f);
        Gfx.shadowText(ctx, Rewards.seasonName, x + 9, y + 14, 0xFFFFFFFF, 1.15f);
        Gfx.text(ctx, Rewards.seasonLeft() + " · new pass every 3 months", x + 9, y + 31, 0xFF7F8D84, 0.55f);
        float lx = x + 150;
        Gfx.center(ctx, "LEVEL", lx + 14, y + 6, 0xFF8C9A90, 0.5f);
        Gfx.centerShadow(ctx, String.valueOf(Rewards.level), lx + 14, y + 13, 0xFFFFFFFF, 1.9f);
        float bx = lx + 36, bw = 88;
        float k = Rewards.level >= 100 ? 1 : Rewards.xpInLevel / (float) Math.max(1, Rewards.xpLevel);
        Gfx.round(ctx, bx, y + 18, bw, 6, 3, 0xFF050806);
        if (k > 0) Gfx.round(ctx, bx, y + 18, Math.max(6, bw * k), 6, 3, Gfx.mix(sc, 0xFFFFFFFF, 0.25f));
        Gfx.text(ctx, Rewards.level >= 100 ? "Max level!" : Rewards.xpInLevel + " / " + Rewards.xpLevel + " XP", bx, y + 28, 0xFF8C9A90, 0.55f);
        // Apex
        float ax = x + w - 168, aw = 92;
        if (Rewards.apex) {
            Gfx.round(ctx, ax, y + 9, aw, 28, 7, 0xFF0F1D22);
            Gfx.outline(ctx, ax, y + 9, aw, 28, 7, 1, Gfx.alpha(APEX, 0.5f));
            gem(ctx, ax + 13, y + 23, 6);
            Gfx.text(ctx, "APEX ACTIVE", ax + 24, y + 14, APEX, 0.7f);
            Gfx.text(ctx, "both tracks are yours", ax + 24, y + 24, 0xFF8C9A90, 0.5f);
        } else {
            boolean hv = Gfx.in(mx, my, ax, y + 9, aw, 28);
            if (hv || confirmBuy) Gfx.glow(ctx, ax, y + 9, aw, 28, 7, Gfx.alpha(APEX, 0.55f), 8);
            Gfx.round(ctx, ax, y + 9, aw, 28, 7, confirmBuy ? 0xFF1A6BD9 : hv ? 0xFF2A3FA0 : 0xFF23307E);
            gem(ctx, ax + 13, y + 23, 6);
            Gfx.text(ctx, confirmBuy ? "Sure? Click again" : "Unlock Apex", ax + 24, y + 14, 0xFFFFFFFF, 0.7f);
            String pr = Rewards.price + " SP" + (Rewards.price < Rewards.fullPrice ? " (Slime+ -35%)" : "");
            Gfx.text(ctx, pr, ax + 24, y + 24, 0xFFD8F7FF, 0.5f);
            hit(ax, y + 9, aw, 28, () -> {
                if (busy) return;
                if (!confirmBuy) {
                    confirmBuy = true;
                    return;
                }
                confirmBuy = false;
                busy = true;
                Rewards.buyApex(r -> {
                    busy = false;
                    if (r.has("pass")) pass = r.getAsJsonObject("pass");
                    unlockShow();
                }, e -> {
                    busy = false;
                    say(e, true);
                });
            });
        }
        int claim = Rewards.claimLite + Rewards.claimApex;
        float cx = x + w - 70;
        if (claim > 0) {
            boolean hv = Gfx.button(ctx, "Claim all " + claim, cx, y + 13, 62, 20, mx, my, ACCENT, true);
            if (!hv) Gfx.glow(ctx, cx, y + 13, 62, 20, 7, Gfx.alpha(ACCENT, 0.25f + 0.2f * (float) Math.sin(time * 4)), 6);
            hit(cx, y + 13, 62, 20, () -> claim(0, "all", cx + 31, y + 23));
        } else {
            Gfx.round(ctx, cx, y + 13, 62, 20, 7, 0xFF141A16);
            Gfx.center(ctx, "All claimed", cx + 31, y + 19, 0xFF6F7D74, 0.6f);
        }

        // the track
        float ty = y + 54, th = h - 54 - 34;
        Gfx.round(ctx, x, ty, 14, th / 2 - 2, 4, 0xFF0F1D22);
        Gfx.round(ctx, x, ty + th / 2 + 2, 14, th / 2 - 2, 4, 0xFF141A16);
        vertical(ctx, "APEX", x + 7, ty + th / 4, APEX);
        vertical(ctx, "LITE", x + 7, ty + th * 3 / 4, 0xFF8C9A90);
        float lx0 = x + 18, lw = w - 18;
        if (pass == null || !pass.has("levels")) {
            Gfx.center(ctx, "Loading the pass…", lx0 + lw / 2, ty + th / 2 - 4, 0xFF8C9A90, 0.85f);
        } else {
            JsonArray levels = pass.getAsJsonArray("levels");
            float total = levels.size() * COL;
            if (scrollX < 0) {
                scrollX = Math.max(0, Math.min(total - lw, (Rewards.level - 2) * COL));
                scrollTo = scrollX;
            }
            scrollTo = Math.max(0, Math.min(Math.max(0, total - lw), scrollTo));
            scrollX += (scrollTo - scrollX) * Math.min(1, 0.01f + 12 * 0.016f);
            int first = Math.max(0, (int) (scrollX / COL)), last = Math.min(levels.size() - 1, (int) ((scrollX + lw) / COL));
            for (int i = first; i <= last; i++) {
                JsonObject lv = levels.get(i).getAsJsonObject();
                int L = lv.get("level").getAsInt();
                float cx2 = lx0 + i * COL - scrollX;
                if (cx2 + COL - 3 > lx0 + lw || cx2 < lx0) continue;
                boolean reached = Rewards.level >= L;
                JsonObject apexR = lv.getAsJsonObject("apex"), liteR = lv.getAsJsonObject("lite");
                boolean milestone = liteR.has("milestone") && liteR.get("milestone").getAsBoolean();
                JsonObject claimed = lv.getAsJsonObject("claimed");
                cell(ctx, mx, my, cx2, ty, COL - 4, th / 2 - 10, apexR, "apex", L, reached, claimed.get("apex").getAsBoolean(), milestone);
                // the level number between the two rows
                float ny = ty + th / 2 - 8;
                int nc = reached ? (milestone ? GOLD : ACCENT) : 0xFF26302A;
                Gfx.round(ctx, cx2 + (COL - 4) / 2 - 11, ny, 22, 12, 6, nc);
                Gfx.center(ctx, (milestone ? "★" : "") + L, cx2 + (COL - 4) / 2, ny + 2.5f, reached ? 0xFF0B140E : 0xFF8C9A90, 0.62f);
                cell(ctx, mx, my, cx2, ty + th / 2 + 6, COL - 4, th / 2 - 6, liteR, "lite", L, reached, claimed.get("lite").getAsBoolean(), milestone);
            }
            // scrollbar
            float bar = Math.max(20, lw * lw / total), bpos = lx0 + (lw - bar) * scrollX / Math.max(1, total - lw);
            Gfx.round(ctx, lx0, ty + th + 4, lw, 3, 1.5f, 0xFF141A16);
            Gfx.round(ctx, bpos, ty + th + 4, bar, 3, 1.5f, Gfx.alpha(sc, 0.7f));
        }
        // how to get XP
        float iy = y + h - 22;
        Gfx.text(ctx, "XP: 15/min playing · 300 daily login · quests (daily 300+, weekly 800+, monthly 9000+) · 100 per minigame win · 500 streak milestones",
                x, iy, 0xFF6F7D74, 0.5f);
        Gfx.text(ctx, "Scroll to move along the pass · Apex bundles: Cherry Blossom 1–25 · Tech 26–50 · Acid 51–75 · Demon 76–100", x, iy + 8, 0xFF56635A, 0.5f);
    }

    private void vertical(GuiGraphicsExtractor ctx, String s, float cx, float cy, int c) {
        float y0 = cy - s.length() * 4.5f;
        for (int i = 0; i < s.length(); i++) Gfx.center(ctx, String.valueOf(s.charAt(i)), cx, y0 + i * 9, c, 0.65f);
    }

    private void cell(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h, JsonObject r, String track, int L,
                      boolean reached, boolean claimed, boolean milestone) {
        boolean apexTrack = track.equals("apex"), lockedApex = apexTrack && !Rewards.apex;
        boolean claimable = reached && !claimed && !lockedApex;
        boolean hv = Gfx.in(mx, my, x, y, w, h);
        int sec = apexTrack && r.has("section") ? secColor(r.get("section").getAsString()) : 0;
        boolean apexItem = sec != 0 && r.has("item") && r.get("item").isJsonObject();
        int base = sec != 0 ? Gfx.mix(0xFF0B0F0D, sec, apexItem ? 0.22f : 0.1f) : apexTrack ? 0xFF0F1A20 : 0xFF121814;
        int border = milestone ? Gfx.alpha(sec != 0 ? sec : GOLD, sec != 0 ? 0.9f : 0.5f) : sec != 0 ? Gfx.alpha(sec, apexItem ? 0.6f : 0.25f) : apexTrack ? Gfx.alpha(APEX, 0.18f) : 0xFF1E2621;
        if (r.has("mega") && r.get("mega").getAsBoolean()) border = Gfx.alpha(0xFFFF4DD8, 0.8f);
        if (claimable) {
            float pulse = 0.45f + 0.3f * (float) Math.sin(time * 5 + L);
            Gfx.glow(ctx, x, y, w, h, 6, Gfx.alpha(sec != 0 ? sec : ACCENT, pulse), 6);
            border = sec != 0 ? sec : ACCENT;
        }
        if (apexItem && !claimable) Gfx.glow(ctx, x, y, w, h, 6, Gfx.alpha(sec, 0.18f + 0.1f * (float) Math.sin(time * 2 + L)), 5);
        Gfx.round(ctx, x, y, w, h, 6, hv && claimable ? Gfx.shade(base, 1.6f) : base);
        Gfx.outline(ctx, x, y, w, h, 6, 1, border);
        if (apexItem) {
            // a shine sweeping over the Apex-only cosmetics
            float sw = ((time * 0.35f + L * 0.13f) % 1.6f) - 0.3f;
            if (sw > 0 && sw < 1) Gfx.rect(ctx, x + sw * (w - 6) + 1, y + 1, 4, h - 2, Gfx.alpha(0xFFFFFFFF, 0.12f * (float) Math.sin(sw * Math.PI)));
        }
        float a = claimed ? 0.45f : reached || !lockedApex ? 1 : 0.6f;
        if (!reached) a = 0.55f;
        icon(ctx, r, x + w / 2, y + h / 2 - 5, a, Math.min(1.1f, h / 34f));
        String label = shortLabel(r);
        Gfx.center(ctx, label, x + w / 2, y + h - 9, Gfx.alpha(claimable ? 0xFFFFFFFF : 0xFF9AA79E, a), 0.5f);
        if (claimed) {
            Gfx.circle(ctx, x + w - 6, y + 6, 4, ACCENT);
            Gfx.center(ctx, "✔", x + w - 6, y + 3.5f, 0xFF0B140E, 0.5f);
        } else if (lockedApex) {
            gem(ctx, x + w - 6, y + 6, 2.5f);
        } else if (claimable) {
            Gfx.round(ctx, x + w - 22, y + 2, 20, 7, 3, sec != 0 ? sec : ACCENT);
            Gfx.center(ctx, "CLAIM", x + w - 12, y + 3.5f, 0xFF0B140E, 0.38f);
        }
        if (claimable) hit(x, y, w, h, () -> claim(L, track, x + w / 2, y + h / 2));
    }

    /** What a reward looks like: SP coin, a crate in its colour, a cosmetic (its rarity colour), a badge. */
    private void icon(GuiGraphicsExtractor ctx, JsonObject r, float cx, float cy, float a, float s) {
        if (r.has("choice") || r.has("crate")) {
            String tier = r.has("choice") ? r.get("choice").getAsString() : r.get("crate").getAsString();
            crate(ctx, cx, cy, 9 * s, Rewards.tierColor(tier), a, r.has("choice"));
        } else if (r.has("item") && r.get("item").isJsonObject()) {
            JsonObject it = r.getAsJsonObject("item");
            int c = Rewards.tierColor(it.get("rarity").getAsString());
            Gfx.glow(ctx, cx - 7 * s, cy - 7 * s, 14 * s, 14 * s, 4, Gfx.alpha(c, 0.4f * a), 5);
            Gfx.round(ctx, cx - 7 * s, cy - 7 * s, 14 * s, 14 * s, 4, Gfx.alpha(Gfx.shade(c, 0.45f), a));
            Gfx.outline(ctx, cx - 7 * s, cy - 7 * s, 14 * s, 14 * s, 4, 1, Gfx.alpha(c, a));
            Gfx.center(ctx, typeGlyph(it.get("type").getAsString()), cx, cy - 3.5f * s, Gfx.alpha(0xFFFFFFFF, a), 0.75f * s);
        } else {
            coin(ctx, cx, cy, 6 * s, a);
        }
    }

    private static String typeGlyph(String type) {
        return switch (type) {
            case "cape" -> "C";
            case "wings" -> "W";
            case "shield" -> "S";
            case "bandana" -> "B";
            case "companion" -> "P";
            case "death" -> "D";
            case "aura" -> "A";
            case "emote" -> "E";
            default -> "?";
        };
    }

    private void coin(GuiGraphicsExtractor ctx, float cx, float cy, float r, float a) {
        Gfx.circle(ctx, cx, cy, r + 1, Gfx.alpha(0xFF2FB24A, a));
        Gfx.circle(ctx, cx, cy, r, Gfx.alpha(ACCENT, a));
        Gfx.circle(ctx, cx - r * 0.3f, cy - r * 0.35f, r * 0.3f, Gfx.alpha(0xFFE8FFE0, a * 0.8f));
    }

    private void crate(GuiGraphicsExtractor ctx, float cx, float cy, float s, int c, float a, boolean choice) {
        float w = s * 2, h = s * 1.6f, x = cx - s, y = cy - h / 2;
        Gfx.glow(ctx, x, y, w, h, 3, Gfx.alpha(c, 0.35f * a), 5);
        Gfx.round(ctx, x + 1, y + h * 0.3f, w - 2, h * 0.7f, 2.5f, Gfx.alpha(Gfx.shade(c, 0.5f), a));
        Gfx.round(ctx, x, y, w, h * 0.38f, 2.5f, Gfx.alpha(c, a));
        Gfx.rect(ctx, cx - s * 0.17f, y, s * 0.34f, h, Gfx.alpha(0x66FFFFFF, a));
        if (choice) Gfx.center(ctx, "★", cx, y + h * 0.42f, Gfx.alpha(0xFFFFFFFF, a), Math.max(0.5f, s / 10));
        else Gfx.round(ctx, cx - s * 0.22f, y + h * 0.3f, s * 0.44f, s * 0.38f, 1.5f, Gfx.alpha(0xFFFFE07A, a));
    }

    private void gem(GuiGraphicsExtractor ctx, float cx, float cy, float r) {
        Gfx.glow(ctx, cx - r, cy - r, r * 2, r * 2, r, Gfx.alpha(APEX, 0.5f), 4);
        int c1 = Gfx.mix(APEX, 0xFFB98CFF, 0.5f + 0.5f * (float) Math.sin(time * 2));
        for (int i = 0; i < (int) Math.ceil(r); i++) {
            float w = (r - i) * 2;
            Gfx.rect(ctx, cx - w / 2, cy - i - 0.5f, w, 1, Gfx.mix(c1, 0xFFFFFFFF, i / (r * 2)));
            Gfx.rect(ctx, cx - w / 2, cy + i - 0.5f, w, 1, Gfx.mix(c1, 0xFF3A0F8C, i / (r * 1.5f)));
        }
    }

    /** The colour of an Apex bundle (section of the Apex track). */
    private static int secColor(String id) {
        return switch (id) {
            case "blossom" -> 0xFFFF8FBB;
            case "tech" -> 0xFF4FE3FF;
            case "acid" -> 0xFF8DFF3A;
            case "demon" -> 0xFFFF5A2A;
            default -> APEX;
        };
    }

    private static String secName(String id) {
        return switch (id) {
            case "blossom" -> "CHERRY BLOSSOM";
            case "tech" -> "TECH";
            case "acid" -> "ACID";
            case "demon" -> "DEMON";
            default -> "APEX";
        };
    }

    private static String crateName(String tier) {
        return switch (tier == null ? "" : tier) {
            case "slime" -> "Slime Crate";
            case "ultra" -> "ULTRA Crate";
            default -> tier == null ? "Crate" : tier.substring(0, 1).toUpperCase(Locale.ROOT) + tier.substring(1) + " Crate";
        };
    }

    private static String choiceName(String tier) {
        return (tier.equals("ultra") ? "ULTRA" : tier.substring(0, 1).toUpperCase(Locale.ROOT) + tier.substring(1)) + " Choice";
    }

    private static String shortLabel(JsonObject r) {
        if (r.has("choice")) return choiceName(r.get("choice").getAsString());
        if (r.has("crate")) return crateName(r.get("crate").getAsString()).replace(" Crate", "");
        if (r.has("item") && r.get("item").isJsonObject()) {
            String n = r.getAsJsonObject("item").get("name").getAsString();
            return n.length() > 11 ? n.substring(0, 10) + "…" : n;
        }
        return "+" + (r.has("points") ? r.get("points").getAsInt() : 0) + " SP";
    }

    private static String longLabel(JsonObject r) {
        List<String> parts = new ArrayList<>();
        if (r.has("choice")) parts.add(choiceName(r.get("choice").getAsString()));
        if (r.has("crate")) parts.add(crateName(r.get("crate").getAsString()));
        if (r.has("item") && r.get("item").isJsonObject()) parts.add(r.getAsJsonObject("item").get("name").getAsString());
        if (r.has("badge")) parts.add("Apex Master badge");
        if (r.has("points")) parts.add("+" + r.get("points").getAsInt() + " SP");
        return String.join(" · ", parts);
    }

    private void claim(int level, String track, float sx, float sy) {
        if (busy) return;
        busy = true;
        Rewards.claim(level, track, r -> {
            busy = false;
            if (r.has("pass")) pass = r.getAsJsonObject("pass");
            celebrate(r.has("claimed") ? r.getAsJsonArray("claimed") : new JsonArray(), sx, sy);
        }, e -> {
            busy = false;
            say(e, true);
        });
    }

    /** One claim: sparks and the reward floating up. Several: a summary. A milestone or level 100: the show. */
    private void celebrate(JsonArray claimed, float sx, float sy) {
        JsonObject best = null;
        int points = 0, items = 0, crates = 0;
        for (JsonElement e : claimed) {
            JsonObject c = e.getAsJsonObject();
            JsonObject got = c.getAsJsonObject("got");
            if (got.has("points")) points += got.get("points").getAsInt();
            if (got.has("item")) items++;
            if (got.has("crate")) crates++;
            boolean big = c.get("milestone").getAsBoolean() || c.get("mega").getAsBoolean();
            if (big && (best == null || c.get("level").getAsInt() > best.get("level").getAsInt()
                    || (c.get("level").getAsInt() == best.get("level").getAsInt() && c.get("track").getAsString().equals("apex")))) best = c;
        }
        if (best != null) {
            milestoneShow(best, claimed.size() > 1 ? summary(points, items, crates, claimed.size()) : null);
            return;
        }
        int color = claimed.size() == 1 && claimed.get(0).getAsJsonObject().get("track").getAsString().equals("apex") ? APEX : ACCENT;
        fx.burst(sx, sy, 28, color, 140, 3, 0.8f, 60);
        fx.burst(sx, sy, 10, 0xFFFFD34D, 90, 3.5f, 0.9f, 120);
        String txt = claimed.size() == 1 ? longLabel(claimed.get(0).getAsJsonObject().getAsJsonObject("reward")) : summary(points, items, crates, claimed.size());
        fx.text(sx, sy - 10, txt, 0xFFFFFFFF, 0.9f);
        GameSound.play(GameSound.S.COIN, 1.1f);
        if (crates > 0) say(crates == 1 ? "A crate is waiting in the Crates tab" : crates + " crates are waiting in the Crates tab", false);
    }

    private static String summary(int points, int items, int crates, int n) {
        List<String> p = new ArrayList<>();
        if (points > 0) p.add("+" + points + " SP");
        if (items > 0) p.add(items + (items == 1 ? " cosmetic" : " cosmetics"));
        if (crates > 0) p.add(crates + (crates == 1 ? " crate" : " crates"));
        return n + " rewards: " + String.join(" · ", p);
    }

    private void milestoneShow(JsonObject c, String extra) {
        Show s = new Show();
        boolean mega = c.get("mega").getAsBoolean(), apexTrack = c.get("track").getAsString().equals("apex");
        s.kind = mega ? "mega" : "milestone";
        s.num = String.valueOf(c.get("level").getAsInt());
        s.kicker = (mega ? "LEVEL 100 · " : "MILESTONE · ") + (apexTrack ? "APEX" : "LITE");
        s.title = mega ? (apexTrack ? "APEX MASTER" : "SEASON COMPLETE") : longLabel(c.getAsJsonObject("reward"));
        s.sub = mega ? longLabel(c.getAsJsonObject("reward")) : "It's yours – crates wait in the Crates tab.";
        if (extra != null) s.chips.add(extra);
        s.color = mega ? 0xFFFFD65C : apexTrack ? APEX : ACCENT;
        JsonObject rw = c.getAsJsonObject("reward");
        if (apexTrack && rw.has("finale")) {
            // the last level of an Apex bundle
            String fin = rw.get("finale").getAsString();
            s.kicker = secName(fin) + " BUNDLE COMPLETE";
            if (!mega) {
                s.title = rw.has("item") ? rw.getAsJsonObject("item").get("name").getAsString() : s.title;
                s.sub = "Apex-only – never in the shop. " + longLabel(rw);
                s.color = secColor(fin);
            } else s.chips.add("Demon bundle complete");
        }
        show = s;
        GameSound.play(mega ? GameSound.S.PERFECT : GameSound.S.LEVEL);
    }

    private void unlockShow() {
        Show s = new Show();
        s.kind = "unlock";
        s.kicker = "SEASON " + Rewards.seasonNumber + " · " + Rewards.seasonName.toUpperCase(Locale.ROOT);
        s.title = "APEX PASS UNLOCKED";
        s.sub = Rewards.level > 0 ? Rewards.level + " levels of Apex rewards are waiting – claim them now." : "Every Apex reward is yours as you level up.";
        s.chips.add("Apex nametag badge – on now");
        s.chips.add("4 Apex bundles");
        s.chips.add("28 Apex-only cosmetics");
        s.chips.add("Apex Master at 100");
        s.color = APEX;
        show = s;
        GameSound.play(GameSound.S.WIN);
    }

    private void drawShow(GuiGraphicsExtractor ctx, float dt) {
        Show s = show;
        s.t += dt;
        float cx = width / 2f, cy = height / 2f, t = s.t;
        float in = Math.min(1, t * 3);
        Gfx.rect(ctx, 0, 0, width, height, Gfx.alpha(0xFF020403, 0.9f * in));
        // rays
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI / 6 + t * 0.25;
            float len = Math.max(width, height);
            for (int k = 0; k < 30; k++) {
                float d = k / 30f * len;
                Gfx.circle(ctx, cx + (float) Math.cos(ang) * d, cy - 30 + (float) Math.sin(ang) * d, 3 + k * 0.8f, Gfx.alpha(s.color, 0.025f * in));
            }
        }
        boolean mega = s.kind.equals("mega"), unlock = s.kind.equals("unlock");
        if (!s.bursted && t > (mega ? 1.6f : unlock ? 0.6f : 0.35f)) {
            s.bursted = true;
            fx.flash(0xFFFFFFFF, mega ? 0.9f : 0.6f);
            fx.shake(mega ? 14 : 7);
            fx.burst(cx, cy - 30, mega ? 140 : 70, s.color, mega ? 320 : 220, 4, 1.4f, 40);
            fx.confetti(cx, cy + 40, mega ? 140 : 60, width * 0.6f);
            GameSound.play(GameSound.S.CLEAR_BIG);
        }
        if (mega && t > 2.2f && ((int) (t * 3)) % 2 == 0 && fx.rnd.nextFloat() < 0.15f) {
            fx.burst(fx.rnd.nextFloat() * width, fx.rnd.nextFloat() * height * 0.6f, 40, Gfx.hsv(fx.rnd.nextFloat(), 0.6f, 1), 180, 3, 1.2f, 50);
            GameSound.play(GameSound.S.BOOM, 1.4f, 0.5f);
        }
        float y = cy - 70;
        if (unlock) {
            float r = 26 * Math.min(1, t * 1.5f) * (1 + 0.04f * (float) Math.sin(t * 3));
            gem(ctx, cx, y + 22, r);
            y += 58;
        } else if (s.num != null) {
            String num = s.num;
            float scale;
            if (mega && t < 1.6f) {
                num = String.valueOf(90 + Math.min(10, (int) (t / 1.6f * 10)));
                scale = 3.2f;
            } else {
                float k = Math.min(1, (t - (mega ? 1.6f : 0)) * 4);
                scale = 3.6f + (1 - k) * 4;
            }
            int col = mega && t >= 1.6f ? Gfx.hsv((t * 0.3f) % 1, 0.45f, 1) : 0xFFFFFFFF;
            Gfx.glow(ctx, cx - 30, y, 60, 30, 12, Gfx.alpha(s.color, 0.35f), 18);
            Gfx.centerShadow(ctx, num, cx, y, col, scale);
            y += 38;
        }
        if (t > 0.3f) Gfx.center(ctx, s.kicker, cx, y, Gfx.alpha(s.color, Math.min(1, (t - 0.3f) * 3)), 0.75f);
        if (t > 0.5f) Gfx.centerShadow(ctx, s.title, cx, y + 11, Gfx.alpha(0xFFFFFFFF, Math.min(1, (t - 0.5f) * 3)), unlock || mega ? 1.9f : 1.5f);
        if (t > 0.8f) Gfx.center(ctx, s.sub, cx, y + 34, Gfx.alpha(0xFFC9D6CF, Math.min(1, (t - 0.8f) * 3)), 0.8f);
        float chy = y + 48;
        if (t > 1.1f && !s.chips.isEmpty()) {
            float total = 0;
            for (String c : s.chips) total += Gfx.width(c, 0.65f) + 16;
            float chx = cx - total / 2;
            for (String c : s.chips) {
                float cw = Gfx.width(c, 0.65f) + 12;
                Gfx.round(ctx, chx, chy, cw, 13, 6, 0x22FFFFFF);
                Gfx.outline(ctx, chx, chy, cw, 13, 6, 1, Gfx.alpha(s.color, 0.5f));
                Gfx.center(ctx, c, chx + cw / 2, chy + 3, 0xFFFFFFFF, 0.65f);
                chx += cw + 4;
            }
        }
        if (closable()) Gfx.center(ctx, "Click to continue", cx, chy + 24, 0xFF8C9A90, 0.6f);
    }

    private boolean closable() {
        return show != null && show.t > (show.kind.equals("mega") ? 3.5f : show.kind.equals("unlock") ? 2.2f : 1.4f);
    }

    // ------------------------------------------------------------------ streak
    private void drawStreak(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        // the flame
        float fx0 = x + 30, fy0 = y + 32, fl = 1 + 0.05f * (float) Math.sin(time * 6);
        Gfx.glow(ctx, fx0 - 20, fy0 - 22, 40, 44, 18, 0x66FF7A1A, 14);
        Gfx.circle(ctx, fx0, fy0 + 2, 19 * fl, 0xFFFF5A1F);
        Gfx.circle(ctx, fx0, fy0 + 5, 14 * fl, 0xFFFFB347);
        Gfx.circle(ctx, fx0, fy0 + 8, 8 * fl, 0xFFFFF6C4);
        Gfx.center(ctx, String.valueOf(Rewards.streak), fx0, fy0 - 2, 0xFF3A1200, 1.4f);
        Gfx.shadowText(ctx, Rewards.streak + "-day streak", x + 62, y + 12, 0xFFFFFFFF, 1.2f);
        Gfx.text(ctx, "Log in every day: more Slimepoints each day, a crate every 7th day –", x + 62, y + 28, 0xFF9AA79E, 0.6f);
        Gfx.text(ctx, "the longer the streak, the better the crate. Miss a day and it starts again.", x + 62, y + 36, 0xFF9AA79E, 0.6f);
        Gfx.text(ctx, "Best: " + Rewards.streakBest + " days" + (Rewards.streakToday ? " · today is claimed" : ""), x + 62, y + 46, 0xFFFFB347, 0.6f);

        Gfx.text(ctx, "THE NEXT DAYS", x, y + 66, 0xFF8C9A90, 0.55f);
        float dx = x, dw = (w - 6 * 4) / 7f;
        int shown = 0;
        for (JsonElement e : Rewards.streakDays) {
            if (shown >= 7) break;
            JsonObject d = e.getAsJsonObject();
            if (d.get("done").getAsBoolean() && !d.get("today").getAsBoolean()) continue;
            String crateTier = d.has("crate") && !d.get("crate").isJsonNull() ? d.get("crate").getAsString() : null;
            boolean today = d.get("today").getAsBoolean();
            int c = crateTier != null ? Rewards.tierColor(crateTier) : 0xFF1E2621;
            float by = y + 76;
            if (today) Gfx.glow(ctx, dx, by, dw, 46, 6, 0x66FF9F43, 6);
            Gfx.round(ctx, dx, by, dw, 46, 6, today ? 0xFF221A12 : 0xFF121814);
            Gfx.outline(ctx, dx, by, dw, 46, 6, 1, today ? 0xFFFFB347 : crateTier != null ? Gfx.alpha(c, 0.6f) : 0xFF1E2621);
            Gfx.center(ctx, today ? "Today" : "Day " + d.get("day").getAsInt(), dx + dw / 2, by + 4, 0xFF9AA79E, 0.55f);
            if (crateTier != null) crate(ctx, dx + dw / 2, by + 20, 7, c, 1, false);
            else coin(ctx, dx + dw / 2, by + 20, 5.5f, 1);
            Gfx.center(ctx, "+" + d.get("points").getAsInt(), dx + dw / 2, by + 31, ACCENT, 0.6f);
            if (crateTier != null) Gfx.center(ctx, crateName(crateTier).replace(" Crate", ""), dx + dw / 2, by + 39, c, 0.45f);
            dx += dw + 4;
            shown++;
        }
        Gfx.text(ctx, "COMING MILESTONES", x, y + 130, 0xFF8C9A90, 0.55f);
        float mxp = x, mw = (w - 3 * 6) / 4f;
        for (JsonElement e : Rewards.streakMilestones) {
            JsonObject m = e.getAsJsonObject();
            int c = Rewards.tierColor(m.get("crate").getAsString());
            float by = y + 140;
            Gfx.round(ctx, mxp, by, mw, 34, 7, 0xFF121814);
            Gfx.outline(ctx, mxp, by, mw, 34, 7, 1, Gfx.alpha(c, 0.5f));
            crate(ctx, mxp + 16, by + 17, 8, c, 1, false);
            Gfx.text(ctx, "Day " + m.get("day").getAsInt(), mxp + 30, by + 7, 0xFFFFFFFF, 0.7f);
            Gfx.text(ctx, m.get("crateName").getAsString(), mxp + 30, by + 16, c, 0.55f);
            Gfx.text(ctx, "in " + m.get("inDays").getAsInt() + " days · +" + m.get("bonus").getAsInt() + " SP", mxp + 30, by + 24, 0xFF7F8D84, 0.5f);
            mxp += mw + 6;
        }
        // below the milestones, only when the window is tall enough for it
        if (h >= 190)
            Gfx.text(ctx, "Crates: day 7 Slime · 14 Rare · 21 Epic · 28 Legendary · 35+ Mythic · every 4 weeks from day 56 an ULTRA crate",
                    x, y + h - 12, 0xFF6F7D74, 0.5f);
    }

    // ------------------------------------------------------------------ crates
    private void drawCrates(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        if (choices != null && opening != null) {
            drawChoices(ctx, mx, my, x, y, w, h);
            return;
        }
        List<Rewards.Crate> list = Rewards.crates;
        if (list.isEmpty()) {
            crate(ctx, x + w / 2, y + h / 2 - 30, 16, 0xFF3A4440, 1, false);
            Gfx.center(ctx, "No crates right now", x + w / 2, y + h / 2 - 4, 0xFFE8F0EA, 1);
            Gfx.center(ctx, "Keep your login streak (every 7th day) and level the Battle Pass to earn them.", x + w / 2, y + h / 2 + 10, 0xFF8C9A90, 0.65f);
            return;
        }
        float cw = 84, chh = 92, gap = 8;
        int perRow = Math.max(1, (int) ((w + gap) / (cw + gap)));
        for (int i = 0; i < Math.min(list.size(), perRow * 2); i++) {
            Rewards.Crate c = list.get(i);
            float cx = x + (i % perRow) * (cw + gap), cy = y + (i / perRow) * (chh + gap);
            int col = Rewards.tierColor(c.choice() != null ? c.choice() : c.tier());
            boolean isOpening = opening == c;
            Gfx.round(ctx, cx, cy, cw, chh, 8, 0xFF121814);
            Gfx.outline(ctx, cx, cy, cw, chh, 8, 1, Gfx.alpha(col, 0.5f));
            float wob = isOpening ? (float) Math.sin(time * 40) * 2 : (float) Math.sin(time * 2 + i) * 0.6f;
            crate(ctx, cx + cw / 2 + wob, cy + 26, 14, col, 1, c.choice() != null);
            Gfx.center(ctx, c.name(), cx + cw / 2, cy + 46, 0xFFFFFFFF, 0.7f);
            Gfx.center(ctx, c.src() == null ? "" : c.src(), cx + cw / 2, cy + 56, 0xFF7F8D84, 0.5f);
            Gfx.button(ctx, isOpening ? "…" : c.choice() != null ? "Pick" : "Open", cx + 8, cy + chh - 24, cw - 16, 16, mx, my, ACCENT, true);
            hit(cx + 8, cy + chh - 24, cw - 16, 16, () -> openCrate(c, null, null, cx + cw / 2, cy + 26));
        }
        if (list.size() > perRow * 2) Gfx.text(ctx, "+" + (list.size() - perRow * 2) + " more – open these first", x, y + 2 * (chh + gap), 0xFF8C9A90, 0.6f);
        Gfx.text(ctx, "Each crate gives a cosmetic you don't own yet plus Slimepoints. Own everything of that rarity? Half its price in SP.",
                x, y + h - 12, 0xFF6F7D74, 0.5f);
    }

    private void openCrate(Rewards.Crate c, String type, String id, float sx, float sy) {
        if (busy) return;
        busy = true;
        opening = c;
        GameSound.play(GameSound.S.ROTATE);
        Rewards.openCrate(c.id(), type, id, r -> {
            busy = false;
            if (r.has("options")) {
                choices = r.getAsJsonArray("options");
                choiceScroll = 0;
                return;
            }
            opening = null;
            choices = null;
            JsonObject rw = r.has("reward") ? r.getAsJsonObject("reward") : new JsonObject();
            Show s = new Show();
            s.kind = "crate";
            String tier = c.choice() != null ? c.choice() : c.tier();
            s.color = Rewards.tierColor(rw.has("item") ? rw.getAsJsonObject("item").get("rarity").getAsString() : tier);
            s.kicker = c.name().toUpperCase(Locale.ROOT);
            if (rw.has("item")) {
                JsonObject it = rw.getAsJsonObject("item");
                s.title = it.get("name").getAsString();
                s.sub = it.get("rarity").getAsString().toUpperCase(Locale.ROOT) + " " + it.get("type").getAsString() + " – it's in your wardrobe"
                        + (rw.has("points") && rw.get("points").getAsInt() > 0 ? " · +" + rw.get("points").getAsInt() + " SP" : "");
            } else {
                s.title = "+" + (rw.has("points") ? rw.get("points").getAsInt() : 0) + " SP";
                s.sub = "You already own everything of that rarity – Slimepoints instead.";
            }
            show = s;
            GameSound.play(GameSound.S.WIN);
        }, e -> {
            busy = false;
            opening = null;
            say(e, true);
        });
    }

    private void drawChoices(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        int col = Rewards.tierColor(opening.choice());
        Gfx.shadowText(ctx, opening.name() + " – pick one", x, y, col, 1);
        Gfx.text(ctx, "Any " + opening.choice() + " cosmetic you don't own yet.", x, y + 12, 0xFF8C9A90, 0.6f);
        Gfx.button(ctx, "Later", x + w - 50, y, 50, 16, mx, my, RED, false);
        hit(x + w - 50, y, 50, 16, () -> {
            opening = null;
            choices = null;
        });
        float ly = y + 26, rh = 18;
        int fit = (int) ((h - 30) / rh);
        choiceScroll = Math.max(0, Math.min(choiceScroll, Math.max(0, choices.size() - fit)));
        if (choices.isEmpty()) {
            Gfx.center(ctx, "You own all of them – open it for Slimepoints.", x + w / 2, ly + 20, 0xFFE8F0EA, 0.8f);
            Gfx.button(ctx, "Take SP", x + w / 2 - 30, ly + 34, 60, 16, mx, my, ACCENT, true);
            hit(x + w / 2 - 30, ly + 34, 60, 16, () -> openCrate(opening, "none", "none", x + w / 2, ly + 40));
            return;
        }
        for (int i = choiceScroll; i < Math.min(choices.size(), choiceScroll + fit); i++) {
            JsonObject o = choices.get(i).getAsJsonObject();
            float ry = ly + (i - choiceScroll) * rh;
            boolean hv = Gfx.in(mx, my, x, ry, w, rh - 2);
            Gfx.round(ctx, x, ry, w, rh - 2, 5, hv ? 0xFF1A231D : 0xFF121814);
            Gfx.text(ctx, o.get("name").getAsString(), x + 8, ry + 4.5f, 0xFFFFFFFF, 0.75f);
            Gfx.text(ctx, o.get("type").getAsString(), x + 150, ry + 5, 0xFF8C9A90, 0.6f);
            Gfx.button(ctx, "Take it", x + w - 56, ry + 1, 52, 14, mx, my, col, true);
            String type = o.get("type").getAsString(), id = o.get("id").getAsString();
            hit(x + w - 56, ry + 1, 52, 14, () -> openCrate(opening, type, id, x + w / 2, ry));
        }
    }

    // ------------------------------------------------------------------ outfits
    private void drawOutfits(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        Gfx.text(ctx, "Save what you wear and switch with one click – the same outfits as in the launcher.", x, y, 0xFF8C9A90, 0.65f);
        float fy = y + 12, fw = w - 110;
        Gfx.round(ctx, x, fy, fw, 18, 6, 0xFF141A16);
        Gfx.outline(ctx, x, fy, fw, 18, 6, 1, typing ? Gfx.alpha(ACCENT, 0.8f) : 0xFF26302A);
        hit(x, fy, fw, 18, () -> typing = true);
        boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty() && !typing) Gfx.text(ctx, "Name for what you wear now…", x + 7, fy + 5.5f, 0xFF5C6B61, 0.8f);
        else Gfx.text(ctx, input + (caret ? "_" : ""), x + 7, fy + 5.5f, 0xFFFFFFFF, 0.8f);
        Gfx.button(ctx, "Save outfit", x + w - 104, fy, 104, 18, mx, my, ACCENT, true);
        hit(x + w - 104, fy, 104, 18, this::saveOutfit);
        List<Rewards.Outfit> list = Rewards.outfits;
        float ly = fy + 26;
        if (list.isEmpty()) {
            Gfx.center(ctx, "No outfits yet – put on a look in the Wardrobe, name it and save it.", x + w / 2, ly + 30, 0xFF8C9A90, 0.75f);
            return;
        }
        float rh = 22;
        for (int i = 0; i < list.size() && ly + rh <= y + h; i++) {
            Rewards.Outfit o = list.get(i);
            boolean hv = Gfx.in(mx, my, x, ly, w, rh - 3);
            Gfx.round(ctx, x, ly, w, rh - 3, 6, hv ? 0xFF18201B : 0xFF121814);
            Gfx.text(ctx, o.name(), x + 8, ly + 3.5f, 0xFFFFFFFF, 0.8f);
            Gfx.text(ctx, wearing(o), x + 8, ly + 11.5f, 0xFF7F8D84, 0.5f);
            boolean sure = o.id().equals(confirmDelete);
            float bw = sure ? 48 : 16;
            Gfx.button(ctx, sure ? "Delete?" : "x", x + w - bw - 4, ly + 3, bw, 13, mx, my, RED, sure);
            hit(x + w - bw - 4, ly + 3, bw, 13, () -> {
                if (!o.id().equals(confirmDelete)) {
                    confirmDelete = o.id();
                    return;
                }
                confirmDelete = null;
                Rewards.deleteOutfit(o.id(), r -> say(o.name() + " deleted", false), e -> say(e, true));
            });
            Gfx.button(ctx, "Wear", x + w - bw - 52, ly + 3, 44, 13, mx, my, ACCENT, true);
            hit(x + w - bw - 52, ly + 3, 44, 13, () -> Rewards.applyOutfit(o, r -> {
                say("Wearing " + o.name(), false);
                GameSound.play(GameSound.S.SELECT);
            }, e -> say(e, true)));
            ly += rh;
        }
    }

    private static String wearing(Rewards.Outfit o) {
        List<String> p = new ArrayList<>();
        for (String k : new String[]{"cape", "wings", "shield", "bandana", "companion", "aura", "death"}) {
            if (!o.equipped().has(k) || o.equipped().get(k).isJsonNull()) continue;
            String id = o.equipped().get(k).getAsString();
            if (!id.equals("none")) p.add(Rewards.itemName(k + ":" + id));
        }
        String s = p.isEmpty() ? "Nothing equipped" : String.join(", ", p);
        return s.length() > 90 ? s.substring(0, 88) + "…" : s;
    }

    private void saveOutfit() {
        String n = input.toString().trim();
        if (n.isEmpty()) {
            typing = true;
            say("Give the outfit a name first", true);
            return;
        }
        typing = false;
        input.setLength(0);
        Rewards.saveOutfit(n, r -> {
            say("Saved " + n, false);
            GameSound.play(GameSound.S.COIN);
        }, e -> say(e, true));
    }

    private void drawMessage(GuiGraphicsExtractor ctx, float x, float y, float w, float h) {
        if (message == null || System.currentTimeMillis() - messageAt > 3500) return;
        float mw = Gfx.width(message, 0.8f) + 20;
        Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
        Gfx.center(ctx, message, x + w / 2, y + h - 21.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.8f);
    }

    // ------------------------------------------------------------------ for the dev UI test (DevRewardsTest)
    public void devTab(int t) {
        show = null;
        tab = t;
    }

    public void devClaim(int lvl, String track) {
        show = null;
        claim(lvl, track, width / 2f, height / 2f);
    }

    public void devBuy() {
        show = null;
        confirmBuy = false;
        busy = true;
        Rewards.buyApex(r -> {
            busy = false;
            if (r.has("pass")) pass = r.getAsJsonObject("pass");
            unlockShow();
        }, e -> {
            busy = false;
            say(e, true);
        });
    }

    public void devOpenCrate() {
        show = null;
        if (!Rewards.crates.isEmpty()) openCrate(Rewards.crates.get(0), null, null, width / 2f, height / 2f);
    }

    // ------------------------------------------------------------------ input
    @Override
    protected boolean click(double mx, double my, int button) {
        if (show != null) {
            if (closable()) show = null;
            return true;
        }
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
                actions.get(i).run();
                return true;
            }
        }
        typing = false;
        confirmBuy = false;
        confirmDelete = null;
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        if (show != null) return true;
        if (tab == 0) scrollTo += amount > 0 ? -COL * 2 : COL * 2;
        else if (tab == 2 && choices != null) choiceScroll += amount > 0 ? -1 : 1;
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (show != null) {
            if (closable()) show = null;
            return true;
        }
        if (key == Game.ESC) {
            if (typing) typing = false;
            else if (choices != null) {
                choices = null;
                opening = null;
            } else show(parent);
            return true;
        }
        if (tab == 0 && (key == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT || key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT)) {
            scrollTo += key == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT ? COL * 3 : -COL * 3;
            return true;
        }
        if (!typing) return false;
        if (key == Game.ENTER || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            saveOutfit();
            return true;
        }
        if (key == Game.BACKSPACE) {
            if (!input.isEmpty()) input.setLength(input.length() - 1);
            return true;
        }
        return true;
    }

    @Override
    protected boolean type(char c) {
        if (!typing || c < 32) return false;
        if (input.length() < 24) input.append(c);
        return true;
    }
}

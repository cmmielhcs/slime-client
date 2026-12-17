package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.util.Render2D;
import net.slimeclient.wire.ModBrowser;
import net.slimeclient.wire.SlimeWire;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SlimeWire (2.23): every Fabric mod for this Minecraft version from Modrinth and CurseForge – search, click Add and it
 * runs right away, no restart. Jars can still be dropped on the window. The same code on every Minecraft version; the
 * work is done by {@link ModBrowser} and {@link SlimeWire}.
 */
public class SlimeWireScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, AMBER = 0xFFFFC43D, RED = 0xFFFF5D5D, BLUE = 0xFF4DB8FF, CF = 0xFFF16436, MR = 0xFF1BD96A;
    private static final int[] TILE = {0xFF2D7A3A, 0xFF2F5F9E, 0xFF7A3E9E, 0xFF9E6A2F, 0xFF2F8E8E, 0xFF9E2F5A};
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private float open, pulse, flash;
    private long lastNanos;
    private boolean addedTab;
    private int scroll;
    private volatile boolean picking;
    private String message, tip;
    private boolean messageBad;
    private long messageAt;

    // the mod list
    private static ModBrowser.Source source = ModBrowser.Source.MODRINTH;
    private final StringBuilder query = new StringBuilder();
    private boolean typing;
    private long typedAt;
    private String searched;
    private volatile List<ModBrowser.Hit> hits = new ArrayList<>();
    private volatile boolean loading, more;
    private volatile String error;
    private int searchId;
    /** per mod: "…" while adding (with the step), or the outcome */
    private final Map<String, String> status = new HashMap<>();
    private final Map<String, Integer> statusColor = new HashMap<>();
    private final Map<String, Boolean> installed = new HashMap<>();

    public SlimeWireScreen(Screen parent) {
        super("SlimeWire");
        this.parent = parent;
        search(false);
    }

    public static void open(Screen parent) {
        show(new SlimeWireScreen(parent));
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

    // ---------------------------------------------------------------- mod list

    private void search(boolean next) {
        String q = query.toString().trim();
        int id = ++searchId;
        int offset = next ? hits.size() : 0;
        ModBrowser.Source src = source;
        searched = q;
        loading = true;
        error = null;
        if (!next) {
            hits = new ArrayList<>();
            scroll = 0;
        }
        Thread t = new Thread(() -> {
            try {
                List<ModBrowser.Hit> got = ModBrowser.search(src, q, offset);
                minecraft.execute(() -> {
                    if (id != searchId) return;
                    List<ModBrowser.Hit> all = new ArrayList<>(next ? hits : List.of());
                    all.addAll(got);
                    hits = all;
                    more = got.size() >= ModBrowser.PAGE;
                    loading = false;
                });
            } catch (Exception e) {
                minecraft.execute(() -> {
                    if (id != searchId) return;
                    error = (src == ModBrowser.Source.CURSEFORGE ? "CurseForge" : "Modrinth") + " can't be reached right now – try again in a moment";
                    loading = false;
                });
            }
        }, "SlimeWire search");
        t.setDaemon(true);
        t.start();
    }

    private static String key(ModBrowser.Hit h) {
        return h.source() + ":" + h.id();
    }

    private void addMod(ModBrowser.Hit h) {
        String k = key(h);
        if (status.containsKey(k) && status.get(k).endsWith("…")) return;
        status.put(k, "Getting it…");
        statusColor.put(k, BLUE);
        Thread t = new Thread(() -> {
            try {
                List<SlimeWire.Result> rs = ModBrowser.add(h, s -> minecraft.execute(() -> status.put(k, s + "…")));
                minecraft.execute(() -> {
                    SlimeWire.Result main = rs.isEmpty() ? null : rs.get(rs.size() - 1);
                    for (SlimeWire.Result r : rs) if (r.state() == SlimeWire.State.FAILED || r.state() == SlimeWire.State.RESTART) main = r;
                    for (SlimeWire.Result r : rs) if (r.name().equalsIgnoreCase(h.title())) main = r;
                    if (main == null) {
                        status.put(k, "Nothing to add");
                        statusColor.put(k, RED);
                        return;
                    }
                    switch (main.state()) {
                        case LIVE -> { status.put(k, "Running"); statusColor.put(k, ACCENT); GameSound.play(GameSound.S.COIN); flash = 1; }
                        case RESTART -> { status.put(k, "Needs restart"); statusColor.put(k, AMBER); }
                        case ALREADY -> { status.put(k, "Already in"); statusColor.put(k, BLUE); }
                        case FAILED -> { status.put(k, "Not added"); statusColor.put(k, RED); }
                    }
                    say(main.name() + ": " + main.note(), main.state() == SlimeWire.State.FAILED);
                });
            } catch (Exception e) {
                minecraft.execute(() -> {
                    status.put(k, "Not added");
                    statusColor.put(k, RED);
                    String m = e.getMessage();
                    say(h.title() + ": " + (m == null || m.isBlank() ? "the download failed" : m), true);
                });
            }
        }, "SlimeWire add");
        t.setDaemon(true);
        t.start();
    }

    // ---------------------------------------------------------------- jars

    private void add(List<Path> jars) {
        if (jars.isEmpty()) return;
        int[] n = new int[4];
        SlimeWire.install(jars, r -> n[r.state().ordinal()]++);
        flash = 1;
        addedTab = true;
        scroll = 0;
        if (n[0] > 0) GameSound.play(GameSound.S.COIN);
        String s = n[0] > 0 ? n[0] + (n[0] == 1 ? " mod is" : " mods are") + " running now" : "";
        if (n[1] > 0) s += (s.isEmpty() ? "" : " · ") + n[1] + " after a restart";
        if (n[2] + n[3] > 0) s += (s.isEmpty() ? "" : " · ") + (n[2] + n[3]) + " not added";
        say(s, n[0] + n[1] == 0);
    }

    /** The system's file picker, off the render thread so the game keeps drawing. */
    private void pick() {
        if (picking) return;
        picking = true;
        Thread t = new Thread(() -> {
            List<Path> got = new ArrayList<>();
            // LWJGL's tinyfd: shipped with most Minecraft versions, not with all (26.3) – so looked up, not linked
            try {
                Class<?> fd = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs");
                java.lang.reflect.Method open = null;
                for (var m : fd.getMethods())
                    if (m.getName().equals("tinyfd_openFileDialog") && m.getParameterCount() == 5 && m.getParameterTypes()[0] == CharSequence.class) open = m;
                if (open == null) throw new IllegalStateException("no tinyfd");
                String r = (String) open.invoke(null, "SlimeWire – pick mods", null, null, "Minecraft mods (*.jar)", true);
                if (r != null) for (String p : r.split("\\|")) if (!p.isBlank()) got.add(Path.of(p));
            } catch (Throwable e) {
                minecraft.execute(() -> say("The file picker didn't open – drop the files on the window instead", true));
            }
            minecraft.execute(() -> {
                picking = false;
                add(got);
            });
        }, "SlimeWire picker");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        add(paths);
    }

    // ---------------------------------------------------------------- drawing

    private static String fit(String s, float w, float scale) {
        if (s == null) return "";
        if (Gfx.width(s, scale) <= w) return s;
        while (s.length() > 1 && Gfx.width(s + "…", scale) > w) s = s.substring(0, s.length() - 1);
        return s.trim() + "…";
    }

    private static String count(long n) {
        if (n >= 1_000_000) return String.format(java.util.Locale.ROOT, "%.1fM", n / 1e6);
        if (n >= 1_000) return String.format(java.util.Locale.ROOT, "%.0fK", n / 1e3);
        return String.valueOf(n);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 5);
        pulse += dt;
        flash = Math.max(0, flash - dt * 1.5f);
        areas.clear();
        actions.clear();
        // search a moment after typing stops
        if (typedAt > 0 && System.currentTimeMillis() - typedAt > 450) {
            typedAt = 0;
            if (!query.toString().trim().equals(searched)) search(false);
        }

        float w = Math.min(width - 16, 470), h = Math.min(height - 16, 320);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, (0.3f + 0.4f * flash) * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, "Slime", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        Gfx.shadowText(ctx, "Wire", x + 38 + Gfx.width("Slime", 1.25f), y + 9, ACCENT, 1.25f);
        float bw = Gfx.width("BETA", 0.55f) + 8, bx = x + 42 + Gfx.width("SlimeWire", 1.25f);
        Gfx.round(ctx, bx, y + 10, bw, 9, 4, Gfx.alpha(ACCENT, 0.18f));
        Gfx.center(ctx, "BETA", bx + bw / 2, y + 12, ACCENT, 0.55f);
        Gfx.text(ctx, "Add mods while you play", x + 38, y + 22, 0xFF8C9A90, 0.65f);

        // tabs
        String[] tabs = {"Browse", "Added" + (SlimeWire.HISTORY.isEmpty() ? "" : " " + SlimeWire.HISTORY.size())};
        float tx = x + w - 12;
        for (int i = tabs.length - 1; i >= 0; i--) {
            float tw = Gfx.width(tabs[i], 0.75f) + 16;
            tx -= tw;
            boolean on = (i == 1) == addedTab, hv = Gfx.in(mx, my, tx, y + 10, tw, 16);
            Gfx.round(ctx, tx, y + 10, tw, 16, 6, on ? Gfx.alpha(ACCENT, 0.18f) : hv ? 0xFF1A221D : 0xFF121814);
            Gfx.center(ctx, tabs[i], tx + tw / 2, y + 14.5f, on ? ACCENT : 0xFFB8C4BC, 0.75f);
            final boolean toAdded = i == 1;
            hit(tx, y + 10, tw, 16, () -> {
                addedTab = toAdded;
                scroll = 0;
            });
            tx -= 4;
        }

        if (addedTab) drawAdded(ctx, mx, my, x, y, w, h);
        else drawBrowse(ctx, mx, my, x, y, w, h);

        if (message != null && System.currentTimeMillis() - messageAt < 4500) {
            String m = fit(message, w - 60, 0.75f);
            float mw = Gfx.width(m, 0.75f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 44, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
            Gfx.center(ctx, m, x + w / 2, y + h - 39.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.75f);
        }
        if (tip != null && !addedTab) {
            String t = fit(tip, 260, 0.65f);
            float tpw = Gfx.width(t, 0.65f) + 12, tpx = Math.min(mx + 8, width - tpw - 4), tpy = my + 10;
            Gfx.round(ctx, tpx, tpy, tpw, 14, 5, 0xF5161D19);
            Gfx.outline(ctx, tpx, tpy, tpw, 14, 5, 1, 0xFF2E3A33);
            Gfx.text(ctx, t, tpx + 6, tpy + 4, 0xFFE0E8E2, 0.65f);
        }
    }

    private void drawBrowse(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        tip = null;
        float ry = y + 38;
        // Modrinth | CurseForge
        float sx = x + 10;
        for (ModBrowser.Source s : ModBrowser.Source.values()) {
            String label = s == ModBrowser.Source.MODRINTH ? "Modrinth" : "CurseForge";
            int col = s == ModBrowser.Source.MODRINTH ? MR : CF;
            float sw = Gfx.width(label, 0.75f) + 22;
            boolean on = source == s, hv = Gfx.in(mx, my, sx, ry, sw, 20);
            Gfx.round(ctx, sx, ry, sw, 20, 6, on ? Gfx.alpha(col, 0.2f) : hv ? 0xFF1A221D : 0xFF121814);
            if (on) Gfx.outline(ctx, sx, ry, sw, 20, 6, 1, Gfx.alpha(col, 0.7f));
            Gfx.circle(ctx, sx + 9, ry + 10, 3, on ? col : Gfx.alpha(col, 0.5f));
            Gfx.text(ctx, label, sx + 16, ry + 6.5f, on ? 0xFFFFFFFF : 0xFFB8C4BC, 0.75f);
            hit(sx, ry, sw, 20, () -> {
                if (source != s) {
                    source = s;
                    status.clear();
                    search(false);
                }
            });
            sx += sw + 4;
        }
        // search field
        float fx = sx + 4, fw = x + w - 10 - fx;
        Gfx.round(ctx, fx, ry, fw, 20, 6, 0xFF141A16);
        Gfx.outline(ctx, fx, ry, fw, 20, 6, 1, typing ? Gfx.alpha(ACCENT, 0.8f) : 0xFF26302A);
        hit(fx, ry, fw, 20, () -> typing = true);
        boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
        if (query.isEmpty() && !typing) Gfx.text(ctx, "Search mods for " + ModBrowser.minecraft() + "…", fx + 8, ry + 6.5f, 0xFF5C6B61, 0.8f);
        else Gfx.text(ctx, fit(query.toString(), fw - 20, 0.8f) + (caret ? "_" : ""), fx + 8, ry + 6.5f, 0xFFFFFFFF, 0.8f);

        // results
        float top = ry + 28, rowH = 32, bottom = y + h - 30;
        String head = (query.toString().trim().isEmpty() ? "MOST POPULAR" : "RESULTS") + " · FABRIC " + ModBrowser.minecraft();
        Gfx.text(ctx, head, x + 12, top, 0xFF6F7D74, 0.6f);
        top += 10;
        List<ModBrowser.Hit> list = hits;
        int fit = Math.max(1, (int) ((bottom - top) / rowH));
        int rows = list.size() + (more && !list.isEmpty() ? 1 : 0);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows - fit)));
        if (list.isEmpty()) {
            String t = error != null ? error : loading ? "Loading mods…" : "No Fabric mods found for " + ModBrowser.minecraft();
            Gfx.center(ctx, t, x + w / 2, top + 30, error != null ? 0xFFFFB0B0 : 0xFF8C9A90, 0.75f);
            if (loading) {
                for (int i = 0; i < 3; i++) {
                    float a = (float) (0.3 + 0.7 * Math.max(0, Math.sin(pulse * 5 - i * 0.8)));
                    Gfx.circle(ctx, x + w / 2 - 8 + i * 8, top + 46, 2.2f, Gfx.alpha(ACCENT, a));
                }
            }
        }
        for (int i = scroll; i < Math.min(rows, scroll + fit); i++) {
            float yy = top + (i - scroll) * rowH;
            if (i >= list.size()) {
                float lw = 110;
                Gfx.button(ctx, loading ? "Loading…" : "Load more", x + w / 2 - lw / 2, yy + 6, lw, 18, mx, my, ACCENT, false);
                hit(x + w / 2 - lw / 2, yy + 6, lw, 18, () -> { if (!loading) search(true); });
                continue;
            }
            ModBrowser.Hit m = list.get(i);
            String k = key(m);
            boolean hv = Gfx.in(mx, my, x + 10, yy, w - 20, rowH - 4);
            Gfx.round(ctx, x + 10, yy, w - 20, rowH - 4, 7, hv ? 0xFF18201B : 0xFF121814);
            // letter tile
            int tc = TILE[Math.floorMod(m.title().hashCode(), TILE.length)];
            Gfx.round(ctx, x + 15, yy + 3, 22, 22, 6, tc);
            Gfx.center(ctx, m.title().isEmpty() ? "?" : m.title().substring(0, 1).toUpperCase(), x + 26, yy + 10, 0xFFFFFFFF, 1);
            float right = x + w - 16;
            // add button / state
            String st = status.get(k);
            if (st == null && installed.computeIfAbsent(k, kk -> m.installed())) {
                st = "Installed";
                statusColor.put(k, BLUE);
            }
            float abw = st == null ? 44 : Math.max(52, Gfx.width(fit(st, 120, 0.6f), 0.6f) + 14);
            float ax = right - abw;
            if (st == null) {
                Gfx.button(ctx, "Add", ax, yy + 6, abw, 16, mx, my, ACCENT, true);
                hit(ax, yy + 6, abw, 16, () -> addMod(m));
            } else {
                int col = statusColor.getOrDefault(k, BLUE);
                Gfx.round(ctx, ax, yy + 6, abw, 16, 6, Gfx.alpha(col, 0.18f));
                Gfx.center(ctx, fit(st, 120, 0.6f), ax + abw / 2, yy + 10.5f, col, 0.6f);
                if (!st.endsWith("…") && statusColor.getOrDefault(k, 0) == RED) hit(ax, yy + 6, abw, 16, () -> addMod(m));
            }
            String dl = count(m.downloads()) + " downloads";
            float dlw = Gfx.width(dl, 0.6f);
            Gfx.text(ctx, dl, ax - 8 - dlw, yy + 10, 0xFF6F7D74, 0.6f);
            float textW = ax - 16 - dlw - (x + 43);
            // 2.34.1: before adding – does it go in live or does it need a restart?
            ModBrowser.Check chk = st == null || st.endsWith("…") ? ModBrowser.check(m) : null;
            String chip = null;
            int chipCol = 0;
            if (chk != null) switch (chk.state()) {
                case NO -> { chip = "NO RESTART"; chipCol = ACCENT; }
                case NEEDED -> { chip = "NEEDS RESTART"; chipCol = AMBER; }
                case CHECKING -> { chip = "CHECKING…"; chipCol = 0xFF6F7D74; }
                case UNKNOWN -> { }
            }
            float chipW = chip == null ? 0 : Gfx.width(chip, 0.5f) + 8;
            String title = fit(m.title(), textW - (chip == null ? 0 : chipW + 5), 0.8f);
            Gfx.text(ctx, title, x + 43, yy + 4, 0xFFFFFFFF, 0.8f);
            float tw = Gfx.width(title, 0.8f), after = x + 43 + tw + 5;
            if (chip != null) {
                float cy = yy + 3.5f;
                Gfx.round(ctx, after, cy, chipW, 9, 4, Gfx.alpha(chipCol, 0.18f));
                Gfx.center(ctx, chip, after + chipW / 2, cy + 2.2f, chipCol, 0.5f);
                if (Gfx.in(mx, my, after, cy, chipW, 9) && !chk.why().isEmpty()) tip = chk.why();
                after += chipW + 5;
            }
            if (!m.author().isEmpty()) {
                float left = x + 43 + textW - after;
                if (left > 30) Gfx.text(ctx, fit("by " + m.author(), left, 0.55f), after, yy + 5.5f, 0xFF6F7D74, 0.55f);
            }
            Gfx.text(ctx, fit(m.description(), textW, 0.6f), x + 43, yy + 15, 0xFF8C9A90, 0.6f);
        }

        // jars still work
        float fy = y + h - 22;
        Gfx.text(ctx, "Got a .jar? Drop it on this window, or", x + 12, fy + 4, 0xFF5C6B61, 0.6f);
        float cx = x + 14 + Gfx.width("Got a .jar? Drop it on this window, or", 0.6f), cw = 74;
        Gfx.button(ctx, picking ? "Choosing…" : "choose files", cx, fy, cw, 14, mx, my, ACCENT, false);
        hit(cx, fy, cw, 14, this::pick);
        String note = "Hover NEEDS RESTART to see why";
        Gfx.text(ctx, note, x + w - 12 - Gfx.width(note, 0.55f), fy + 4, 0xFF5C6B61, 0.55f);
    }

    private void drawAdded(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        float ly = y + 38;
        Gfx.text(ctx, "THIS SESSION", x + 12, ly, 0xFF6F7D74, 0.6f);
        ly += 10;
        List<SlimeWire.Result> list = new ArrayList<>(SlimeWire.HISTORY);
        float rowH = 26, bottom = y + h - 26;
        int fit = Math.max(1, (int) ((bottom - ly) / rowH));
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - fit)));
        if (list.isEmpty()) Gfx.center(ctx, "Nothing added yet. Mods you add stay in your mods folder, too.", x + w / 2, ly + 20, 0xFF8C9A90, 0.7f);
        for (int i = scroll; i < Math.min(list.size(), scroll + fit); i++) {
            SlimeWire.Result r = list.get(i);
            float ry = ly + (i - scroll) * rowH;
            int col = switch (r.state()) {
                case LIVE -> ACCENT;
                case RESTART -> AMBER;
                case ALREADY -> BLUE;
                case FAILED -> RED;
            };
            boolean hv = Gfx.in(mx, my, x + 10, ry, w - 20, rowH - 4);
            Gfx.round(ctx, x + 10, ry, w - 20, rowH - 4, 6, hv ? 0xFF18201B : 0xFF121814);
            Gfx.round(ctx, x + 10, ry, 3, rowH - 4, 1.5f, col);
            String chip = switch (r.state()) {
                case LIVE -> "LIVE";
                case RESTART -> "NEEDS RESTART";
                case ALREADY -> "ALREADY IN";
                case FAILED -> "NOT ADDED";
            };
            float chw = Gfx.width(chip, 0.55f) + 10;
            Gfx.text(ctx, fit(r.name() + (r.version().isEmpty() ? "" : "  " + r.version()), w - chw - 50, 0.8f), x + 20, ry + 4, 0xFFFFFFFF, 0.8f);
            Gfx.text(ctx, fit(r.note(), w - chw - 50, 0.6f), x + 20, ry + 13, 0xFF8C9A90, 0.6f);
            Gfx.round(ctx, x + w - 16 - chw, ry + 6, chw, 10, 4, Gfx.alpha(col, 0.18f));
            Gfx.center(ctx, chip, x + w - 16 - chw / 2, ry + 8.5f, col, 0.55f);
        }
        Gfx.text(ctx, "Mods that change Minecraft itself (Mixins) are installed and work after the next restart.", x + 12, y + h - 16, 0xFF5C6B61, 0.55f);
    }

    // ---------------------------------------------------------------- dev test (-Pwiretest)

    public void testSearch(String q, boolean curseforge) {
        addedTab = false;
        source = curseforge ? ModBrowser.Source.CURSEFORGE : ModBrowser.Source.MODRINTH;
        query.setLength(0);
        query.append(q);
        search(false);
    }

    public String testAddFirst() {
        if (hits.isEmpty()) return "no hits" + (error == null ? "" : " (" + error + ")");
        addMod(hits.get(0));
        return hits.get(0).title();
    }

    public String testChecks() {
        StringBuilder b = new StringBuilder();
        for (ModBrowser.Hit h : hits) b.append("\n  ").append(h.title()).append(": ").append(ModBrowser.check(h).state()).append(" – ").append(ModBrowser.check(h).why());
        return b.toString();
    }

    public String testStatus() {
        return hits.isEmpty() ? "-" : status.toString();
    }

    // ---------------------------------------------------------------- input

    @Override
    protected boolean click(double mx, double my, int button) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
                typing = false; // the search field's own action turns it back on
                actions.get(i).run();
                return true;
            }
        }
        typing = false;
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        scroll += amount > 0 ? -1 : 1;
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) {
            if (typing) typing = false;
            else show(parent);
            return true;
        }
        if (!typing) {
            // start typing straight away on the Browse tab
            return false;
        }
        if (key == Game.ENTER || key == 335) {
            typedAt = 0;
            search(false);
            typing = false;
            return true;
        }
        if (key == Game.BACKSPACE) {
            if (!query.isEmpty()) query.setLength(query.length() - 1);
            typedAt = System.currentTimeMillis();
            return true;
        }
        return true;
    }

    @Override
    protected boolean type(char c) {
        if (addedTab || c < 32) return false;
        typing = true;
        if (query.length() < 48) query.append(c);
        typedAt = System.currentTimeMillis();
        return true;
    }
}

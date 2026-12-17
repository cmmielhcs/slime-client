package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.slimeclient.net.SlimeNet;

/**
 * Slime+ nametags in chat: every chat line is wrapped so the letters of a styled player's name are
 * recoloured each time the line is drawn – the colours animate just like the nametag above the head.
 */
public final class ChatNames {
    private ChatNames() {}

    /** Name → style for every Slime+ player on the server with a custom nametag. */
    private static Map<String, NametagStyle> names = Map.of();
    /** Bumped whenever {@link #names} changes, so chat lines rescan for names. */
    private static int version;
    private static long lastRefresh;

    /** Called every tick; rebuilds the name list from the tab list about once a second. */
    public static void refresh(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - lastRefresh < 1000) return;
        lastRefresh = now;
        Map<String, NametagStyle> next = new HashMap<>();
        NametagStyle mine = SlimeNet.account.nametagFx != null ? NametagStyle.local(SlimeNet.account.nametagFx) : SlimeNet.account.plus() ? SlimeNet.account.nametag : null;
        if (mine != null) next.put(mc.getUser().getName(), mine);
        if (mc.getConnection() != null) {
            for (PlayerInfo e : mc.getConnection().getOnlinePlayers()) {
                if (Cosmetics.isLocalPlayer(e.getProfile().getId())) continue;
                SlimeNet.Remote r = SlimeNet.remote(e.getProfile().getId());
                if (r != null && r.nametag() != null) next.put(e.getProfile().getName(), r.nametag());
            }
        }
        if (!next.equals(names)) {
            names = next;
            version++;
        }
    }

    public static List<FormattedCharSequence> wrap(List<FormattedCharSequence> lines) {
        List<FormattedCharSequence> out = new ArrayList<>(lines.size());
        for (FormattedCharSequence l : lines) out.add(new Line(l));
        return out;
    }

    /** A single text (a tab list entry) wrapped so its styled names are drawn like the nametag. */
    public static FormattedCharSequence line(Component text) {
        return new Line(text.getVisualOrderText());
    }

    /** True if this is a wrapped line with at least one styled name in it. */
    public static boolean styled(Object text) {
        if (!(text instanceof Line l)) return false;
        if (l.seen != version) l.scan();
        return l.starts.length > 0;
    }

    /** How a draw site puts one piece of text on screen: at (x, y), scaled about its centre. */
    public interface Pieces {
        float width(FormattedCharSequence piece);

        void draw(FormattedCharSequence piece, float x, float y, float scale);
    }

    /**
     * Draws a {@link #styled} line: the plain text in runs, every styled name letter by letter exactly like
     * the nametag above the head – colours, motion (wave, wobble, ...), pop scaling, bold and the chromatic
     * copies. Returns the x where the line ends.
     */
    public static float draw(FormattedCharSequence text, float x, float y, Pieces out) {
        Line l = (Line) text;
        List<Style> sts = new ArrayList<>();
        List<Integer> cps = new ArrayList<>();
        l.base.accept((i, st, cp) -> {
            sts.add(st);
            cps.add(cp);
            return true;
        });
        float t = NametagRenderer.time();
        int runStart = 0;
        for (int p = 0; p < cps.size(); ) {
            int k = l.nameAt(p);
            if (k < 0) {
                p++;
                continue;
            }
            x = run(sts, cps, runStart, p, x, y, out);
            NametagStyle style = l.styles[k];
            int n = l.lens[k];
            for (int i = 0; i < n; i++, p++) {
                Style base = sts.get(p).withBold(style.bold() || sts.get(p).isBold());
                int cp = cps.get(p);
                float[] off = style.offsetAt(i, n, t);
                float lx = x + off[0] + style.glitchShift(i, t), ly = y + off[1], split = style.chromaticSplit(i, t);
                if (split > 0) {
                    out.draw(glyph(base.withColor(NametagStyle.CHROMA_RED & 0xFFFFFF), cp), lx - split, ly, off[2]);
                    out.draw(glyph(base.withColor(NametagStyle.CHROMA_CYAN & 0xFFFFFF), cp), lx + split, ly + split * 0.25f, off[2]);
                }
                FormattedCharSequence g = glyph(base.withColor(style.colorAt(i, n, t) & 0xFFFFFF), cp);
                out.draw(g, lx, ly, off[2]);
                x += out.width(g);
            }
            runStart = p;
        }
        return run(sts, cps, runStart, cps.size(), x, y, out);
    }

    private static float run(List<Style> sts, List<Integer> cps, int from, int to, float x, float y, Pieces out) {
        if (to <= from) return x;
        FormattedCharSequence seg = sink -> {
            for (int i = from; i < to; i++) if (!sink.accept(i - from, sts.get(i), cps.get(i))) return false;
            return true;
        };
        out.draw(seg, x, y, 1);
        return x + out.width(seg);
    }

    private static FormattedCharSequence glyph(Style st, int cp) {
        return sink -> sink.accept(0, st, cp);
    }

    private static boolean nameChar(int cp) {
        return cp == '_' || Character.isLetterOrDigit(cp);
    }

    private static final class Line implements FormattedCharSequence {
        private static final int[] NONE = new int[0];
        private final FormattedCharSequence base;
        private int seen = -1;
        private int[] starts = NONE, lens = NONE;
        private NametagStyle[] styles = new NametagStyle[0];

        Line(FormattedCharSequence base) {
            this.base = base;
        }

        /** Index of the styled name starting at code point {@code p}, or -1. */
        int nameAt(int p) {
            for (int k = 0; k < starts.length; k++) if (starts[k] == p) return k;
            return -1;
        }
        /** Finds whole-word occurrences of styled names in this line (positions in code points). */
        private void scan() {
            seen = version;
            starts = NONE;
            if (names.isEmpty()) return;
            List<Integer> cps = new ArrayList<>();
            base.accept((i, st, cp) -> cps.add(cp));
            List<int[]> found = new ArrayList<>();
            List<NametagStyle> foundStyles = new ArrayList<>();
            for (Map.Entry<String, NametagStyle> n : names.entrySet()) {
                int[] name = n.getKey().codePoints().toArray();
                for (int s = 0; s + name.length <= cps.size(); s++) {
                    boolean match = (s == 0 || !nameChar(cps.get(s - 1))) && (s + name.length == cps.size() || !nameChar(cps.get(s + name.length)));
                    for (int k = 0; match && k < name.length; k++) match = cps.get(s + k) == name[k];
                    if (match) {
                        found.add(new int[]{s, name.length});
                        foundStyles.add(n.getValue());
                    }
                }
            }
            starts = found.stream().mapToInt(a -> a[0]).toArray();
            lens = found.stream().mapToInt(a -> a[1]).toArray();
            styles = foundStyles.toArray(new NametagStyle[0]);
        }

        @Override
        public boolean accept(FormattedCharSink sink) {
            if (seen != version) scan();
            if (starts.length == 0) return base.accept(sink);
            float t = NametagRenderer.time();
            int[] pos = {0};
            return base.accept((idx, st, cp) -> {
                int p = pos[0]++;
                for (int k = 0; k < starts.length; k++) {
                    if (p >= starts[k] && p < starts[k] + lens[k]) {
                        st = st.withColor(styles[k].colorAt(p - starts[k], lens[k], t) & 0xFFFFFF);
                        break;
                    }
                }
                return sink.accept(idx, st, cp);
            });
        }
    }
}

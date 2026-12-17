package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.lyrics.Lyrics;
import net.slimeclient.lyrics.MediaSession;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.List;

/**
 * Spotify Lyrics: the lyrics of the song you are listening to, in sync, floating in the world in front of you, above
 * your head, or on the HUD (like Versefall). The sung part of the line fills in with the highlight colour.
 */
public final class LyricsModule extends HudModule {
    public final Setting.Choice position = add(new Setting.Choice("Where", "Sky", "Sky", "Scattered Words", "Floating", "Above Head", "HUD"));
    public final Setting.Choice show = add(new Setting.Choice("Show", "Word by Word", "Word by Word", "Whole Line"));
    public final Setting.Bool follow = add(new Setting.Bool("Follow View", true));
    public final Setting.Choice skyLock = add(new Setting.Choice("Lock Direction", "Off", "Off", "North", "North East", "East", "South East", "South", "South West", "West", "North West"));
    public final Setting.Bool stay = add(new Setting.Bool("Stay In Place", false));
    public final Setting.Choice look = add(new Setting.Choice("Look", "Lavender", "Lavender", "Dreamy", "Ice", "Royal", "Sunset", "Mint", "Slime", "Custom"));
    public final Setting.Bool matchSky = add(new Setting.Bool("Match Sky Color", true));
    public final Setting.Color textColor = add(new Setting.Color("Text Color", 0xFFFFFFFF, true));
    public final Setting.Color highlight = add(new Setting.Color("Sung Color", 0xFF7CFF6B, true));
    public final Setting.Choice skyFont = add(new Setting.Choice("Lyrics Font", "Poppins", "Poppins", "Montserrat", "Kanit", "Fredoka", "Unbounded", "Bebas Neue", "Pacifico", "Caveat", "Segoe UI Semibold", "Segoe UI", "Segoe UI Black", "Bahnschrift", "Arial Black", "Verdana", "Trebuchet MS", "Tahoma", "Candara", "Corbel", "Constantia", "Cambria", "Georgia", "Palatino Linotype", "Sitka Banner", "Franklin Gothic Medium", "Cascadia Code", "Consolas", "Gabriola", "Ink Free", "MV Boli", "Segoe Script", "Segoe Print", "Comic Sans MS", "Impact"));
    public final Setting.Number skySize = add(new Setting.Number("Lyrics Size", 1, 0.5, 2, 0.05, "x"));
    public final Setting.Number skyHeight = add(new Setting.Number("Sky Height", 30, 8, 70, 1, "°"));
    public final Setting.Number curve = add(new Setting.Number("Curve", 1, 0, 2, 0.1, "x"));
    public final Setting.Number glow = add(new Setting.Number("Glow", 0.6, 0, 1, 0.05, ""));
    public final Setting.Bool island = add(new Setting.Bool("Now Playing Island", true));
    public final Setting.Number spread = add(new Setting.Number("Word Spread", 1, 0.4, 2, 0.1, "x"));
    public final Setting.Bool depth = add(new Setting.Bool("3D Text", true));
    public final Setting.Number distance = add(new Setting.Number("Distance", 4, 2, 10, 0.5, " blocks"));
    public final Setting.Number height = add(new Setting.Number("Height", 0.6, -2, 3, 0.1, " blocks"));
    public final Setting.Number size = add(new Setting.Number("Text Size", 1.4, 0.5, 4, 0.1, "x"));
    public final Setting.Choice font = add(new Setting.Choice("Font", "Default", "Default", "Uniform", "Enchanting", "Illager"));
    public final Setting.Bool shadow = add(new Setting.Bool("Text Shadow", true));
    public final Setting.Bool lineBackground = add(new Setting.Bool("Line Background", true));
    public final Setting.Bool showNext = add(new Setting.Bool("Show Next Line", true));
    public final Setting.Choice animation = add(new Setting.Choice("Animation", "Pop", "Pop", "Fade", "Slide"));
    public final Setting.Bool songInfo = add(new Setting.Bool("Show Song Name", true));
    public final Setting.Bool spotifyOnly = add(new Setting.Bool("Spotify Only", true));
    public final Setting.Number offset = add(new Setting.Number("Timing Offset", 0, -2000, 2000, 50, "ms"));

    private String lastKey = "";
    private int lastLine = -2;
    private long lineAt, songAt;

    public LyricsModule() {
        super("Spotify Lyrics", "Shows the lyrics of the song playing in Spotify, in sync: big in the sky, floating in the world, above your head or on the HUD.",
                false, 0.5f, 0.09f);
        // the colours of the plain HUD elements mean nothing here, and their Text Color looked like this module's own
        settings.removeAll(List.of(chroma, customColors, super.textColor, labelColor, backgroundColor));
        skyFont.fontNames = true;
    }

    private String seenColors, seenLook, seenLock;

    /**
     * What is picked counts: a colour of your own needs the Custom look, a look needs Match Sky Color off and a direction
     * needs Follow View off. Otherwise the choice would do nothing.
     */
    private void applyPicks() {
        String colors = textColor.get() + ":" + textColor.rainbow + ":" + highlight.get() + ":" + highlight.rainbow;
        boolean changed = false;
        if (seenColors != null && !colors.equals(seenColors) && !look.is("Custom")) {
            look.set("Custom");
            changed = true;
        }
        if (seenLook != null && !look.is(seenLook) && matchSky.on()) {
            matchSky.set(false);
            changed = true;
        }
        if (seenLock != null && !skyLock.is(seenLock) && !skyLock.is("Off") && follow.on()) {
            follow.set(false);
            changed = true;
        }
        seenColors = colors;
        seenLook = look.get();
        seenLock = skyLock.get();
        if (changed) net.slimeclient.config.ConfigManager.save();
    }

    /** The way the sky text is locked to, as a view direction. */
    public double lockYaw() {
        return 180 + (skyLock.index() - 1) * 45;
    }

    @Override
    public boolean widePreview() {
        return true;
    }

    @Override
    public void drawPreview(GuiGraphics ctx, float x, float y, float w, float h, float alpha) {
        applyPicks();
        net.slimeclient.lyrics.LyricsPreview.draw(ctx, this, x, y, w, h, alpha);
    }

    @Override
    public void onEnable() {
        MediaSession.start();
    }

    @Override
    public void onDisable() {
        MediaSession.stop();
    }

    /** What to show right now. */
    public record View(String song, float songAlpha, String previous, String current, String next, float progress, float anim) {}

    public View view() {
        MediaSession.Track t = MediaSession.track();
        if (t == null) return null;
        // other players (a video in the browser…) only count when Spotify Only is off
        if (spotifyOnly.on() && !t.app().toLowerCase(java.util.Locale.ROOT).contains("spotify")) return null;
        long now = System.currentTimeMillis();
        String key = t.artist() + "\u0000" + t.title();
        if (!key.equals(lastKey)) {
            lastKey = key;
            songAt = now;
            lastLine = -2;
        }
        String song = "♪ " + t.title() + (t.artist().isBlank() ? "" : "  —  " + t.artist());
        float songAlpha = songInfo.on() ? Math.max(0, Math.min(1, (6000 - (now - songAt)) / 800f)) : 0;
        List<Lyrics.Line> lines = Lyrics.get(t);
        if (lines == null || lines.isEmpty()) return new View(song, songInfo.on() ? 1 : 0, "", lines == null ? "…" : "", "", 0, 1);
        long pos = MediaSession.position() + Math.round(offset.get());
        int i = -1;
        for (int k = 0; k < lines.size(); k++) if (lines.get(k).timeMs() <= pos) i = k;
        if (i != lastLine) {
            lastLine = i;
            lineAt = now;
        }
        String cur = i >= 0 ? lines.get(i).text() : "";
        String prev = i >= 1 ? lines.get(i - 1).text() : "";
        String next = i + 1 < lines.size() ? lines.get(i + 1).text() : "";
        long start = i >= 0 ? lines.get(i).timeMs() : 0, end = i + 1 < lines.size() ? lines.get(i + 1).timeMs() : start + 4000;
        float progress = Math.max(0, Math.min(1, (pos - start) / Math.max(1f, singTime(cur, end - start))));
        return new View(song, songAlpha, prev, cur, next, progress, Math.min(1, (now - lineAt) / 350f));
    }

    /**
     * One sung word: its line and place in it, seconds since it was sung ({@code age}), and for the previous line
     * seconds since the next line began ({@code out}, -1 while its line is current).
     */
    public record Word(String text, String full, int line, int index, int count, float age, float out) {}

    /**
     * The words of the current line that have been sung so far, and the previous line's words while they fade away.
     * LRC only times whole lines, so each word gets a share of its line's time by its length.
     */
    public List<Word> words() {
        List<Word> out = new java.util.ArrayList<>();
        MediaSession.Track t = MediaSession.track();
        if (t == null || (spotifyOnly.on() && !t.app().toLowerCase(java.util.Locale.ROOT).contains("spotify"))) return out;
        List<Lyrics.Line> lines = Lyrics.get(t);
        if (lines == null || lines.isEmpty()) return out;
        // a word starts fading in a moment early, so it is fully there when it is sung
        long pos = MediaSession.position() + Math.round(offset.get()) + WORD_LEAD_MS;
        int i = -1;
        for (int k = 0; k < lines.size(); k++) if (lines.get(k).timeMs() <= pos) i = k;
        if (!show.is("Whole Line")) return single(lines, i, pos);
        for (int li = Math.max(0, i - 1); li <= i; li++) {
            String text = lines.get(li).text().trim();
            String[] ws = net.slimeclient.lyrics.Words.split(text).toArray(new String[0]);
            if (ws.length == 0 || ws[0].isEmpty()) continue;
            long start = lines.get(li).timeMs(), end = li + 1 < lines.size() ? lines.get(li + 1).timeMs() : start + 4000;
            float total = 0;
            for (String w : ws) total += weight(w);
            float acc = 0, dur = singTime(text, end - start);
            float since = li < i ? (pos - lines.get(i).timeMs()) / 1000f : -1;
            if (since > 0.8f) continue;
            for (int k = 0; k < ws.length; k++) {
                long at = start + (long) (dur * acc / total);
                acc += weight(ws[k]);
                if (at > pos) break;
                out.add(new Word(ws[k], text, li, k, ws.length, (pos - at) / 1000f, since));
            }
        }
        return out;
    }

    /**
     * Word by Word: only the word being sung. Each word counts as a line of its own, so it gets its own place and fades
     * by itself; it goes when the next one comes, and the last word of a line stays a moment longer.
     */
    private List<Word> single(List<Lyrics.Line> lines, int i, long pos) {
        List<Word> out = new java.util.ArrayList<>();
        for (int li = Math.max(0, i - 1); li <= i; li++) {
            String text = lines.get(li).text().trim();
            String[] ws = net.slimeclient.lyrics.Words.split(text).toArray(new String[0]);
            if (ws.length == 0 || ws[0].isEmpty()) continue;
            long start = lines.get(li).timeMs(), end = li + 1 < lines.size() ? lines.get(li + 1).timeMs() : start + 4000;
            float total = 0;
            for (String w : ws) total += weight(w);
            float acc = 0, dur = singTime(text, end - start);
            for (int k = 0; k < ws.length; k++) {
                long at = start + (long) (dur * acc / total);
                acc += weight(ws[k]);
                if (at > pos) break;
                long next = start + (long) (dur * acc / total), gone = k + 1 < ws.length ? next : Math.min(end, next + WORD_HOLD_MS), over = pos - gone;
                if (over > WORD_FADE_MS) continue;
                // the renderers count 0.42 seconds in and 0.8 out; a single word has to be quicker
                out.add(new Word(ws[k], ws[k], li * WORD_STEP + k, 0, 1, (pos - at) / 500f, over < 0 ? -1 : 0.8f * over / WORD_FADE_MS));
            }
        }
        return out;
    }

    /** {@link #view()} for the plain places: with Word by Word, just the word being sung. */
    public View shown() {
        View v = view();
        if (v == null || show.is("Whole Line") || v.current().equals("…")) return v;
        Word now = null;
        for (Word w : words()) if (w.out() < 0) now = w;
        return new View(v.song(), v.songAlpha(), "", now == null ? "" : now.text(), "", 1, now == null ? 1 : Math.min(1, now.age() / 0.35f));
    }

    /** The single words that come up soon, to have them drawn before they are sung. */
    public List<String> coming(View v) {
        String text = (v.current() + " " + v.next()).trim();
        return text.isEmpty() ? List.of() : net.slimeclient.lyrics.Words.split(text);
    }

    private static final long WORD_LEAD_MS = 90, WORD_HOLD_MS = 500, WORD_FADE_MS = 130;
    /** Word by Word: the number a word's line is counted by, so a word's "line" is its real line times this plus its place. */
    public static final int WORD_STEP = 1000;

    /**
     * How long a line is actually sung. LRC only says when the next line starts – after a pause or an instrumental
     * that can be far away, and spreading the words over all of it made them come too slowly. So the time follows the
     * line's syllables (about a quarter second each, like normal singing) and stays inside the gap to the next line.
     */
    static float singTime(String line, long gap) {
        int syl = 0;
        for (String w : net.slimeclient.lyrics.Words.split(line)) syl += syllables(w);
        float sung = 250f * syl + 150;
        return Math.max(1, Math.min(gap * 0.88f, Math.max(gap * 0.35f, sung)));
    }

    /** A word's share of its line: its syllables (sung words take time by syllables, not by letters), plus a short gap. */
    private static float weight(String w) {
        return syllables(w) + 0.35f;
    }

    /** Vowel groups, at least one: "lyrics" 2, "the" 1, "beautiful" 3. */
    static int syllables(String w) {
        // Japanese, Chinese, Thai: by their sounds (a kana each, two for a kanji), vowels mean nothing there
        if (net.slimeclient.lyrics.Words.dense(w)) return net.slimeclient.lyrics.Words.units(w);
        int n = 0;
        boolean vowel = false;
        String s = w.toLowerCase(java.util.Locale.ROOT);
        for (int k = 0; k < s.length(); k++) {
            boolean v = "aeiouyäöüàáâèéêìíîòóôùúû".indexOf(s.charAt(k)) >= 0;
            if (v && !vowel) n++;
            vowel = v;
        }
        if (n > 1 && s.endsWith("e") && !s.endsWith("le")) n--; // a silent e
        return Math.max(1, n);
    }

    public ResourceLocation fontId() {
        return switch (font.get()) {
            case "Uniform" -> ResourceLocation.withDefaultNamespace("uniform");
            case "Enchanting" -> ResourceLocation.withDefaultNamespace("alt");
            case "Illager" -> ResourceLocation.withDefaultNamespace("illageralt");
            default -> ResourceLocation.withDefaultNamespace("default");
        };
    }

    public MutableComponent styled(String s) {
        FontDescription f = new FontDescription.Resource(fontId());
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    /** Scale and vertical offset of the current line for the chosen animation, {@code t} 0..1. */
    public float[] animate(float t) {
        float e = 1 - (float) Math.pow(1 - t, 3);
        return switch (animation.get()) {
            case "Fade" -> new float[]{1, 0, e};
            case "Slide" -> new float[]{1, (1 - e) * 10, e};
            default -> {
                float c1 = 1.7f, c3 = c1 + 1, back = 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
                yield new float[]{0.7f + 0.3f * back, 0, e};
            }
        };
    }

    // ------------------------------------------------------------------ HUD
    @Override
    public float width() {
        return position.is("HUD") ? 240 : ISLAND_W;
    }

    @Override
    public float height() {
        return position.is("HUD") ? 46 : ISLAND_H;
    }

    @Override
    public void draw(GuiGraphics ctx, boolean editing) {
        if (!position.is("HUD")) {
            if (island.on() || editing) island(ctx, editing);
            return;
        }
        View v = shown();
        if (v == null && editing) v = new View("♪ Song  —  Artist", 1, "", "These are the lyrics", "of the song you hear", 0.45f, 1);
        if (v == null) return;
        var font = mc.font;
        float w = width();
        if (background.on()) panel(ctx, w, height());
        if (v.songAlpha() > 0.01f) ctx.drawString(font, styled(v.song()), 6, 4, Render2D.textAlpha(0xFFB8C2BC, v.songAlpha()), shadow.on());
        float[] an = animate(v.anim());
        Component cur = styled(v.current());
        int cw = font.width(cur);
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(w / 2f, 22 + an[1]);
        m.scale(an[0], an[0]);
        int x0 = -cw / 2;
        ctx.drawString(font, cur, x0, 0, Render2D.textAlpha(textColor.argb(), an[2]), shadow.on());
        int sung = Math.round(v.progress() * v.current().length());
        if (sung > 0) ctx.drawString(font, styled(v.current().substring(0, sung)), x0, 0, Render2D.textAlpha(highlight.argb(), an[2]), shadow.on());
        m.popMatrix();
        if (showNext.on() && !v.next().isEmpty()) {
            Component nx = styled(v.next());
            ctx.drawString(font, nx, (int) (w / 2f - font.width(nx) / 2f), 34, Render2D.textAlpha(textColor.argb(), 0.45f), shadow.on());
        }
    }

    // ------------------------------------------------------------------ now playing island
    private static final float ISLAND_W = 210, ISLAND_H = 30;
    private float bars;

    /** A pill with the cover, the sung line filling in, and a little waveform. */
    private void island(GuiGraphics ctx, boolean editing) {
        View v = shown();
        if (v == null && editing) v = new View("Song", 1, "", "These are the lyrics", "", 0.45f, 1);
        if (v == null) return;
        MediaSession.Track t = MediaSession.track();
        float w = ISLAND_W, h = ISLAND_H, r = h / 2;
        Render2D.glass(ctx, 0, 0, w, h, r, 1, true);
        float art = h - 8, ax = 5, ay = 4;
        ResourceLocation cover = net.slimeclient.lyrics.LyricsTextures.cover();
        if (cover != null) {
            int s = net.slimeclient.lyrics.LyricsTextures.coverSize();
            Render2D.texture(ctx, cover, ax, ay, art, art, 0, 0, s, s, s, s, 1);
        } else {
            Render2D.roundRect(ctx, ax, ay, art, art, 6, Render2D.ACCENT);
            Render2D.centeredText(ctx, "♪", ax + art / 2, ay + 7.5f, 0xFF10140F, 1, false);
        }
        float tx = ax + art + 7, wave = 26, room = w - tx - wave - 8;
        String title = t == null ? "Song" : t.title();
        Render2D.text(ctx, fit(title, room / 0.62f), tx, 6, Render2D.textAlpha(Render2D.SUBTEXT, 1), 0.62f, false);
        String cur = v.current().isBlank() ? (t == null || t.artist().isBlank() ? "♪" : t.artist()) : v.current();
        String line = fit(cur, room / 0.8f);
        Render2D.text(ctx, line, tx, 15, Render2D.textAlpha(Render2D.TEXT, 0.5f), 0.8f, false);
        int sung = Math.min(line.length(), Math.round(v.progress() * line.length()));
        if (sung > 0 && !v.current().isBlank()) Render2D.text(ctx, line.substring(0, sung), tx, 15, Render2D.textAlpha(Render2D.TEXT, 1), 0.8f, false);
        bars = (float) (System.currentTimeMillis() % 100000L) / 1000f;
        boolean moving = net.slimeclient.lyrics.MediaSession.playing();
        for (int i = 0; i < 5; i++) {
            float n = moving ? 0.5f + 0.5f * (float) Math.sin(bars * (4.1f + i * 1.3f) + i * 1.9f) * (float) Math.sin(bars * 2.3f + i) : 0.12f;
            float bh = 3 + 11 * Math.abs(n), bx = w - wave - 3 + i * 4.2f;
            Render2D.roundRect(ctx, bx, h / 2 - bh / 2, 2.2f, bh, 1.1f, Render2D.ACCENT);
        }
    }

    private String fit(String s, float room) {
        if (mc.font.width(s) <= room) return s;
        while (s.length() > 1 && mc.font.width(s + "...") > room) s = s.substring(0, s.length() - 1);
        return s.trim() + "...";
    }
}

package net.slimeclient.lyrics;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cuts a lyrics line into the words that are sung one after another. Most languages put spaces between words; Japanese,
 * Chinese and Thai do not, so a line of those would be one long "word". Their lines are cut into short pieces instead:
 * kanji with the kana that follow them (駆け, 夜に), kana in groups of up to three, Thai by its dictionary.
 * The cuts depend only on the text around them, so a part of a line is cut exactly like the whole line.
 */
public final class Words {
    private Words() {}

    private static final int OTHER = 0, HAN = 1, HIRA = 2, KATA = 3, THAI = 4, MARK = 5, KOR = 6;

    private static int kind(int cp) {
        Character.UnicodeScript s;
        try {
            s = Character.UnicodeScript.of(cp);
        } catch (IllegalArgumentException e) {
            return OTHER;
        }
        if (cp == 0x30FC) return KATA; // ー
        if (cp == 0x3005) return HAN; // 々
        return switch (s) {
            case HAN -> HAN;
            case HIRAGANA -> HIRA;
            case KATAKANA -> KATA;
            case THAI, LAO, KHMER, MYANMAR, TIBETAN -> THAI;
            case HANGUL -> KOR;
            default -> Character.isLetterOrDigit(cp) ? OTHER : MARK;
        };
    }

    /** True when the text has letters counted by sound rather than by vowels (Japanese, Chinese, Thai, Korean). */
    public static boolean dense(String text) {
        return text.codePoints().anyMatch(cp -> {
            int k = kind(cp);
            return k == HAN || k == HIRA || k == KATA || k == THAI || k == KOR;
        });
    }

    /** The words of a line, in order (none for an empty line). */
    public static List<String> split(String text) {
        // 2.38: the lyrics HUD asks for the same few lines every frame – remember them
        List<String> known = SPLIT.get(text);
        if (known != null) return known;
        List<String> made = java.util.Collections.unmodifiableList(splitNow(text));
        if (SPLIT.size() > 128) SPLIT.clear();
        SPLIT.put(text, made);
        return made;
    }

    private static final java.util.Map<String, List<String>> SPLIT = new java.util.concurrent.ConcurrentHashMap<>();

    private static List<String> splitNow(String text) {
        List<String> out = new ArrayList<>();
        for (int[] s : spans(text)) out.add(text.substring(s[0], s[1]));
        return out;
    }

    /** Where each word of {@code text} starts and ends (end exclusive). */
    public static List<int[]> spans(String text) {
        List<int[]> out = new ArrayList<>();
        int i = 0, n = text.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(text.charAt(i))) i++;
            if (i >= n) break;
            int end = i;
            while (end < n && !Character.isWhitespace(text.charAt(end))) end++;
            String piece = text.substring(i, end);
            if (dense(piece)) for (int[] s : cut(piece)) out.add(new int[]{i + s[0], i + s[1]});
            else out.add(new int[]{i, end});
            i = end;
        }
        return out;
    }

    /** A piece without spaces, cut into words. */
    private static List<int[]> cut(String p) {
        // runs of one kind of letter; marks and punctuation stay with the letter before them
        List<int[]> runs = new ArrayList<>(); // {start, end, kind}
        for (int i = 0; i < p.length(); ) {
            int cp = p.codePointAt(i), k = kind(cp), len = Character.charCount(cp);
            int type = Character.getType(cp);
            boolean attach = k == MARK || cp == 0x30FC || type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                    || (cp >= 0x3041 && "ぁぃぅぇぉゃゅょゎァィゥェォャュョヮ".indexOf(cp) >= 0 && !runs.isEmpty());
            int[] last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
            if (last != null && (last[2] == k || attach)) last[1] = i + len;
            else runs.add(new int[]{i, i + len, k == MARK ? OTHER : k});
            i += len;
        }
        List<int[]> tokens = new ArrayList<>(); // {start, end, kind}
        for (int[] r : runs) {
            if (r[2] == THAI) {
                BreakIterator b = BreakIterator.getWordInstance(Locale.forLanguageTag("th"));
                String s = p.substring(r[0], r[1]);
                b.setText(s);
                int from = b.first();
                for (int to = b.next(); to != BreakIterator.DONE; from = to, to = b.next())
                    if (!s.substring(from, to).isBlank()) tokens.add(new int[]{r[0] + from, r[0] + to, THAI});
            } else if (r[2] == OTHER || r[2] == KOR) {
                tokens.add(r);
            } else {
                // kanji one by one, kana in even groups of two or three (small kana and marks never start a piece);
                // the longer groups come first, so the end of a run is always cut the same way as the whole run
                int units = 0;
                for (int i = r[0]; i < r[1]; ) {
                    units++;
                    i += Character.charCount(p.codePointAt(i));
                    while (i < r[1] && glued(p.codePointAt(i))) i += Character.charCount(p.codePointAt(i));
                }
                int groups = r[2] == HAN ? units : (units + 2) / 3, at = r[0], made = 0;
                while (at < r[1]) {
                    int size = r[2] == HAN ? 1 : units / groups + (made < units % groups ? 1 : 0);
                    made++;
                    int to = at, count = 0;
                    while (to < r[1] && count < size) {
                        to += Character.charCount(p.codePointAt(to));
                        count++;
                        while (to < r[1] && glued(p.codePointAt(to))) to += Character.charCount(p.codePointAt(to));
                    }
                    tokens.add(new int[]{at, to, r[2]});
                    at = to;
                }
            }
        }
        // kana right after a kanji is sung with it: 駆 + け, 夜 + に
        List<int[]> out = new ArrayList<>();
        for (int[] t : tokens) {
            int[] last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && last[2] == HAN && t[2] == HIRA && (last[1] - last[0]) == 1 && t[1] - t[0] <= 3) {
                last[1] = t[1];
                last[2] = HIRA + 10; // merged: nothing more joins it
            } else out.add(t);
        }
        List<int[]> spans = new ArrayList<>();
        for (int[] t : out) spans.add(new int[]{t[0], t[1]});
        return spans;
    }

    private static boolean glued(int cp) {
        int type = Character.getType(cp);
        return "ぁぃぅぇぉゃゅょゎァィゥェォャュョヮー々、。！？・…」』）".indexOf(cp) >= 0 || type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK || (!Character.isLetterOrDigit(cp) && !Character.isWhitespace(cp) && kind(cp) == MARK);
    }

    /** How many notes a word takes: a kana or Hangul block each, two for a kanji, a Thai syllable about every three letters. */
    public static int units(String w) {
        int n = 0, thai = 0;
        for (int i = 0; i < w.length(); ) {
            int cp = w.codePointAt(i);
            i += Character.charCount(cp);
            int k = kind(cp);
            if (k == HAN) n += 2;
            else if ((k == HIRA || k == KATA) && "ぁぃぅぇぉゃゅょゎァィゥェォャュョヮ".indexOf(cp) < 0) n++;
            else if (k == THAI) thai++;
            else if (k == KOR) n++; // a Hangul block is one sung syllable
        }
        return Math.max(1, n + (thai + 2) / 3);
    }
}

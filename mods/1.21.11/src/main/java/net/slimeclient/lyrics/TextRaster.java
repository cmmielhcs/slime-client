package net.slimeclient.lyrics;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.text.AttributedString;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws one line of lyrics into pixels. Letters the chosen font does not have (Japanese, Chinese, Korean, Thai,
 * Arabic, emoji …) are drawn with a font of the PC that has them, so no line turns into empty boxes.
 */
public final class TextRaster {
    private TextRaster() {}

    /** White text in the alpha channel; where each word starts and ends. */
    public record Result(int width, int height, int[] alpha, float[] starts, float[] ends) {}

    /** Windows fonts that have the letters the bundled ones lack, in the order they are tried. */
    private static final String[] FALLBACKS = {"Yu Gothic UI", "Yu Gothic", "Meiryo UI", "Meiryo", "MS Gothic", "Microsoft YaHei UI",
            "Microsoft YaHei", "Microsoft JhengHei UI", "Malgun Gothic", "Leelawadee UI", "Nirmala UI", "Segoe UI", "Segoe UI Symbol",
            "Segoe UI Emoji", "Arial Unicode MS", "Noto Sans CJK JP", "Noto Sans JP", "Noto Sans", Font.DIALOG};
    private static final Map<Float, Font[]> SIZED = new ConcurrentHashMap<>();
    private static Set<String> installed;

    private static synchronized Set<String> installed() {
        if (installed == null) {
            installed = new HashSet<>();
            try {
                installed.addAll(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            } catch (Throwable ignored) {
            }
            installed.add(Font.DIALOG);
        }
        return installed;
    }

    private static Font[] fallbacks(float size) {
        return SIZED.computeIfAbsent(size, s -> Arrays.stream(FALLBACKS).filter(installed()::contains)
                .map(n -> new Font(n, Font.PLAIN, 1).deriveFont(s)).toArray(Font[]::new));
    }

    /** The first font that can draw {@code cp}: the chosen one, else a fallback (Korean first tries Malgun Gothic). */
    private static Font pick(Font main, int cp) {
        if (main.canDisplay(cp)) return main;
        Font[] fb = fallbacks(main.getSize2D());
        if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HANGUL)
            for (Font f : fb) if (f.getFamily().startsWith("Malgun") && f.canDisplay(cp)) return f;
        for (Font f : fb) if (f.canDisplay(cp)) return f;
        return main;
    }

    private static TextLayout layout(String text, Font main, FontRenderContext frc) {
        AttributedString as = new AttributedString(text);
        as.addAttribute(TextAttribute.FONT, main);
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i), len = Character.charCount(cp);
            if (!Character.isWhitespace(cp)) {
                Font f = pick(main, cp);
                if (f != main) {
                    // the whole run of letters that need the same fallback in one go
                    int end = i + len;
                    while (end < text.length()) {
                        int c2 = text.codePointAt(end);
                        if (!Character.isWhitespace(c2) && pick(main, c2) != f) break;
                        end += Character.charCount(c2);
                    }
                    as.addAttribute(TextAttribute.FONT, f, i, end);
                    i = end;
                    continue;
                }
            }
            i += len;
        }
        return new TextLayout(as.getIterator(), frc);
    }

    /**
     * {@code bold}: how much a thin font is thickened, in parts of its size. Lines wider than about 3900 pixels shrink,
     * so the texture stays within what every graphics card takes.
     */
    public static Result draw(String text, Font font, float bold, int fontPx, int pad) {
        if (text.isEmpty()) text = " ";
        FontRenderContext frc = new FontRenderContext(null, true, true);
        TextLayout layout = layout(text, font, frc);
        double full = layout.getAdvance();
        if (full > 3900) {
            font = font.deriveFont((float) (fontPx * 3900 / full));
            layout = layout(text, font, frc);
            full = layout.getAdvance();
        }
        int width = (int) Math.ceil(full) + pad * 2 + 8, height = fontPx + fontPx / 2 + pad * 2;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(Color.WHITE);
        float baseline = pad + fontPx * 1.02f;
        layout.draw(g, pad, baseline);
        if (bold > 0) {
            g.setStroke(new BasicStroke(font.getSize2D() * bold, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(layout.getOutline(AffineTransform.getTranslateInstance(pad, baseline)));
        }
        g.dispose();
        int[] alpha = image.getRGB(0, 0, width, height, null, 0, width);
        for (int i = 0; i < alpha.length; i++) alpha[i] = alpha[i] >>> 24 << 24 | 0xFFFFFF;

        List<int[]> spans = Words.spans(text);
        float[][] words = new float[spans.size()][];
        for (int i = 0; i < words.length; i++) {
            int[] s = spans.get(i);
            Rectangle2D r = layout.getLogicalHighlightShape(s[0], s[1]).getBounds2D();
            words[i] = new float[]{pad + (float) r.getMinX(), pad + (float) r.getMaxX()};
        }
        float[] starts = new float[words.length], ends = new float[words.length];
        for (int i = 0; i < starts.length; i++) {
            // each word owns the space around it, so its glow is not cut off; the outer words own the margins
            starts[i] = i == 0 ? 0 : (words[i - 1][1] + words[i][0]) / 2;
            ends[i] = i == starts.length - 1 ? width : (words[i][1] + words[i + 1][0]) / 2;
        }
        return new Result(width, height, alpha, starts, ends);
    }
}

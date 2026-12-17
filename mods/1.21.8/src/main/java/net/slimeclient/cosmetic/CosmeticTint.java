package net.slimeclient.cosmetic;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Cosmetic Colors: a cosmetic in a colour of your choice. Its textures are recoloured once (the average colour becomes the
 * chosen one, the shading stays) and kept; other players see your colours through the Slime server.
 */
public final class CosmeticTint {
    private CosmeticTint() {}

    /** The cosmetic types that can be recoloured, by their key. */
    public static final String[] TYPES = {"cape", "shield", "wings", "bandana", "companion", "aura"};
    private static final ResourceLocation[] FAILED = new ResourceLocation[0];
    private static final Map<String, ResourceLocation[]> CACHE = new HashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> ORIGINAL = new HashMap<>();

    /** The texture a recoloured texture was made from (shaped shields are found by their texture). */
    public static ResourceLocation original(ResourceLocation tex) {
        ResourceLocation o = ORIGINAL.get(tex);
        return o == null ? tex : o;
    }

    /** The cosmetic in colour {@code rgb} (0 = as it is). */
    public static Cosmetics.Entry tint(Cosmetics.Entry e, int rgb) {
        if (e == null || rgb == 0 || "none".equals(e.id())) return e;
        rgb &= 0xFFFFFF;
        String key = e.type().key + "/" + e.id() + "/" + Integer.toHexString(rgb);
        ResourceLocation[] tex = CACHE.get(key);
        if (tex == null) {
            tex = make(e, rgb);
            CACHE.put(key, tex);
        }
        if (tex == FAILED) return e;
        return new Cosmetics.Entry(e.type(), e.id(), e.name(), e.rarity(), 0xFF000000 | rgb, e.price(), e.glow(), e.frames(), tex,
                e.scale(), e.kind(), e.hover(), e.sheer(), e.set(), e.icon(), e.frameMs(), e.variantOf(), e.version(), e.ownedWith());
    }

    private static ResourceLocation[] make(Cosmetics.Entry e, int rgb) {
        try {
            ResourceLocation[] src = e.textures();
            BufferedImage[] imgs = new BufferedImage[src.length];
            for (int i = 0; i < src.length; i++) {
                try (InputStream in = CosmeticTint.class.getResourceAsStream("/assets/" + src[i].getNamespace() + "/" + src[i].getPath())) {
                    if (in == null) return FAILED;
                    imgs[i] = ImageIO.read(in);
                }
            }
            // the average colour of the coloured pixels of the first picture
            double sSum = 0, vSum = 0;
            int n = 0;
            float[] hsb = new float[3];
            BufferedImage first = imgs[0];
            for (int y = 0; y < first.getHeight(); y++) for (int x = 0; x < first.getWidth(); x++) {
                int c = first.getRGB(x, y);
                if ((c >>> 24) < 16) continue;
                java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, hsb);
                if (hsb[1] < 0.12f) continue;
                sSum += hsb[1];
                vSum += hsb[2];
                n++;
            }
            if (n == 0) return FAILED;
            float sMean = (float) (sSum / n), vMean = (float) (vSum / n);
            java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, hsb);
            float th = hsb[0], ts = hsb[1], tv = hsb[2];
            ResourceLocation[] out = new ResourceLocation[src.length];
            for (int i = 0; i < imgs.length; i++) {
                BufferedImage img = imgs[i];
                BufferedImage dst = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                float[] p = new float[3];
                for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
                    int c = img.getRGB(x, y);
                    int a = c >>> 24;
                    if (a == 0) {
                        dst.setRGB(x, y, 0);
                        continue;
                    }
                    java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, p);
                    if (p[1] < 0.12f) {
                        dst.setRGB(x, y, c);
                        continue;
                    }
                    float s = Math.min(1, p[1] * ts / Math.max(0.05f, sMean));
                    float v = Math.min(1, p[2] * tv / Math.max(0.05f, vMean));
                    dst.setRGB(x, y, (a << 24) | (java.awt.Color.HSBtoRGB(th, s, v) & 0xFFFFFF));
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                ImageIO.write(dst, "png", bytes);
                String name = ("tint_" + e.type().key + "_" + e.id() + "_" + i + "_" + Integer.toHexString(rgb)).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
                ResourceLocation id = SkinChanger.register(name, bytes.toByteArray());
                if (id == null) return FAILED;
                ORIGINAL.put(id, src[i]);
                out[i] = id;
            }
            return out;
        } catch (Exception ex) {
            SlimeClient.LOG.warn("Could not recolour {}", e.id(), ex);
            return FAILED;
        }
    }

    // ------------------------------------------------------------------ whose colours

    /** Your colour for a cosmetic type, or 0. */
    public static int mine(String type) {
        var m = ModuleManager.COSMETIC_COLORS;
        return m == null || !m.isEnabled() ? 0 : m.color(type);
    }

    /** Your colours for the Slime server ("" removes one). */
    public static JsonObject myColorsJson() {
        JsonObject o = new JsonObject();
        for (String t : TYPES) {
            int c = mine(t);
            o.addProperty(t, c == 0 ? "" : String.format(Locale.ROOT, "#%06X", c & 0xFFFFFF));
        }
        return o;
    }

    /** What a player wears, in their colours, without what you chose not to see. */
    public static Cosmetics.Look remote(UUID uuid, Cosmetics.Look l, Map<String, Integer> colors) {
        if (l == null) return null;
        if (colors != null && !colors.isEmpty()) {
            l = new Cosmetics.Look(tint(l.cape(), colors.getOrDefault("cape", 0)), tint(l.shield(), colors.getOrDefault("shield", 0)),
                    tint(l.wings(), colors.getOrDefault("wings", 0)), tint(l.bandana(), colors.getOrDefault("bandana", 0)),
                    tint(l.companion(), colors.getOrDefault("companion", 0)), l.death(), tint(l.aura(), colors.getOrDefault("aura", 0)),
                    l.capeOnElytra(), l.companionLeft(), l.plus());
        }
        var v = ModuleManager.COSMETIC_VISIBILITY;
        return v == null || !v.isEnabled() ? l : v.filter(uuid, l);
    }

    /** Your own look in your colours. */
    public static Cosmetics.Look own(Cosmetics.Look l) {
        if (mine("cape") == 0 && mine("shield") == 0 && mine("wings") == 0 && mine("bandana") == 0 && mine("companion") == 0 && mine("aura") == 0) return l;
        return new Cosmetics.Look(tint(l.cape(), mine("cape")), tint(l.shield(), mine("shield")), tint(l.wings(), mine("wings")),
                tint(l.bandana(), mine("bandana")), tint(l.companion(), mine("companion")), l.death(), tint(l.aura(), mine("aura")),
                l.capeOnElytra(), l.companionLeft(), l.plus());
    }

    /** Colours from the Slime server's player data ({"cape": "#RRGGBB", ...}). */
    public static Map<String, Integer> parse(JsonObject p) {
        Map<String, Integer> out = new HashMap<>();
        if (p == null || !p.has("colors") || !p.get("colors").isJsonObject()) return out;
        JsonObject c = p.getAsJsonObject("colors");
        for (String t : TYPES) {
            try {
                if (!c.has(t) || c.get(t).isJsonNull()) continue;
                String s = c.get(t).getAsString();
                if (s.length() == 7 && s.charAt(0) == '#') out.put(t, 0xFF000000 | Integer.parseInt(s.substring(1), 16));
            } catch (Exception ignored) {
            }
        }
        return out;
    }
}

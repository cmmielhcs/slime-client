package net.slimeclient.replay;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Replay thumbnails (2.32): the last frame when recording stops, small, as PNG – and as textures for the list. */
public final class ReplayThumbs {
    private ReplayThumbs() {}

    public static final int W = 320, H = 180;

    /** A frame, cut to 16:9 and made small. */
    public static byte[] png(NativeImage img) throws IOException {
        int iw = img.getWidth(), ih = img.getHeight();
        int cw = iw, ch = iw * 9 / 16;
        if (ch > ih) {
            ch = ih;
            cw = ih * 16 / 9;
        }
        int ox = (iw - cw) / 2, oy = (ih - ch) / 2;
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                // average a little block for a smooth picture
                int sx0 = ox + x * cw / W, sy0 = oy + y * ch / H, sx1 = Math.max(sx0 + 1, ox + (x + 1) * cw / W), sy1 = Math.max(sy0 + 1, oy + (y + 1) * ch / H);
                long r = 0, g = 0, b = 0, n = 0;
                for (int sy = sy0; sy < sy1; sy += Math.max(1, (sy1 - sy0) / 3)) {
                    for (int sx = sx0; sx < sx1; sx += Math.max(1, (sx1 - sx0) / 3)) {
                        int c = img.getPixel(Math.min(iw - 1, sx), Math.min(ih - 1, sy));
                        r += c >> 16 & 255;
                        g += c >> 8 & 255;
                        b += c & 255;
                        n++;
                    }
                }
                out.setRGB(x, y, (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return bytes.toByteArray();
    }

    private static final Map<String, ResourceLocation> TEX = new HashMap<>();

    /** The thumbnail of a replay as a texture (null if it has none). */
    public static ResourceLocation texture(File f, byte[] png) {
        String key = f.getAbsolutePath() + "@" + f.lastModified();
        if (TEX.containsKey(key)) return TEX.get(key);
        ResourceLocation id = null;
        if (png != null && png.length > 0) {
            try {
                BufferedImage bi = ImageIO.read(new ByteArrayInputStream(png));
                NativeImage img = new NativeImage(bi.getWidth(), bi.getHeight(), false);
                for (int y = 0; y < bi.getHeight(); y++)
                    for (int x = 0; x < bi.getWidth(); x++) img.setPixel(x, y, 0xFF000000 | bi.getRGB(x, y));
                id = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "replay_thumb/" + Integer.toHexString(key.hashCode()));
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Replay thumbnail", img));
            } catch (Exception e) {
                SlimeClient.LOG.debug("Replay: thumbnail unreadable: {}", e.toString());
                id = null;
            }
        }
        TEX.put(key, id);
        return id;
    }
}

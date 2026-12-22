package net.slimeclient.hideout;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.Badges;
import net.slimeclient.cosmetic.DecoModels;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.io.ByteArrayInputStream;

/** The pictures on hideout decorations: the deco atlas, the badges on the Badge Wall and the clip on the TV. */
public final class DecoTextures {
    private DecoTextures() {}

    public static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "deco/atlas.png");
    public static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "deco/icons.png");
    private static final ResourceLocation CLIP = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "hideout/tv");
    private static boolean clip;

    /** Called by ApexRender for texture indices at or below DecoModels.ATLAS. */
    public static ResourceLocation get(int i) {
        if (i == DecoModels.TV) return clip ? CLIP : Badges.SLIME.tex();
        if (i <= DecoModels.BADGES) return Badges.ALL.get(Math.min(Badges.ALL.size() - 1, DecoModels.BADGES - i)).tex();
        return ATLAS;
    }

    public static boolean hasClip() {
        return clip;
    }

    /** The clip as a strip of pictures (PNG), or null for none. On the render thread. */
    public static void clip(byte[] png) {
        clip = false;
        if (png == null) return;
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            DynamicTexture t = new DynamicTexture(() -> "Slime hideout TV", img);
            t.upload();
            net.minecraft.client.Minecraft.getInstance().getTextureManager().register(CLIP, t);
            clip = true;
        } catch (Exception e) {
            SlimeClient.LOG.warn("The hideout TV clip could not be shown", e);
        }
    }
}

package net.slimeclient.cosmetic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;

/** A plain white texture for coloured cube particles (Target crystals, death effects). */
public final class AuraTextures {
    private AuraTextures() {}

    private static ResourceLocation white;

    public static ResourceLocation white() {
        if (white == null) {
            white = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "aura/white");
            DynamicTexture t = new DynamicTexture(() -> "Slime white", 1, 1, false);
            t.getPixels().setPixel(0, 0, 0xFFFFFFFF);
            t.upload();
            Minecraft.getInstance().getTextureManager().register(white, t);
        }
        return white;
    }

    private static final int[] BOTH_SIDES = {0, 1, 2, 0, 2, 3, 2, 1, 0, 3, 2, 0};

    /**
     * A quad of pure added light for the dragonRays render type, from both sides because it culls. dragonRays mixes
     * like lightning but leaves the depth buffer alone: lightning writes depth, so the water drawn after it was cut
     * away behind every spark. It takes triangles.
     */
    public static void light(com.mojang.blaze3d.vertex.VertexConsumer vc, com.mojang.blaze3d.vertex.PoseStack.Pose e, float[] pos, int at, int[] colors, int colorAt) {
        for (int k : BOTH_SIDES) vc.addVertex(e, pos[at + k * 3], pos[at + k * 3 + 1], pos[at + k * 3 + 2]).setColor(colors[colorAt + k]);
    }
}

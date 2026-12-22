package net.slimeclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * Submits what ApexFx put into an ApexOut: lit solid parts cutout with the world's light, glowing parts cutout at full
 * brightness, see-through parts translucent, additive light with the eyes render type. Version-specific.
 */
public final class ApexRender {
    private ApexRender() {}

    private static final int FULL_BRIGHT = 0xF000F0;
    private static Identifier[] tex;

    static Identifier texture(int i, Identifier skin) {
        if (i == ApexOut.SKIN) return skin;
        if (i <= DecoModels.ATLAS) return net.slimeclient.hideout.DecoTextures.get(i); // 2.43: hideout decorations
        String[] names = ApexData.textures;
        if (i < 0 || i >= names.length) return AuraTextures.white();
        if (tex == null || tex.length != names.length) tex = new Identifier[names.length];
        if (tex[i] == null) tex[i] = Identifier.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/apex/" + names[i] + ".png");
        return tex[i];
    }

    public static void submit(PoseStack m, OrderedSubmitNodeCollector c, ApexOut out, int light, int overlay, Identifier skin) {
        for (ApexOut.Batch b : out.batches) {
            if (b.n < 4) continue;
            Identifier t = texture(b.tex, skin);
            if (t == null) continue;
            RenderType rt = switch (b.kind) {
                case ApexData.CLEAR -> RenderTypes.entityTranslucent(t);
                case ApexData.ADD -> b.tex <= DecoModels.ATLAS ? RenderTypes.entityTranslucentEmissive(t) : RenderTypes.eyes(t); // 2.43: soft light around decorations
                default -> RenderTypes.entityCutoutNoCull(t);
            };
            boolean lit = b.kind == ApexData.SOLID || b.kind == ApexData.CLEAR;
            int l = lit ? light : FULL_BRIGHT, count = b.n - b.n % 4;
            float[] f = b.f;
            int[] col = b.col;
            c.submitCustomGeometry(m, rt, (e, vc) -> {
                for (int i = 0; i < count; i++) {
                    int o = i * 8;
                    vc.addVertex(e, f[o], f[o + 1], f[o + 2]).setColor(col[i]).setUv(f[o + 3], f[o + 4]).setOverlay(overlay).setLight(l);
                    // glowing parts face the light so the shading never darkens them
                    if (lit) vc.setNormal(e, f[o + 5], f[o + 6], f[o + 7]);
                    else vc.setNormal(0, 1, 0);
                }
            });
        }
    }
}

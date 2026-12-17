package net.slimeclient.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.FormattedCharSequence;

/**
 * Minecraft 1.21.6 – 1.21.8 have no submit pipeline yet: this stands in for 1.21.9+'s SubmitNodeCollector with the
 * same calls, drawing straight into the frame's buffers, so the renderers shared with the newer versions stay as they are.
 */
public class SubmitNodeCollector {
    public final MultiBufferSource buffers;

    public SubmitNodeCollector(MultiBufferSource buffers) {
        this.buffers = buffers;
    }

    public interface Geometry {
        void render(PoseStack.Pose pose, VertexConsumer vc);
    }

    public void submitCustomGeometry(PoseStack m, RenderType rt, Geometry g) {
        g.render(m.last(), buffers.getBuffer(rt));
    }

    /** The model is already posed for this frame by its renderer. */
    public <S> void submitModel(Model model, S state, PoseStack m, RenderType rt, int light, int overlay, int tint, Object sprite, int outline, Object crumbling) {
        model.renderToBuffer(m, buffers.getBuffer(rt), light, overlay, tint);
    }

    public void submitModelPart(ModelPart part, PoseStack m, RenderType rt, int light, int overlay, Object sprite, boolean sheet, boolean foil, int tint,
                                Object crumbling, int outline) {
        VertexConsumer vc = foil ? ItemRenderer.getFoilBuffer(buffers, rt, false, true) : buffers.getBuffer(rt);
        part.render(m, vc, light, overlay, tint);
    }

    public void submitText(PoseStack m, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode, int light, int color,
                           int background, int outline) {
        Minecraft.getInstance().font.drawInBatch(text, x, y, color, shadow, m.last().pose(), buffers, mode, background, light);
    }
}

package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.NametagRenderer;
import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Player nametags: the Slime logo to the right of every Slime Client player's name (gold for Slime+),
 * and Slime+ custom nametags (animated colours / letter motion) drawn instead of the vanilla text.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity> {
    @Shadow
    @Final
    protected EntityRenderDispatcher entityRenderDispatcher;

    @Shadow
    public abstract Font getFont();

    /** Slime user info for a player: null = not using Slime Client. */
    private static Boolean slime$plus(Player player) {
        if (Cosmetics.isLocalPlayer(player.getUUID())) return SlimeNet.account.plus();
        SlimeNet.Remote r = SlimeNet.remote(player.getUUID());
        return r == null || r.rank() == null ? null : r.plus();
    }

    private static NametagStyle slime$style(Player player) {
        if (Cosmetics.isLocalPlayer(player.getUUID())) return SlimeNet.account.plus() ? SlimeNet.account.nametag : null;
        SlimeNet.Remote r = SlimeNet.remote(player.getUUID());
        return r != null && r.plus() ? r.nametag() : null;
    }

    @Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true)
    private void slime$label(T entity, Component text, PoseStack m, MultiBufferSource vcp, int light, float tickDelta, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        // PlayerEntityRenderer also renders the below-name score through this method; only touch the name.
        if (!text.getString().equals(player.getDisplayName().getString())) return;
        Boolean plus = slime$plus(player);
        if (plus == null) return;
        if (entityRenderDispatcher.distanceToSqr(entity) > 4096.0) return;
        Vec3 at = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getViewYRot(tickDelta));
        if (at == null) return;
        int y = "deadmau5".equals(text.getString()) ? -10 : 0;
        NametagStyle style = slime$style(player);

        m.pushPose();
        m.translate(at.x, at.y + 0.5, at.z);
        m.mulPose(entityRenderDispatcher.cameraOrientation());
        m.scale(0.025f, -0.025f, 0.025f);
        float halfWidth;
        if (style != null) {
            String name = text.getString();
            NametagRenderer.renderWorld(m, vcp, getFont(), name, style, y, entity.isDiscrete(), light);
            halfWidth = NametagRenderer.width(getFont(), name, style.bold()) / 2f;
        } else {
            halfWidth = getFont().width(text) / 2f;
        }
        if (ModuleManager.NAMETAG_LOGO.isEnabled()) slime$badge(m, vcp, light, entity.isDiscrete(), halfWidth, y, plus);
        m.popPose();
        if (style != null) ci.cancel(); // vanilla text replaced by the custom one; otherwise vanilla draws it
    }

    private static void slime$badge(PoseStack m, MultiBufferSource vcp, int light, boolean sneaky, float halfWidth, int y, boolean plus) {
        Matrix4f mat = m.last().pose();
        float x0 = halfWidth + 2.5f, x1 = x0 + 8, y0 = y - 0.5f, y1 = y0 + 8;
        ResourceLocation tex = plus ? Cosmetics.BADGE_PLUS : Cosmetics.BADGE;
        if (!sneaky) quad(vcp.getBuffer(RenderType.textSeeThrough(tex)), mat, x0, y0, x1, y1, 0x40FFFFFF, light);
        quad(vcp.getBuffer(RenderType.text(tex)), mat, x0, y0, x1, y1, sneaky ? 0x80FFFFFF : 0xFFFFFFFF, light);
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, float x0, float y0, float x1, float y1, int color, int light) {
        vc.addVertex(mat, x0, y0, 0).setColor(color).setUv(0, 0).setLight(light);
        vc.addVertex(mat, x0, y1, 0).setColor(color).setUv(0, 1).setLight(light);
        vc.addVertex(mat, x1, y1, 0).setColor(color).setUv(1, 1).setLight(light);
        vc.addVertex(mat, x1, y0, 0).setColor(color).setUv(1, 0).setLight(light);
    }
}

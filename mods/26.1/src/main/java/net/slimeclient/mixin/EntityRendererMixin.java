package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.NametagRenderer;
import net.slimeclient.cosmetic.NametagFx;
import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Player nametags: the Slime logo to the right of every Slime Client player's name (gold for Slime+),
 * and Slime+ custom nametags (animated colours / letter motion) drawn instead of the vanilla text.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    /** Slime user info for a player: null = not using Slime Client. */
    private static Boolean slime$plus(Player player) {
        net.slimeclient.cosmetic.Badges.drawing = player.getUUID();
        if (Cosmetics.isLocalPlayer(player.getUUID())) return SlimeNet.account.plus();
        SlimeNet.Remote r = SlimeNet.remote(player.getUUID());
        return r == null || r.rank() == null ? null : r.plus();
    }

    private static NametagStyle slime$style(Player player) {
        // an effect from the Item Shop beats the Slime+ nametag
        if (Cosmetics.isLocalPlayer(player.getUUID()))
            return SlimeNet.account.nametagFx != null ? NametagStyle.local(SlimeNet.account.nametagFx) : SlimeNet.account.plus() ? SlimeNet.account.nametag : null;
        SlimeNet.Remote r = SlimeNet.remote(player.getUUID());
        return r != null ? r.nametag() : null;
    }

    /** The player's name (the second nametag submit; the first is the below-name score). */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
            at = @At(value = "INVOKE", ordinal = 1,
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitNameTag(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/phys/Vec3;ILnet/minecraft/network/chat/Component;ZIDLnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void slime$name(SubmitNodeCollector c, PoseStack m, Vec3 at, int y, Component text, boolean visible, int light, double dist, CameraRenderState cam, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) EntityRenderState state, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) PoseStack m2, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) SubmitNodeCollector c2, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) CameraRenderState cam2, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) int offset) {
        if (!(state instanceof AvatarRenderState st)) {
            c.submitNameTag(m, at, y, text, visible, light, dist, cam);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.level != null && mc.level.getEntity(st.id) instanceof Player p ? p : null;
        Boolean plus = player == null ? null : slime$plus(player);
        NametagStyle style = plus == null ? null : slime$style(player);
        if (style == null) c.submitNameTag(m, at, y, text, visible, light, dist, cam);
        if (plus == null || at == null) return;

        Font font = mc.font;
        m.pushPose();
        m.translate(at.x, at.y + 0.5, at.z);
        m.mulPose(cam.orientation);
        m.scale(0.025f, -0.025f, 0.025f);
        float halfWidth;
        if (style != null) {
            String name = text.getString();
            NametagFx.Tex fx = NametagRenderer.fx(name, style);
            if (fx != null) {
                slime$fx(m, c, light, !visible, fx, y, style);
                halfWidth = fx.halfWidth();
            } else {
                // plain coloured letters until the effect is drawn (a moment after the player shows up)
                NametagRenderer.renderWorld(m, c, font, name, style, y, !visible, light);
                halfWidth = NametagRenderer.width(font, name, style.bold()) / 2f;
            }
        } else {
            halfWidth = font.width(text) / 2f;
        }
        if (ModuleManager.NAMETAG_LOGO.isEnabled()) slime$badge(m, c, light, !visible, halfWidth, y, plus);
        net.slimeclient.net.SlimeExtras.Clan slime$clan = ModuleManager.NAMETAG_LOGO.isEnabled() ? net.slimeclient.net.SlimeExtras.clanOf(player) : null;
        if (slime$clan != null) {
            // 2.28: [TAG] in the clan's colour, left of the name
            String tag = "[" + slime$clan.tag() + "]";
            m.pushPose();
            m.translate(-halfWidth - 3 - NametagRenderer.width(font, tag, slime$clan.look().bold()) / 2f, 0f, 0f);
            NametagRenderer.renderWorld(m, c, font, tag, slime$clan.look(), y, !visible, light);
            m.popPose();
        }
        String slime$song = net.slimeclient.net.SlimeExtras.songLine(player);
        if (slime$song != null) {
            // Slime+: the song from Spotify above or below the name, in the player's own style and size
            net.slimeclient.net.SlimeExtras.SongStyle slime$ss = net.slimeclient.net.SlimeExtras.songStyle(player);
            m.pushPose();
            m.translate(0f, (net.slimeclient.net.SlimeExtras.songAbove(player) ? -14f : 14f) * slime$ss.size(), 0f);
            m.scale(slime$ss.size(), slime$ss.size(), slime$ss.size());
            NametagRenderer.renderWorld(m, c, font, slime$song, slime$ss.tag(), y, !visible, light);
            m.popPose();
        }
        net.slimeclient.net.SlimeExtras.Bio slime$bio = net.slimeclient.net.SlimeExtras.bioOf(player);
        if (slime$bio != null) {
            // 2.30.1 partners: a short bio (their Twitch name …) above or below the name; Slime+ partners style it
            float slime$bs = slime$bio.style().size();
            float slime$push = slime$song != null && net.slimeclient.net.SlimeExtras.songAbove(player) == slime$bio.above()
                    ? 11f * net.slimeclient.net.SlimeExtras.songStyle(player).size() : 0f;
            m.pushPose();
            m.translate(0f, slime$bio.above() ? -13f * slime$bs - slime$push : 13f * slime$bs + slime$push, 0f);
            m.scale(slime$bs, slime$bs, slime$bs);
            NametagRenderer.renderWorld(m, c, font, net.slimeclient.net.SlimeExtras.bioLine(slime$bio), slime$bio.style().tag(), y, !visible, light);
            m.popPose();
        }
        m.popPose();
    }

    private static void slime$badge(PoseStack m, SubmitNodeCollector c, int light, boolean sneaky, float halfWidth, int y, boolean plus) {
        float x0 = halfWidth + 2.5f, x1 = x0 + 8, y0 = y - 0.5f, y1 = y0 + 8;
        Identifier tex = net.slimeclient.cosmetic.Badges.texFor(plus);
        float[] v = net.slimeclient.cosmetic.Badges.vFor(plus);
        if (!sneaky) c.submitCustomGeometry(m, RenderTypes.textSeeThrough(tex), (e, vc) -> quad(vc, e, x0, y0, x1, y1, 0x40FFFFFF, light, v[0], v[1]));
        int col = sneaky ? 0x80FFFFFF : 0xFFFFFFFF;
        c.submitCustomGeometry(m, RenderTypes.text(tex), (e, vc) -> quad(vc, e, x0, y0, x1, y1, col, light, v[0], v[1]));
    }

    /** An Item Shop nametag effect: the current frame of its drawn sheet where the name goes. */
    private static void slime$fx(PoseStack m, SubmitNodeCollector c, int light, boolean sneaky, NametagFx.Tex fx, int y, NametagStyle style) {
        Identifier tex = (Identifier) fx.id;
        int col = sneaky ? 0x80FFFFFF : 0xFFFFFFFF;
        // one quad per letter, each moved by the nametag's motion
        for (float[] q : NametagFx.slices(fx, style, NametagRenderer.time(), y)) {
            float[] r = {q[0], q[1], q[2], q[3]}, uv = {q[4], q[5], q[6], q[7]};
            if (!sneaky) c.submitCustomGeometry(m, RenderTypes.textSeeThrough(tex), (e, vc) -> quadUv(vc, e, r, uv, 0x30FFFFFF, light));
            c.submitCustomGeometry(m, RenderTypes.text(tex), (e, vc) -> quadUv(vc, e, r, uv, col, light));
        }
    }

    private static void quadUv(VertexConsumer vc, PoseStack.Pose e, float[] r, float[] uv, int color, int light) {
        vc.addVertex(e, r[0], r[1], 0).setColor(color).setUv(uv[0], uv[1]).setLight(light);
        vc.addVertex(e, r[0], r[3], 0).setColor(color).setUv(uv[0], uv[3]).setLight(light);
        vc.addVertex(e, r[2], r[3], 0).setColor(color).setUv(uv[2], uv[3]).setLight(light);
        vc.addVertex(e, r[2], r[1], 0).setColor(color).setUv(uv[2], uv[1]).setLight(light);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose e, float x0, float y0, float x1, float y1, int color, int light, float v0, float v1) {
        vc.addVertex(e, x0, y0, 0).setColor(color).setUv(0, v0).setLight(light);
        vc.addVertex(e, x0, y1, 0).setColor(color).setUv(0, v1).setLight(light);
        vc.addVertex(e, x1, y1, 0).setColor(color).setUv(1, v1).setLight(light);
        vc.addVertex(e, x1, y0, 0).setColor(color).setUv(1, v0).setLight(light);
    }
}

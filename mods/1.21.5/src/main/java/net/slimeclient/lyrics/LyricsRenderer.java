package net.slimeclient.lyrics;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.LyricsModule;
import net.slimeclient.util.Render2D;

/**
 * Lyrics in the world: floating in front of you (following softly as you turn) or above your head, always facing the
 * camera and visible through blocks, with the sung part of the line filled in.
 */
public final class LyricsRenderer {
    private LyricsRenderer() {}

    private static Vec3 anchor;
    private static String anchorLine = "";
    private static long last;

    public static void register() {
        // the pose stack and buffers may be left out in 1.21.5: positions are camera-relative, the camera turn is in the model-view matrix
        net.slimeclient.platform.Hooks.BEFORE_ENTITIES.add((slimeM, slimeQ) -> render(slimeM != null ? slimeM : new PoseStack(),
                new SubmitNodeCollector(slimeQ != null ? slimeQ : net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource())));
    }

    private static void render(PoseStack m, SubmitNodeCollector c) {
        net.slimeclient.emote.EmoteRope.render(m, c);
        LyricsModule l = ModuleManager.LYRICS;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || c == null || l == null || !l.isEnabled() || l.position.is("HUD") || mc.player == null) return;
        if (l.position.is("Sky")) {
            SkyLyrics.render(m, c, l, mc);
            return;
        }
        if (l.position.is("Scattered Words")) {
            ScatterLyrics.render(m, c, l, mc);
            return;
        }
        LyricsModule.View v = l.shown();
        if (v == null) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 feet = mc.player.getPosition(pt);
        Vec3 target;
        if (l.position.is("Above Head")) {
            target = feet.add(0, mc.player.getBbHeight() + 0.5 + l.height.get(), 0);
        } else {
            double yaw = Math.toRadians(mc.player.getYRot());
            target = mc.player.getEyePosition(pt).add(-Math.sin(yaw) * l.distance.get(), l.height.get(), Math.cos(yaw) * l.distance.get());
        }
        // follow softly, like the text is hanging in the air
        long now = System.currentTimeMillis();
        float dt = last == 0 ? 1 : Math.min(1, (now - last) / 1000f);
        last = now;
        boolean newLine = !v.current().equals(anchorLine);
        anchorLine = v.current();
        if (l.stay.on() && l.position.is("Floating")) {
            if (anchor == null || newLine) anchor = target;
        } else if (anchor == null || anchor.distanceToSqr(target) > 400 || l.position.is("Above Head")) anchor = target;
        else anchor = anchor.lerp(target, 1 - Math.exp(-dt * 4.5));

        Font font = mc.font;
        float s = 0.025f * l.size.get().floatValue();
        m.pushPose();
        m.translate(anchor.x - camPos.x, anchor.y - camPos.y, anchor.z - camPos.z);
        m.mulPose(cam.rotation());
        m.scale(s, -s, s);
        int light = 0xF000F0, bg = l.lineBackground.on() ? 0x55000000 : 0;
        boolean shadow = l.shadow.on();
        if (v.songAlpha() > 0.01f) {
            Component song = l.styled(v.song());
            c.submitText(m, -font.width(song) / 2f, -22, song.getVisualOrderText(), shadow, Font.DisplayMode.SEE_THROUGH, light,
                    Render2D.textAlpha(0xFFB8C2BC, v.songAlpha()), 0, 0);
        }
        float[] an = l.animate(v.anim());
        if (!v.current().isEmpty()) {
            Component cur = l.styled(v.current());
            float x0 = -font.width(cur) / 2f;
            m.pushPose();
            m.translate(0, 4 + an[1], 0);
            m.scale(an[0], an[0], 1);
            m.translate(0, -4, 0);
            c.submitText(m, x0, 0, cur.getVisualOrderText(), shadow, Font.DisplayMode.SEE_THROUGH, light, Render2D.textAlpha(l.textColor.argb(), an[2]),
                    Render2D.alpha(bg, an[2]), 0);
            int sung = Math.round(v.progress() * v.current().length());
            if (sung > 0) {
                m.translate(0, 0, -0.02f);
                Component part = l.styled(v.current().substring(0, sung));
                c.submitText(m, x0, 0, part.getVisualOrderText(), shadow, Font.DisplayMode.SEE_THROUGH, light, Render2D.textAlpha(l.highlight.argb(), an[2]), 0, 0);
            }
            m.popPose();
        }
        // the previous line drifts up and fades as the new one comes in
        if (v.anim() < 1 && !v.previous().isEmpty()) {
            Component prev = l.styled(v.previous());
            c.submitText(m, -font.width(prev) / 2f, -12 - v.anim() * 6, prev.getVisualOrderText(), shadow, Font.DisplayMode.SEE_THROUGH, light,
                    Render2D.textAlpha(l.highlight.argb(), 1 - v.anim()), 0, 0);
        }
        if (l.showNext.on() && !v.next().isEmpty()) {
            Component next = l.styled(v.next());
            m.pushPose();
            m.translate(0, 13, 0);
            m.scale(0.75f, 0.75f, 1);
            c.submitText(m, -font.width(next) / 2f, 0, next.getVisualOrderText(), shadow, Font.DisplayMode.SEE_THROUGH, light,
                    Render2D.textAlpha(l.textColor.argb(), 0.45f), 0, 0);
            m.popPose();
        }
        m.popPose();
    }
}

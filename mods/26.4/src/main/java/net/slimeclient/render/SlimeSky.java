package net.slimeclient.render;

import com.google.gson.JsonParser;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.slimeclient.SlimeClient;
import net.slimeclient.mixin.PostChainAccessor;
import net.slimeclient.mixin.PostPassAccessor;
import net.slimeclient.mixin.ShaderManagerAccessor;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.SkyModule;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Custom Skies: a fullscreen shader takes the place of vanilla's sky pass, so it is painted before the terrain and all
 * of the world still draws over it. The fog takes the sky's horizon colour, so far chunks melt into it.
 */
public final class SlimeSky {
    private SlimeSky() {}

    private static PostChain chain;
    private static boolean failed;
    /** The fov of the frame being drawn, zoom and sprinting included. */
    public static float fov = 70;
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(5 * 16).order(ByteOrder.nativeOrder());
    private static final long START = System.currentTimeMillis();

    private static final String CHAIN = "{\"targets\": {}, \"passes\": [{\"vertex_shader\": \"minecraft:core/screenquad\", \"fragment_shader\": \"slimeclient:post/slime_sky\", "
            + "\"inputs\": [], \"output\": \"minecraft:main\", \"uniforms\": {\"SlimeSkyConfig\": ["
            + "{\"name\": \"Right\", \"type\": \"vec4\", \"value\": [1, 0, 0, 1]},"
            + "{\"name\": \"Up\", \"type\": \"vec4\", \"value\": [0, 1, 0, 1]},"
            + "{\"name\": \"Forward\", \"type\": \"vec4\", \"value\": [0, 0, 1, 0]},"
            + "{\"name\": \"Fog\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]},"
            + "{\"name\": \"Style\", \"type\": \"vec4\", \"value\": [1, 1, 1, 0]}]}}]}";

    private static final String COPY = "{\"vertex_shader\": \"minecraft:core/screenquad\", \"fragment_shader\": \"slimeclient:post/slime_wet_copy\", \"inputs\": [{\"sampler_name\": \"In\", \"target\": \"sky\", \"bilinear\": true}], \"output\": \"minecraft:main\"}";
    private static int builtWidth, builtHeight;
    private static long resizedAt;

    /** The chain for a sky of this size. A smaller sky is stretched over the screen, which saves most of what it costs. */
    private static String config(int width, int height, boolean small) {
        if (!small) return CHAIN;
        String sky = CHAIN.replace("\"targets\": {}", "\"targets\": {\"sky\": {\"width\": " + width + ", \"height\": " + height + "}}")
                .replace("\"output\": \"minecraft:main\"", "\"output\": \"sky\"");
        return sky.substring(0, sky.length() - 2) + ", " + COPY + "]}";
    }

    private static PostChain chain(Minecraft mc) {
        var screen = mc.gameRenderer.mainRenderTarget();
        int div = ModuleManager.SKY.divisor(), width = Math.max(1, screen.width / div), height = Math.max(1, screen.height / div);
        if (chain != null && (width != builtWidth || height != builtHeight)) {
            // not on every step of dragging the window: building the chain takes a moment
            long now = System.currentTimeMillis();
            if (resizedAt == 0) resizedAt = now;
            if (now - resizedAt > 300) reset();
        } else {
            resizedAt = 0;
        }
        if (chain != null || failed) return chain;
        try {
            PostChainConfig cfg = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(config(width, height, div > 1))).getOrThrow();
            ShaderManagerAccessor sm = (ShaderManagerAccessor) mc.getShaderManager();
            chain = PostChain.load(cfg, sm.slime$textures(), LevelTargetBundle.MAIN_TARGETS,
                    Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "slime_sky"), sm.slime$projection(), sm.slime$projectionBuffer());
            builtWidth = width;
            builtHeight = height;
        } catch (Exception e) {
            failed = true;
            SlimeClient.LOG.error("Custom Skies could not be built", e);
        }
        return chain;
    }

    /** Resource packs were reloaded: build the chain again next frame. */
    public static void reset() {
        if (chain != null) chain.close();
        chain = null;
        failed = false;
        resizedAt = 0;
    }

    /** True where the module's sky replaces vanilla's: the overworld. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        SkyModule s = ModuleManager.SKY;
        return s != null && s.isEnabled() && mc.level != null && mc.level.dimension() == Level.OVERWORLD;
    }

    private static void put(float a, float b, float c, float d) {
        DATA.putFloat(a).putFloat(b).putFloat(c).putFloat(d);
    }

    /** Adds the sky to this frame; false leaves the frame to vanilla's sky. */
    public static boolean addToFrame(FrameGraphBuilder frame, LevelTargetBundle targets) {
        if (!active()) return false;
        Minecraft mc = Minecraft.getInstance();
        PostChain c = chain(mc);
        if (c == null) return false;
        SkyModule s = ModuleManager.SKY;
        var main = mc.gameRenderer.mainRenderTarget();
        Camera cam = mc.gameRenderer.mainCamera();
        Quaternionf rot = new Quaternionf(cam.rotation());
        Vector3f right = new Vector3f(1, 0, 0).rotate(rot), up = new Vector3f(0, 1, 0).rotate(rot), forward = new Vector3f(0, 0, -1).rotate(rot);
        float tan = (float) Math.tan(Math.toRadians(fov) / 2);
        float aspect = ModuleManager.ASPECT_RATIO.isEnabled() ? ModuleManager.ASPECT_RATIO.ratio() : (float) main.width / Math.max(1, main.height);
        float time = (System.currentTimeMillis() - START) / 1000f % 7200f * s.speed.f();
        SkyModule.Sky sky = s.current();
        float rain = mc.level.getRainLevel(1) * 0.7f + mc.level.getThunderLevel(1) * 0.3f;
        DATA.clear();
        put(right.x, right.y, right.z, tan * aspect);
        put(up.x, up.y, up.z, tan);
        put(forward.x, forward.y, forward.z, time);
        put(sky.r(), sky.g(), sky.b(), s.index());
        put(s.brightness.f(), s.stars.f(), s.clouds.f(), rain);
        DATA.flip();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        for (PostPass p : ((PostChainAccessor) c).slime$passes()) {
            GpuBuffer b = ((PostPassAccessor) p).slime$uniforms().get("SlimeSkyConfig");
            if (b != null) encoder.writeToBuffer(b.slice(), DATA.duplicate());
        }
        c.addToFrame(frame, main.width, main.height, targets);
        return true;
    }

    /** Far terrain fades into the sky's horizon, unless you are under water, in lava or blinded. */
    public static void fog(Camera cam, Vector4f color) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (cam.getFogType() != FogType.NONE) return;
        if (mc.player != null && (mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS))) return;
        SkyModule s = ModuleManager.SKY;
        SkyModule.Sky sky = s.current();
        float b = s.brightness.f();
        float rain = mc.level.getRainLevel(1) * 0.7f + mc.level.getThunderLevel(1) * 0.3f;
        float r = sky.r() * b, g = sky.g() * b, bl = sky.b() * b, grey = (r * 0.3f + g * 0.55f + bl * 0.15f) * 0.55f;
        color.x = r + (grey - r) * rain * 0.8f;
        color.y = g + (grey - g) * rain * 0.8f;
        color.z = bl + (grey - bl) * rain * 0.8f;
    }
}

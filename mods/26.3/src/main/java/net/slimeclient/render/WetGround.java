package net.slimeclient.render;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;
import net.slimeclient.mixin.PostChainAccessor;
import net.slimeclient.mixin.PostPassAccessor;
import net.slimeclient.mixin.ShaderManagerAccessor;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.VisualModules;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * World Changer's wet ground: a post pass right after the world is drawn, so rain, clouds and particles still land on
 * top of it. Everything that faces up mirrors what stands on it; every setting works live.
 */
public final class WetGround {
    private WetGround() {}

    private static PostChain chain;
    private static boolean failed;
    /** The frame being built, from its sky pass on. */
    public static FrameGraphBuilder frame;
    private static final long START = System.currentTimeMillis();
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(6 * 16).order(ByteOrder.nativeOrder());
    private static final String CHAIN = "{\"targets\": {\"swap\": {}}, \"passes\": [{\"vertex_shader\": \"minecraft:core/screenquad\", \"fragment_shader\": \"slimeclient:post/slime_wet\", \"inputs\": ["
            + "{\"sampler_name\": \"In\", \"target\": \"minecraft:main\"}, {\"sampler_name\": \"Depth\", \"target\": \"minecraft:main\", \"use_depth_buffer\": true}], \"output\": \"swap\", \"uniforms\": {\"WetConfig\": ["
            + "{\"name\": \"Right\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]},"
            + "{\"name\": \"Up\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]},"
            + "{\"name\": \"Forward\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]},"
            + "{\"name\": \"Wet\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]},"
            + "{\"name\": \"Tint\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]},"
            + "{\"name\": \"Scene\", \"type\": \"vec4\", \"value\": [0, 0, 0, 0]}]}},"
            + "{\"vertex_shader\": \"minecraft:core/screenquad\", \"fragment_shader\": \"slimeclient:post/slime_wet_copy\", \"inputs\": [{\"sampler_name\": \"In\", \"target\": \"swap\"}], \"output\": \"minecraft:main\"}]}";

    private static PostChain chain(Minecraft mc) {
        if (chain != null || failed) return chain;
        try {
            PostChainConfig cfg = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(CHAIN)).getOrThrow();
            ShaderManagerAccessor sm = (ShaderManagerAccessor) mc.getShaderManager();
            chain = PostChain.load(cfg, sm.slime$textures(), LevelTargetBundle.MAIN_TARGETS,
                    Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "slime_wet"), sm.slime$projection(), sm.slime$projectionBuffer());
        } catch (Exception e) {
            failed = true;
            SlimeClient.LOG.error("Wet ground could not be built", e);
        }
        return chain;
    }

    /** Resource packs were reloaded: build the chain again next frame. */
    public static void reset() {
        if (chain != null) chain.close();
        chain = null;
        failed = false;
    }

    /** Adds the wet ground to the frame, if it is on. */
    public static void addToFrame(LevelTargetBundle targets) {
        FrameGraphBuilder f = frame;
        frame = null;
        Minecraft mc = Minecraft.getInstance();
        VisualModules.WorldChanger s = ModuleManager.WORLD_CHANGER;
        if (f == null || s == null || !s.isEnabled() || !s.wetGround.on() || mc.level == null) return;
        float rain = mc.level.getRainLevel(1);
        float strength = s.reflection.f() * (s.rainOnly.on() ? rain : 1);
        if (strength <= 0.01f) return;
        PostChain c = chain(mc);
        if (c == null) return;
        var main = mc.gameRenderer.mainRenderTarget();
        Camera cam = mc.gameRenderer.mainCamera();
        Quaternionf rot = new Quaternionf(cam.rotation());
        Vector3f right = new Vector3f(1, 0, 0).rotate(rot), up = new Vector3f(0, 1, 0).rotate(rot), forward = new Vector3f(0, 0, -1).rotate(rot);
        float tan = (float) Math.tan(Math.toRadians(SlimeSky.fov) / 2);
        float aspect = ModuleManager.ASPECT_RATIO.isEnabled() ? ModuleManager.ASPECT_RATIO.ratio() : (float) main.width / Math.max(1, main.height);
        float time = (System.currentTimeMillis() - START) / 1000f % 3600f;
        float far = Math.max(256, mc.options.getEffectiveRenderDistance() * 16 * 4);
        Vec3 at = cam.position();
        float[] tint = s.tint.rgba();
        float[][] values = {
                {right.x, right.y, right.z, tan * aspect},
                {up.x, up.y, up.z, tan},
                {forward.x, forward.y, forward.z, time},
                {strength, s.coverage.f(), s.darkness.f(), s.ripples.f() * (1 + rain)},
                {tint[0], tint[1], tint[2], s.reach.f()},
                {0.05f, far, (float) (at.x % 4096), (float) (at.z % 4096)}};
        DATA.clear();
        for (float[] row : values) for (float value : row) DATA.putFloat(value);
        DATA.flip();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        for (PostPass p : ((PostChainAccessor) c).slime$passes()) {
            GpuBuffer b = ((PostPassAccessor) p).slime$uniforms().get("WetConfig");
            if (b != null) encoder.writeToBuffer(b.slice(), DATA.duplicate());
        }
        c.addToFrame(f, main.width, main.height, targets);
    }
}

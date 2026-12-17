package net.slimeclient.render;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.VisualModules;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
    private static final String[] NAMES = {"Right", "Up", "Forward", "Wet", "Tint", "Scene"};
    private static final String CHAIN = "{\"targets\": {\"swap\": {}}, \"passes\": [{\"vertex_shader\": \"minecraft:post/screenquad\", \"fragment_shader\": \"slimeclient:post/slime_wet\", \"inputs\": ["
            + "{\"sampler_name\": \"In\", \"target\": \"minecraft:main\"}, {\"sampler_name\": \"Depth\", \"target\": \"minecraft:main\", \"use_depth_buffer\": true}], \"output\": \"swap\", \"uniforms\": ["
            + "{\"name\": \"Right\", \"type\": \"vec4\"}, {\"name\": \"Up\", \"type\": \"vec4\"}, {\"name\": \"Forward\", \"type\": \"vec4\"},"
            + "{\"name\": \"Wet\", \"type\": \"vec4\"}, {\"name\": \"Tint\", \"type\": \"vec4\"}, {\"name\": \"Scene\", \"type\": \"vec4\"}]},"
            + "{\"vertex_shader\": \"minecraft:post/screenquad\", \"fragment_shader\": \"slimeclient:post/slime_wet_copy\", \"inputs\": [{\"sampler_name\": \"In\", \"target\": \"swap\"}], \"output\": \"minecraft:main\"}]}";

    private static PostChain chain(Minecraft mc) {
        if (chain != null || failed) return chain;
        try {
            PostChainConfig cfg = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(CHAIN)).getOrThrow();
            chain = PostChain.load(cfg, mc.getTextureManager(), LevelTargetBundle.MAIN_TARGETS, ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "slime_wet"));
        } catch (Exception e) {
            failed = true;
            SlimeClient.LOG.error("Wet ground could not be built", e);
        }
        return chain;
    }

    /** Resource packs were reloaded: build the chain again next frame. */
    public static void reset() {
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
        var main = mc.getMainRenderTarget();
        Camera cam = mc.gameRenderer.getMainCamera();
        Quaternionf rot = new Quaternionf(cam.rotation());
        Vector3f right = new Vector3f(1, 0, 0).rotate(rot), up = new Vector3f(0, 1, 0).rotate(rot), forward = new Vector3f(0, 0, -1).rotate(rot);
        float tan = (float) Math.tan(Math.toRadians(SlimeSky.fov) / 2);
        float aspect = ModuleManager.ASPECT_RATIO.isEnabled() ? ModuleManager.ASPECT_RATIO.ratio() : (float) main.width / Math.max(1, main.height);
        float time = (System.currentTimeMillis() - START) / 1000f % 3600f;
        float far = Math.max(256, mc.options.getEffectiveRenderDistance() * 16 * 4);
        Vec3 at = cam.getPosition();
        float[] tint = s.tint.rgba();
        float[][] values = {
                {right.x, right.y, right.z, tan * aspect},
                {up.x, up.y, up.z, tan},
                {forward.x, forward.y, forward.z, time},
                {strength, s.coverage.f(), s.darkness.f(), s.ripples.f() * (1 + rain)},
                {tint[0], tint[1], tint[2], s.reach.f()},
                {0.05f, far, (float) (at.x % 4096), (float) (at.z % 4096)}};
        c.addToFrame(f, main.width, main.height, targets, pass -> {
            for (int i = 0; i < NAMES.length; i++) pass.setUniform(NAMES[i], values[i]);
        });
    }
}

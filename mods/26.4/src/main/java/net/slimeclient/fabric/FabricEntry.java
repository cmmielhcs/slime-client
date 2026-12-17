package net.slimeclient.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.InteractionResult;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.CosmeticFeatureRenderer;
import net.slimeclient.platform.Hooks;
import net.slimeclient.platform.Platform;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Fabric / Quilt entry (2.27): Fabric API events go to {@link Hooks}, then the mod starts. */
public class FabricEntry implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Platform.set(new FabricPlatform());

        ClientTickEvents.END_CLIENT_TICK.register(Hooks::endTick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(Hooks::stopping);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Hooks.disconnect());
        HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "hud"), ctx -> Hooks.hud(ctx, ctx.deltaTracker()));
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (world.isClientSide()) Hooks.attack(player, target);
            return InteractionResult.PASS;
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> Hooks.beforeEntities(ctx.poseStack(), ctx.submitNodeCollector()));
        ClientTooltipComponentCallback.EVENT.register(Hooks::tooltip);
        ClientReceiveMessageEvents.GAME.register(Hooks::gameMessage);
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof AvatarRenderer<?> r) helper.register(new CosmeticFeatureRenderer(r));
        });

        SlimeClient.init();
    }

    static final class FabricPlatform implements Platform.Impl {
        @Override
        public String loader() {
            return "fabric";
        }

        @Override
        public Path gameDir() {
            return FabricLoader.getInstance().getGameDir();
        }

        @Override
        public boolean isModLoaded(String id) {
            return FabricLoader.getInstance().isModLoaded(id);
        }

        @Override
        public List<String[]> mods() {
            List<String[]> out = new ArrayList<>();
            for (var m : FabricLoader.getInstance().getAllMods()) out.add(new String[]{m.getMetadata().getId(), m.getMetadata().getName()});
            return out;
        }

        @Override
        public String minecraftVersion() {
            return FabricLoader.getInstance().getModContainer("minecraft").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        }

        @Override
        public void registerKey(KeyMapping key) {
            KeyMappingHelper.registerKeyMapping(key);
        }
    }
}

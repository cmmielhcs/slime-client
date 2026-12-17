package net.slimeclient.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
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
        HudRenderCallback.EVENT.register(Hooks::hud);
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (world.isClientSide) Hooks.attack(player, target);
            return InteractionResult.PASS;
        });
        // 1.21.1: the death effects were drawn after the entities
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> Hooks.beforeEntities(ctx.matrixStack(), ctx.consumers()));
        TooltipComponentCallback.EVENT.register(Hooks::tooltip);
        ClientReceiveMessageEvents.GAME.register(Hooks::gameMessage);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerRenderer r) helper.register(new CosmeticFeatureRenderer(r));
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
            KeyBindingHelper.registerKeyBinding(key);
        }
    }
}

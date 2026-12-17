package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** 2.38 (1.21.4 / 1.21.5): the player renderers, so the main menu can draw a skin without a player entity. */
@Mixin(EntityRenderDispatcher.class)
public interface PlayerRenderersAccessor {
    @Accessor("playerRenderers")
    Map<PlayerSkin.Model, EntityRenderer<? extends net.minecraft.world.entity.player.Player, ?>> slime$playerRenderers();
}

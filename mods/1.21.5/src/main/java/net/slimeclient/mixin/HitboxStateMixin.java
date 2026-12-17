package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.slimeclient.module.impl.HitboxModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Hitboxes module's "Players Only" (1.21.5 – 1.21.10): other entities get no hitboxes in their render state. */
@Mixin(EntityRenderer.class)
public abstract class HitboxStateMixin {
    @Inject(method = "extractHitboxes(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"))
    private void slime$players(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
        if (!HitboxModule.shows(entity)) {
            state.hitboxesRenderState = null;
            state.serverHitboxesRenderState = null;
        }
    }
}

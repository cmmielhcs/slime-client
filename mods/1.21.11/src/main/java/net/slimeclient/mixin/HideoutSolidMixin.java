package net.slimeclient.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.slimeclient.hideout.Hideout;
import net.slimeclient.hideout.HideoutDecos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Slime Hideouts: you can stand on and bump into decorations, though no block is there. */
@Mixin(EntityGetter.class)
public interface HideoutSolidMixin {
    @Inject(method = "getEntityCollisions", at = @At("RETURN"), cancellable = true)
    private void slime$hideoutSolid(Entity who, AABB box, CallbackInfoReturnable<List<VoxelShape>> cir) {
        if (Hideout.inside() && this instanceof net.minecraft.client.multiplayer.ClientLevel) cir.setReturnValue(HideoutDecos.collide(cir.getReturnValue(), who, box));
    }
}

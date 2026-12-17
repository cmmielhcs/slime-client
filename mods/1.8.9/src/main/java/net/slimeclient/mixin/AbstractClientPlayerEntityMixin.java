package net.slimeclient.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import net.slimeclient.cosmetic.Capes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slime capes: the player's Slime cape instead of (or where there is no) vanilla cape. */
@Mixin(AbstractClientPlayerEntity.class)
public class AbstractClientPlayerEntityMixin {
    // (legacy Yarn names are swapped here: "getSkinId()" is what the cape layer draws, "getCapeId()" is the skin)
    @Inject(method = "getSkinId()Lnet/minecraft/util/Identifier;", at = @At("HEAD"), cancellable = true)
    private void slime$cape(CallbackInfoReturnable<Identifier> cir) {
        Identifier id = Capes.texture((AbstractClientPlayerEntity) (Object) this);
        if (id != null) cir.setReturnValue(id);
    }

    @Inject(method = "canRenderCapeTexture", at = @At("HEAD"), cancellable = true)
    private void slime$hasCape(CallbackInfoReturnable<Boolean> cir) {
        if (Capes.texture((AbstractClientPlayerEntity) (Object) this) != null) cir.setReturnValue(true);
    }
}
package net.slimeclient.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.slimeclient.emote.Emote;
import net.slimeclient.emote.EmoteState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emotes: here, not in the player model, so that worn armour bends along. */
@Mixin(HumanoidModel.class)
public class EmoteModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void slime$emote(HumanoidRenderState state, CallbackInfo ci) {
        EmoteState s = (EmoteState) (Object) state;
        Emote e = s.slime$current();
        if (net.slimeclient.emote.KurumiDuel.pose((HumanoidModel<?>) (Object) this, s)) return;
        if (s.slime$id() < 0) net.slimeclient.emote.CustomEmote.pose((HumanoidModel<?>) (Object) this, -s.slime$id(), s.slime$time(), s.slime$weight());
        else if (e != null) e.pose((HumanoidModel<?>) (Object) this, s.slime$time(), s.slime$weight());
    }
}
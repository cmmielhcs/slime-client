package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.slimeclient.cosmetic.DeathFxRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pack death effects draw a ghost of the player's body; the vanilla corpse is hidden while one plays. */
@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void slime$hideCorpse(Avatar entity, AvatarRenderState state, float tickDelta, CallbackInfo ci) {
        net.slimeclient.emote.EmoteState es = (net.slimeclient.emote.EmoteState) (Object) state;
        net.slimeclient.emote.Emotes.extract(entity.getUUID(), es);
        net.slimeclient.emote.KurumiDuel.extract(entity, es, tickDelta);
        // the Apex emotes that use both hands put away whatever is held (the preview hides the shield too)
        net.slimeclient.emote.Emote e = es.slime$current();
        if ((e == net.slimeclient.emote.Emote.ARM_REPAIR || e == net.slimeclient.emote.Emote.ACID_DRINK || e == net.slimeclient.emote.Emote.DEMON_FORM
                || e == net.slimeclient.emote.Emote.KURUMI_PISTOL || e == net.slimeclient.emote.Emote.KURUMI_BLADE)
                && es.slime$weight() > .3f) {
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
            state.rightHandItemStack = net.minecraft.world.item.ItemStack.EMPTY;
            state.leftHandItemStack = net.minecraft.world.item.ItemStack.EMPTY;
            state.rightArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            state.leftArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
        }
        if (entity.isDeadOrDying() && DeathFxRenderer.hidesBody(entity.getUUID())) state.isInvisible = true;
    }
}

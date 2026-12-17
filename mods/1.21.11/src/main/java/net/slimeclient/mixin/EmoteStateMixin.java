package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.slimeclient.emote.EmoteState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Emotes: the render state carries the emote from the player to the model. */
@Mixin(HumanoidRenderState.class)
public class EmoteStateMixin implements EmoteState {
    @Unique private int slime$emoteId;
    @Unique private float slime$emoteTime, slime$emoteRise, slime$emoteWeight;

    @Override
    public void slime$emote(int id, float time, float rise, float weight) {
        slime$emoteId = id;
        slime$emoteTime = time;
        slime$emoteRise = rise;
        slime$emoteWeight = weight;
    }

    @Override public int slime$id() { return slime$emoteId; }
    @Override public float slime$time() { return slime$emoteTime; }
    @Override public float slime$rise() { return slime$emoteRise; }
    @Override public float slime$weight() { return slime$emoteWeight; }

    @Unique private net.slimeclient.emote.KurumiDuel.View slime$duelView;

    @Override public void slime$setDuel(net.slimeclient.emote.KurumiDuel.View v) { slime$duelView = v; }
    @Override public net.slimeclient.emote.KurumiDuel.View slime$duel() { return slime$duelView; }
}
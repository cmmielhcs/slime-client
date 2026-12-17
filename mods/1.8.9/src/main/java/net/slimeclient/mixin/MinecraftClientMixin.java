package net.slimeclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.slimeclient.DevTest;
import net.slimeclient.SlimeClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void slime$tick(CallbackInfo ci) {
        SlimeClient.tick();
        if (DevTest.ON) DevTest.tick((MinecraftClient) (Object) this);
    }
}
package net.slimeclient.fml.mixin;

import net.minecraft.client.Minecraft;
import net.slimeclient.fml.FmlEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NeoForge: start like Fabric's client entrypoint, right before the options are made, so the mod's keys load with them.
 * Only applied where the Mixin build allows injecting mid-constructor (see FmlMixinPlugin); Forge uses the RETURN boot.
 */
@Mixin(Minecraft.class)
public class FmlMinecraftEarlyMixin {
    @Inject(method = "<init>", at = @At(value = "NEW", target = "net/minecraft/client/Options"), require = 0)
    private void slime$bootEarly(CallbackInfo ci) {
        FmlEntry.boot();
    }
}

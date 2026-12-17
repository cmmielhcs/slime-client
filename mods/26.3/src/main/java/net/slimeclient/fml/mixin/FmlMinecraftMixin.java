package net.slimeclient.fml.mixin;

import net.minecraft.client.Minecraft;
import net.slimeclient.fml.FmlEntry;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: start, client tick and shutdown (Fabric gets these from Fabric API). */
@Mixin(Minecraft.class)
public class FmlMinecraftMixin {
    /** fallback start (Forge); on NeoForge FmlMinecraftEarlyMixin already started it */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void slime$boot(CallbackInfo ci) {
        FmlEntry.boot();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void slime$endTick(CallbackInfo ci) {
        Hooks.endTick((Minecraft) (Object) this);
    }

    @Inject(method = "exitWorldAndClose", at = @At("HEAD"))
    private void slime$stopping(CallbackInfo ci) {
        Hooks.stopping((Minecraft) (Object) this);
    }
}

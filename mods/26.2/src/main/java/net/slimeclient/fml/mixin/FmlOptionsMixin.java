package net.slimeclient.fml.mixin;

import net.minecraft.client.Options;
import net.slimeclient.fml.FmlEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: the mod's keys in Controls and saved with the options (Fabric: KeyBindingHelper). */
@Mixin(Options.class)
public class FmlOptionsMixin {
    @Inject(method = "load()V", at = @At("HEAD"))
    private void slime$keys(CallbackInfo ci) {
        Options o = (Options) (Object) this;
        ((FmlKeysAccessor) o).slime$setKeyMappings(FmlEntry.withKeys(o.keyMappings));
    }
}

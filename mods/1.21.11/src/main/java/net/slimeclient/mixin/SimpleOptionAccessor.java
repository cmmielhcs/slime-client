package net.slimeclient.mixin;

import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OptionInstance.class)
public interface SimpleOptionAccessor {
    /** Writes the value directly, bypassing range validation (used by Fullbright). */
    @Accessor("value")
    void slime$setValue(Object value);
}
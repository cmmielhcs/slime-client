package net.slimeclient.mixin;

import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Replay (2.32): all of your player's synced values (pose, crouching, elytra, using an item …). */
@Mixin(SynchedEntityData.class)
public interface ReplayDataAccess {
    @Accessor("itemsById")
    SynchedEntityData.DataItem<?>[] slime$items();
}

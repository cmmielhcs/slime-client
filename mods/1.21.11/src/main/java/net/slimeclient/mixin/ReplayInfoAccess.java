package net.slimeclient.mixin;

import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.EnumSet;
import java.util.List;

/** Replay (2.32): a tab-list packet made from what the client knows (there is no server player to make it from). */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface ReplayInfoAccess {
    @Mutable
    @Accessor("actions")
    void slime$setActions(EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions);

    @Mutable
    @Accessor("entries")
    void slime$setEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}

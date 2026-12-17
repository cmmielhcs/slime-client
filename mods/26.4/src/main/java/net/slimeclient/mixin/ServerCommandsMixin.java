package net.slimeclient.mixin;

import net.minecraft.commands.Commands;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The commands of a real server (/op, /deop, /ban, /whitelist and so on) in your own worlds too, for Host World. */
@Mixin(Commands.class)
public class ServerCommandsMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "registerVanillaCommands", at = @At(value = "FIELD", target = "Lnet/minecraft/commands/Commands$CommandSelection;includeDedicated:Z", opcode = Opcodes.GETFIELD))
    private static boolean slime$dedicated(Commands.CommandSelection selection, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> slime$original) {
        return true;
    }
}

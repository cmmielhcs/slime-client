package net.slimeclient.mixin;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A post pass's uniform buffers may be written later (the sky and the wet ground update their settings every frame). */
@Mixin(PostPass.class)
public class PostPassMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createBuffer(Ljava/util/function/Supplier;ILjava/nio/ByteBuffer;)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"), index = 1)
    private int slime$writable(int usage) {
        return usage | GpuBuffer.USAGE_COPY_DST;
    }
}
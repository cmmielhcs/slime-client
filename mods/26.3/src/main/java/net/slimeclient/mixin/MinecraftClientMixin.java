package net.slimeclient.mixin;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.slimeclient.SlimeClient;
import net.slimeclient.gui.SlimeTitleScreen;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftClientMixin {
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void slime$title(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(SlimeClient.NAME + " " + SlimeClient.VERSION + "  |  Minecraft " + SharedConstants.getCurrentVersion().name());
    }

    /** Target / Item Highlight: the marked entity gets the glowing outline (its colour comes from EntityMixin). */
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void slime$glow(net.minecraft.world.entity.Entity e, CallbackInfoReturnable<Boolean> cir) {
        if (ModuleManager.TARGET.outlines(e)) cir.setReturnValue(true);
        else if (e instanceof net.minecraft.world.entity.item.ItemEntity it && ModuleManager.ITEM_HIGHLIGHT.glow.on() && ModuleManager.ITEM_HIGHLIGHT.matches(it.getItem())
                && net.slimeclient.util.Visibility.visible(it)) {
            // only items you can actually see – no outlines through walls
            cir.setReturnValue(true);
        }
    }
}
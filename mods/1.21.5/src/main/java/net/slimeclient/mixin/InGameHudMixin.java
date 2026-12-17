package net.slimeclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

@Mixin(Gui.class)
public class InGameHudMixin {
    /** Swaps the vanilla crosshair sprite for the custom one (the attack indicator stays vanilla). */
    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V",
            ordinal = 0))
    private void slime$crosshair(GuiGraphics ctx, java.util.function.Function<ResourceLocation, net.minecraft.client.renderer.RenderType> pipeline, ResourceLocation texture, int x, int y, int w, int h, Operation<Void> original) {
        if (!ModuleManager.CROSSHAIR.isEnabled()) {
            original.call(ctx, pipeline, texture, x, y, w, h);
            return;
        }
        // drawn with normal blending, so its colours stay as picked (vanilla inverts the background)
        ModuleManager.CROSSHAIR.draw(ctx);
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void slime$hideEffects(GuiGraphics ctx, DeltaTracker counter, CallbackInfo ci) {
        if (ModuleManager.POTIONS.isEnabled() && ModuleManager.POTIONS.hideVanilla.on()) ci.cancel();
    }

    /** Better Hearts: health over 20 recolours one row instead of stacking rows, so everything above it moves down. */
    @WrapOperation(method = {"renderPlayerHealth", "renderHealthLevel" /* NeoForge */}, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I", ordinal = 2))
    private int slime$oneHeartRow(float rows, Operation<Integer> original) {
        return ModuleManager.BETTER_HEARTS.isEnabled() ? 1 : original.call(rows);
    }

    @Inject(method = "renderHearts", at = @At("HEAD"), cancellable = true)
    private void slime$hearts(GuiGraphics ctx, Player player, int x, int y, int rowHeight, int regenIndex, float maxHealth, int health,
                              int displayHealth, int absorption, boolean blinking, CallbackInfo ci) {
        if (!ModuleManager.BETTER_HEARTS.isEnabled()) return;
        ModuleManager.BETTER_HEARTS.draw(ctx, player, x, y, regenIndex, maxHealth, health, displayHealth, absorption, blinking);
        ci.cancel();
    }

    /** Scoreboard module: it draws the sidebar itself (movable, scalable), so the vanilla one is skipped. */
    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void slime$scoreboard(GuiGraphics ctx, net.minecraft.world.scores.Objective objective, CallbackInfo ci) {
        if (ModuleManager.SCOREBOARD != null && ModuleManager.SCOREBOARD.isEnabled()) ci.cancel();
    }

    /** Better Armor Bar: every armor point in the colour of the piece it comes from. */
    @Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
    private static void slime$armor(GuiGraphics ctx, Player player, int baseY, int rows, int rowHeight, int x, CallbackInfo ci) {
        if (!ModuleManager.BETTER_ARMOR.isEnabled()) return;
        ModuleManager.BETTER_ARMOR.draw(ctx, player, x, baseY - (rows - 1) * rowHeight - 10);
        ci.cancel();
    }
}
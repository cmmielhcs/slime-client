package net.slimeclient.mixin;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.util.Render2D;
import net.slimeclient.util.SlimeToast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Advancement toasts in the Slime look: "GOAL REACHED!" as the label, the advancement's name as the title. */
@Mixin(AdvancementToast.class)
public abstract class ToastAdvancementMixin {
    @Shadow @Final private AdvancementHolder advancement;
    @Shadow @Final private ItemStack iconItem; // ICON_FIELD

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void slime$draw(GuiGraphicsExtractor ctx, Font font, long time, CallbackInfo ci) {
        DisplayInfo d = advancement.value().display().orElse(null);
        if (d == null) return;
        ci.cancel();
        Toast t = (Toast) this;
        int w = t.width(), h = t.height();
        AdvancementType type = d.getType();
        int accent = type == AdvancementType.CHALLENGE ? SlimeToast.CHALLENGE : type == AdvancementType.GOAL ? SlimeToast.GOAL : Render2D.ACCENT;
        SlimeToast.card(ctx, w, h, accent);
        SlimeToast.item(ctx, iconItem, 8, h / 2 - 10, accent);
        SlimeToast.label(ctx, type.getDisplayName().getString(), 33, 7, accent);
        Render2D.text(ctx, SlimeToast.line(font, d.getTitle(), w - 50), 33, 16, Render2D.TEXT, 1, false);
        SlimeToast.badge(ctx, w);
    }
}

package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.util.Render2D;
import net.slimeclient.util.SlimeToast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Recipe toasts in the Slime look: "NEW RECIPE" and the name of the item you can now craft. */
@Mixin(RecipeToast.class)
public abstract class ToastRecipeMixin {
    @Shadow @Final private List<?> recipeItems;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void slime$draw(GuiGraphicsExtractor ctx, Font font, long time, CallbackInfo ci) {
        if (recipeItems.isEmpty()) return;
        ci.cancel();
        Toast t = (Toast) this;
        int w = t.width(), h = t.height(), n = recipeItems.size();
        ItemStack item = ((ToastRecipeEntryAccessor) recipeItems.get((int) (time / Math.max(1, 5000 / n) % n))).slime$unlocked();
        int accent = SlimeToast.RECIPE;
        SlimeToast.card(ctx, w, h, accent);
        SlimeToast.item(ctx, item, 8, h / 2 - 10, accent);
        SlimeToast.label(ctx, n > 1 ? n + " new recipes" : "New recipe", 33, 7, accent);
        Render2D.text(ctx, SlimeToast.line(font, item.getHoverName(), w - 50), 33, 16, Render2D.TEXT, 1, false);
        SlimeToast.badge(ctx, w);
    }
}

package net.slimeclient.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Item Highlight → Inventory Highlight (2.25): the picked items in inventories and chests get a softly pulsing glow in
 * the outline colour behind them and are drawn a little bigger, so they jump out of a full inventory.
 */
@Mixin(AbstractContainerScreen.class)
public class InventoryHighlightMixin {
    @Unique private boolean slime$scaled;

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void slime$before(GuiGraphicsExtractor ctx, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        slime$scaled = false;
        var hl = ModuleManager.ITEM_HIGHLIGHT;
        if (hl == null || !hl.isEnabled() || !hl.inventory.on() || !slot.hasItem() || !hl.matches(slot.getItem())) return;
        int x = slot.x, y = slot.y;
        int rgb = hl.color.argb() & 0xFFFFFF;
        float pulse = 0.75f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 260.0);
        // a soft glow: wider and fainter outside, stronger inside, and a crisp frame
        ctx.fill(x - 1, y - 1, x + 17, y + 17, ((int) (0x60 * pulse) << 24) | rgb);
        ctx.fill(x + 2, y + 2, x + 14, y + 14, ((int) (0x50 * pulse) << 24) | rgb);
        int frame = 0xFF000000 | rgb;
        ctx.fill(x, y, x + 16, y + 1, frame);
        ctx.fill(x, y + 15, x + 16, y + 16, frame);
        ctx.fill(x, y + 1, x + 1, y + 15, frame);
        ctx.fill(x + 15, y + 1, x + 16, y + 15, frame);
        ctx.fill(x - 1, y - 1, x + 17, y, frame);
        ctx.fill(x - 1, y + 16, x + 17, y + 17, frame);
        ctx.fill(x - 1, y, x, y + 16, frame);
        ctx.fill(x + 16, y, x + 17, y + 16, frame);
        float s = hl.inventoryScale.f();
        if (s > 1.001f) {
            var m = ctx.pose();
            m.pushMatrix();
            m.translate(x + 8, y + 8);
            m.scale(s, s);
            m.translate(-(x + 8), -(y + 8));
            slime$scaled = true;
        }
    }

    @Inject(method = "extractSlot", at = @At("RETURN"))
    private void slime$after(GuiGraphicsExtractor ctx, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (slime$scaled) {
            ctx.pose().popMatrix();
            slime$scaled = false;
        }
    }
}

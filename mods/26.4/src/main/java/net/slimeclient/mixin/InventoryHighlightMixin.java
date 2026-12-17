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
@Mixin(net.minecraft.client.gui.components.inventory.SlotWidget.class)
public abstract class InventoryHighlightMixin extends net.minecraft.client.gui.components.AbstractWidget {
    private InventoryHighlightMixin() { super(0, 0, 0, 0, null); }
    @org.spongepowered.asm.mixin.Shadow public abstract Slot slot();

    @Unique private boolean slime$scaled;

    // 26.4: each slot is a SlotWidget; the item sits at getX() + 1, getY() + 1 in screen space
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void slime$before(GuiGraphicsExtractor ctx, CallbackInfo ci) {
        Slot slot = slot();
        slime$scaled = false;
        var hl = ModuleManager.ITEM_HIGHLIGHT;
        if (hl == null || !hl.isEnabled() || !hl.inventory.on() || !slot.hasItem() || !hl.matches(slot.getItem())) return;
        int x = getX() + 1, y = getY() + 1;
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

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void slime$flash(GuiGraphicsExtractor ctx, CallbackInfo ci) {
        if (net.slimeclient.sort.SmartSort.FLASH.isEmpty()) return;
        Slot slot = slot();
        Long t = net.slimeclient.sort.SmartSort.FLASH.get(slot.index);
        if (t == null) return;
        float a = 1 - (System.currentTimeMillis() - t) / 600f;
        if (a <= 0) {
            net.slimeclient.sort.SmartSort.FLASH.remove(slot.index);
            return;
        }
        int x = getX() + 1, y = getY() + 1;
        ctx.fill(x - 1, y - 1, x + 17, y + 17, ((int) (0x90 * a) << 24) | (net.slimeclient.util.Render2D.ACCENT & 0xFFFFFF));
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void slime$after(GuiGraphicsExtractor ctx, CallbackInfo ci) {
        if (slime$scaled) {
            ctx.pose().popMatrix();
            slime$scaled = false;
        }
    }
}

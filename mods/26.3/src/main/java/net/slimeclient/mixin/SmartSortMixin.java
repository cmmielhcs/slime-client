package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.sort.SmartSort;
import net.slimeclient.util.Render2D;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Smart Sort (2.26): small sort buttons on chests / shulker boxes / the inventory, the "save layout" button in the
 * inventory, the Sort key (R) over a slot, and a short glow on the slots that just got their item.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class SmartSortMixin {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow @Final protected int imageWidth;
    @Shadow @Final protected int imageHeight;
    @Shadow protected Slot hoveredSlot;
    @Shadow @Final protected AbstractContainerMenu menu;

    @Unique private static final int S = 11;

    @Unique
    private boolean slime$on() {
        var m = ModuleManager.SMART_SORT;
        return m != null && m.isEnabled() && SmartSort.hasInventory(menu) && Minecraft.getInstance().player != null;
    }

    /** The buttons here: {x, y, kind} – kind 0 = sort the container, 1 = sort the inventory, 2 = save the layout. */
    @Unique
    private int[][] slime$buttons() {
        if (!slime$on() || !ModuleManager.SMART_SORT.buttons.on()) return new int[0][];
        int right = leftPos + imageWidth - 7 - S;
        if (menu instanceof InventoryMenu) return new int[][]{{right, topPos + 4, 1}, {right - S - 3, topPos + 4, 2}};
        int inv = topPos + imageHeight - 96 + 1;
        if (SmartSort.isStorage(menu)) return new int[][]{{right, topPos + 4, 0}, {right, inv, 1}};
        return new int[][]{{right, inv, 1}};
    }

    @Inject(method = "extractContents", at = @At("RETURN"))
    private void slime$drawButtons(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        String tip = null;
        int tipX = 0, tipY = 0;
        for (int[] b : slime$buttons()) {
            boolean hover = mouseX >= b[0] && mouseX < b[0] + S && mouseY >= b[1] && mouseY < b[1] + S;
            boolean busy = SmartSort.running();
            int accent = 0xFF000000 | (Render2D.ACCENT & 0xFFFFFF);
            Render2D.roundRect(ctx, b[0], b[1], S, S, 2.5f, hover ? 0xE0222B25 : 0xB0161C18);
            if (hover) Render2D.roundOutline(ctx, b[0], b[1], S, S, 2.5f, 1, accent);
            int ic = hover || busy ? accent : 0xFFD8E0DA;
            int x = b[0], y = b[1];
            if (b[2] == 2) {
                // a 3×3 grid: "this layout"; lit when a layout is saved
                int gc = SmartSort.hasLayout() ? accent : ic;
                for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) ctx.fill(x + 2 + i * 3, y + 2 + j * 3, x + 4 + i * 3, y + 4 + j * 3, gc);
            } else {
                // three bars getting shorter, and a little arrow down
                ctx.fill(x + 2, y + 2, x + 7, y + 3, ic);
                ctx.fill(x + 2, y + 5, x + 6, y + 6, ic);
                ctx.fill(x + 2, y + 8, x + 5, y + 9, ic);
                ctx.fill(x + 8, y + 2, x + 9, y + 9, ic);
                ctx.fill(x + 7, y + 7, x + 10, y + 8, ic);
            }
            if (hover) {
                tip = switch (b[2]) {
                    case 0 -> "Sort this container  §7(R)";
                    case 1 -> SmartSort.hasLayout() ? "Sort inventory by your layout  §7(R)" : "Sort inventory  §7(R)";
                    default -> SmartSort.hasLayout() ? "Save layout again  §7· right-click clears it" : "Save this as your layout";
                };
                tipX = b[0] + S / 2;
                tipY = b[1] - 12;
            }
        }
        if (tip != null) {
            float w = Render2D.width(tip.replaceAll("§.", "")) + 8;
            float tx = Math.max(2, tipX - w / 2);
            Render2D.roundRect(ctx, tx, tipY - 1, w, 11, 3, 0xF0101512);
            Render2D.text(ctx, tip, tx + 4, tipY + 1, 0xFFF2F5F3, 1, false);
        }
    }

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void slime$flash(GuiGraphicsExtractor ctx, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (SmartSort.FLASH.isEmpty()) return;
        Long t = SmartSort.FLASH.get(slot.index);
        if (t == null) return;
        float a = 1 - (System.currentTimeMillis() - t) / 600f;
        if (a <= 0) {
            SmartSort.FLASH.remove(slot.index);
            return;
        }
        int rgb = Render2D.ACCENT & 0xFFFFFF;
        ctx.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, ((int) (0x90 * a) << 24) | rgb);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void slime$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        double mx = event.x(), my = event.y();
        for (int[] b : slime$buttons()) {
            if (mx < b[0] || mx >= b[0] + S || my < b[1] || my >= b[1] + S) continue;
            if (b[2] == 2) {
                if (net.slimeclient.util.Mouse.btn(event.button()) == 1) SmartSort.clearLayout();
                else SmartSort.saveLayout();
                net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.CLICK);
            } else if (net.slimeclient.util.Mouse.btn(event.button()) == 0) {
                SmartSort.start(b[2] == 0 ? SmartSort.Region.CONTAINER : SmartSort.Region.INVENTORY);
            }
            cir.setReturnValue(true);
            return;
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void slime$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (SlimeClient.sortKey == null || !slime$on() || !SlimeClient.sortKey.matches(event)) return;
        var inv = Minecraft.getInstance().player.getInventory();
        SmartSort.Region r;
        if (hoveredSlot != null) r = hoveredSlot.container == inv ? SmartSort.Region.INVENTORY : SmartSort.Region.CONTAINER;
        else r = SmartSort.isStorage(menu) ? SmartSort.Region.CONTAINER : SmartSort.Region.INVENTORY;
        if (r == SmartSort.Region.CONTAINER && !SmartSort.isStorage(menu)) return;
        SmartSort.start(r);
        cir.setReturnValue(true);
    }
}

package net.slimeclient.module.impl;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Shulker Preview: the contents of a shulker box (or any item that stores items) as a grid in its tooltip. Shift shows
 * it, Alt switches between the slots as they are and a compact list of each item with its total.
 */
public final class ShulkerPreviewModule extends Module {
    private static final int SLOT = 18, PAD = 4, COLUMNS = 9, BOX_SLOTS = 27;
    /** The undyed shulker box. */
    private static final int PLAIN_BOX = 0x8E6A9E, NO_COLOR = 0xC6C6C6;

    public final Setting.Bool always = add(new Setting.Bool("Always Show", false));
    public final Setting.Bool compact = add(new Setting.Bool("Compact", false));
    public final Setting.Bool boxColor = add(new Setting.Bool("Box Color", true));

    public ShulkerPreviewModule() {
        super("Shulker Preview", "Shows what is inside shulker boxes when you hover over them.", Category.RENDER, false);
        net.slimeclient.platform.Hooks.TOOLTIP.add(data -> data instanceof Preview p ? new Panel(p) : null);
    }

    private static boolean held(int left, int right) {
        long window = Minecraft.getInstance().getWindow().handle();
        return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
    }

    private static boolean altHeld() {
        return held(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT);
    }

    private boolean showing() {
        return always.on() || held(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    /** The preview of this item, or null when vanilla's tooltip stays. */
    public Optional<TooltipComponent> image(ItemStack stack) {
        if (!isEnabled() || !showing()) return null;
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null || contents.nonEmptyItemCopyStream().findAny().isEmpty()) return null;
        DyeColor dye = Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock box ? box.getColor() : null;
        boolean isBox = Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock;
        int color = !boxColor.on() ? NO_COLOR : dye != null ? dye.getTextureDiffuseColor() & 0xFFFFFF : isBox ? PLAIN_BOX : NO_COLOR;
        List<ItemStack> slots = new ArrayList<>(contents.allItemsCopyStream().toList());
        if (compact.on() != altHeld()) {
            slots = merged(slots);
            return Optional.of(new Preview(slots, Math.min(COLUMNS, slots.size()), (slots.size() + COLUMNS - 1) / COLUMNS, color));
        }
        int size = isBox ? Math.max(BOX_SLOTS, slots.size()) : slots.size();
        return Optional.of(new Preview(slots, COLUMNS, (size + COLUMNS - 1) / COLUMNS, color));
    }

    /** Each different item once with its total, the most first. */
    private static List<ItemStack> merged(List<ItemStack> slots) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : slots) {
            if (s.isEmpty()) continue;
            ItemStack same = out.stream().filter(o -> ItemStack.isSameItemSameComponents(o, s)).findFirst().orElse(null);
            if (same != null) same.setCount(same.getCount() + s.getCount());
            else out.add(s.copy());
        }
        out.sort(Comparator.comparingInt(ItemStack::getCount).reversed());
        return out;
    }

    /** Replaces vanilla's list of the first items; false when the module is off and that list stays. */
    public boolean lines(long stacks, Consumer<Component> out) {
        if (!isEnabled() || stacks == 0) return false;
        out.accept(Component.literal("Contains " + stacks + (stacks == 1 ? " stack" : " stacks")).withStyle(ChatFormatting.GRAY));
        boolean compactNow = compact.on() != altHeld();
        out.accept(Component.literal(showing() ? "Hold Alt for the " + (compactNow ? "full" : "compact") + " view" : "Hold Shift to preview").withStyle(ChatFormatting.DARK_GRAY));
        return true;
    }

    private static String amount(int n) {
        return n < 1000 ? Integer.toString(n) : n % 1000 < 100 ? n / 1000 + "k" : n / 1000 + "." + n % 1000 / 100 + "k";
    }

    private static int shade(int rgb, float k) {
        int r = (rgb >> 16 & 255), g = (rgb >> 8 & 255), b = (rgb & 255);
        int t = k < 0 ? 0 : 255;
        float a = Math.abs(k);
        return 0xFF000000 | Math.round(r + (t - r) * a) << 16 | Math.round(g + (t - g) * a) << 8 | Math.round(b + (t - b) * a);
    }

    public record Preview(List<ItemStack> slots, int columns, int rows, int color) implements TooltipComponent {}

    private record Panel(Preview p) implements ClientTooltipComponent {
        @Override
        public int getHeight(Font font) {
            return p.rows * SLOT + PAD * 2 + 2;
        }

        @Override
        public int getWidth(Font font) {
            return p.columns * SLOT + PAD * 2;
        }

        @Override
        public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor ctx) {
            int right = x + p.columns * SLOT + PAD * 2, bottom = y + p.rows * SLOT + PAD * 2;
            ctx.fill(x, y, right, bottom, shade(p.color, -0.45f));
            ctx.fill(x + 1, y + 1, right - 1, bottom - 1, shade(p.color, 0.12f));
            for (int i = 0; i < p.columns * p.rows; i++) {
                int sx = x + PAD + i % p.columns * SLOT, sy = y + PAD + i / p.columns * SLOT;
                ctx.fill(sx, sy, sx + SLOT, sy + SLOT, shade(p.color, 0.45f));
                ctx.fill(sx, sy, sx + SLOT - 1, sy + SLOT - 1, shade(p.color, -0.55f));
                ctx.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, shade(p.color, -0.28f));
            }
            for (int i = 0; i < p.slots.size() && i < p.columns * p.rows; i++) {
                ItemStack s = p.slots.get(i);
                if (s.isEmpty()) continue;
                int sx = x + PAD + i % p.columns * SLOT + 1, sy = y + PAD + i / p.columns * SLOT + 1;
                ctx.item(s, sx, sy);
                ctx.itemDecorations(font, s, sx, sy, s.getCount() > 1 ? amount(s.getCount()) : null);
            }
        }
    }
}

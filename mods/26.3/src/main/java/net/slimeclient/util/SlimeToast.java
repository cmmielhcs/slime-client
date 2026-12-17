package net.slimeclient.util;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.SlimeClient;

import java.util.List;
import java.util.Locale;

/**
 * The Slime look for Minecraft's toasts (advancements, recipes, tips, system messages): a dark card with an
 * accent edge, an icon box, a small coloured label that says what kind of notification it is, and the Slime logo.
 * The mixins in {@code net.slimeclient.mixin.Toast*} draw every vanilla toast with it.
 */
public final class SlimeToast {
    private SlimeToast() {}

    private static final Identifier LOGO = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "icon.png");
    public static final int GOAL = 0xFF5CC8FF, CHALLENGE = 0xFFD27BFF, RECIPE = 0xFFFFC14D, TIP = 0xFF6FE3C8;

    /** The card behind everything, {@code w}×{@code h} at 0,0 (the toast's own space). */
    public static void card(GuiGraphicsExtractor ctx, int w, int h, int accent) {
        Render2D.glow(ctx, 0, 0, w, h, 6, (accent & 0xFFFFFF) | 0x46000000, 3);
        Render2D.roundRect(ctx, 0, 0, w, h, 6, 0xF40C110E);
        Render2D.roundOutline(ctx, 0, 0, w, h, 6, 1, (accent & 0xFFFFFF) | 0x80000000);
        Render2D.roundRect(ctx, 2, 6, 2, h - 12, 1, accent);
    }

    /** The small Slime logo in the top right corner: every notification is clearly the client's. */
    public static void badge(GuiGraphicsExtractor ctx, int w) {
        Render2D.texture(ctx, LOGO, w - 12, 4, 8, 8, 0, 0, 128, 128, 128, 128, 0.95f);
    }

    /** A 20×20 box in the accent colour for the toast's icon. */
    public static void iconBox(GuiGraphicsExtractor ctx, int x, int y, int accent) {
        Render2D.roundRect(ctx, x, y, 20, 20, 5, (accent & 0xFFFFFF) | 0x2E000000);
        Render2D.roundOutline(ctx, x, y, 20, 20, 5, 1, (accent & 0xFFFFFF) | 0x50000000);
    }

    public static void item(GuiGraphicsExtractor ctx, ItemStack stack, int x, int y, int accent) {
        iconBox(ctx, x, y, accent);
        if (stack != null && !stack.isEmpty()) ctx.fakeItem(stack, x + 2, y + 2);
    }

    /** The Slime logo in the icon box (system messages have no icon of their own). */
    public static void logo(GuiGraphicsExtractor ctx, int x, int y, int accent) {
        iconBox(ctx, x, y, accent);
        Render2D.texture(ctx, LOGO, x + 3, y + 3, 14, 14, 0, 0, 128, 128, 128, 128, 1);
    }

    /** The label above the title: what kind of notification this is. */
    public static void label(GuiGraphicsExtractor ctx, String s, float x, float y, int accent) {
        Render2D.text(ctx, s.toUpperCase(Locale.ROOT), x, y, accent, 0.62f, false);
    }

    /** {@code c} on one line of at most {@code maxW} pixels. */
    public static FormattedCharSequence line(Font font, Component c, int maxW) {
        List<FormattedCharSequence> l = font.split(c, maxW);
        return l.isEmpty() ? FormattedCharSequence.EMPTY : l.get(0);
    }

    /** The toast ids the client itself uses (labelled "SLIME CLIENT"; Minecraft's own say "NOTICE"). */
    private static final java.util.Set<Object> OURS = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public static <T> T mark(T id) {
        OURS.add(id);
        return id;
    }

    public static boolean ours(Object id) {
        return id != null && OURS.contains(id);
    }

    /** {@code s} without its own text colours (Minecraft colours some lines dark purple for its light toast). */
    public static FormattedCharSequence plain(FormattedCharSequence s) {
        return sink -> s.accept((i, style, cp) -> sink.accept(i, style.withColor((net.minecraft.network.chat.TextColor) null), cp));
    }

    public static void bar(GuiGraphicsExtractor ctx, int w, int h, float p, int accent) {
        Render2D.roundRect(ctx, 8, h - 5, w - 16, 2, 1, 0x30FFFFFF);
        Render2D.roundRect(ctx, 8, h - 5, Math.max(2, (w - 16) * Math.max(0, Math.min(1, p))), 2, 1, accent);
    }
}

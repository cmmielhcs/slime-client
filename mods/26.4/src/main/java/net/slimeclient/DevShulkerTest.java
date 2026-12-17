package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.slimeclient.module.ModuleManager;

import java.util.ArrayList;
import java.util.List;

/** SLIME_SHULKERTEST=1 with -Puitest: the tooltip of a filled shulker box in each mode of Shulker Preview. */
final class DevShulkerTest {
    static final boolean ON = System.getenv("SLIME_SHULKERTEST") != null;
    private static ItemStack box;

    private DevShulkerTest() {}

    private static final class TipScreen extends Screen {
        TipScreen() {
            super(Component.literal("Shulker test"));
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
            ctx.fill(0, 0, width, height, 0xFF404040);
            ctx.setTooltipForNextFrame(font, box, 40, 40);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Shulker test: {}", msg.getString()));
    }

    static void tick(Minecraft mc, int w) {
        var m = ModuleManager.SHULKER_PREVIEW;
        switch (w) {
            case 20 -> {
                List<ItemStack> items = new ArrayList<>();
                for (int i = 0; i < 27; i++) items.add(ItemStack.EMPTY);
                items.set(0, new ItemStack(Items.DIAMOND, 64));
                items.set(1, new ItemStack(Items.DIAMOND, 64));
                items.set(4, new ItemStack(Items.TOTEM_OF_UNDYING));
                items.set(9, new ItemStack(Items.GOLDEN_APPLE, 12));
                items.set(13, new ItemStack(Items.DIAMOND_SWORD));
                items.set(26, new ItemStack(Items.ENDER_PEARL, 16));
                box = new ItemStack(Items.SHULKER_BOX);
                box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
                m.setEnabled(true);
                m.always.set(true);
                mc.gui.setScreen(new TipScreen());
            }
            case 30 -> shot(mc, "shulker_1_full.png");
            case 32 -> m.compact.set(true);
            case 40 -> shot(mc, "shulker_2_compact.png");
            case 42 -> {
                m.compact.set(false);
                m.boxColor.set(false);
            }
            case 50 -> shot(mc, "shulker_3_no_color.png");
            case 52 -> {
                m.boxColor.set(true);
                m.always.set(false);
            }
            case 60 -> shot(mc, "shulker_4_hint.png");
            case 62 -> m.setEnabled(false);
            case 70 -> shot(mc, "shulker_5_off.png");
            case 80 -> mc.stop();
            default -> {}
        }
    }
}

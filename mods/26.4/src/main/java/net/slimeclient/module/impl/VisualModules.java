package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.slimeclient.SlimeClient;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.module.Module;
import net.slimeclient.module.PreviewArt;
import net.slimeclient.module.PreviewScene;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;
import net.slimeclient.util.TintedSprite;

import java.util.Locale;

/**
 * The visual modules of the 2.1 update: client theme and GUI sound, Feather-style hearts and armor bar, item
 * highlight, motion blur, saturation, aspect ratio, view model, afterimages, target and totem particles.
 */
public final class VisualModules {
    private VisualModules() {}

    static int shade(int argb, float f) {
        int r = Math.min(255, Math.round(((argb >> 16) & 255) * f)), g = Math.min(255, Math.round(((argb >> 8) & 255) * f)),
                b = Math.min(255, Math.round((argb & 255) * f));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    // ================================================================== theme
    public static final class Theme extends Module {
        public final Setting.Color accent = add(new Setting.Color("Accent", 0xFF7CFF6B));
        public final Setting.Color text = add(new Setting.Color("Text", 0xFFF2F5F3));
        public final Setting.Color background = add(new Setting.Color("Background", 0xFF0C100E));
        public final Setting.Choice style = add(new Setting.Choice("Style", "Solid", "Solid", "Liquid Glass"));
        public final Setting.Number clearness = add(new Setting.Number("Glass Clearness", 0.6, 0.2, 0.9, 0.05, ""));
        public final Setting.Color glassColor = add(new Setting.Color("Glass Color", 0xFF0C100E));
        public final Setting.Bool uiSounds = add(new Setting.Bool("UI Sounds", true));
        public final Setting.Bool hoverSounds = add(new Setting.Bool("Hover Sounds", true));
        public final Setting.Choice uiStyle = add(new Setting.Choice("UI Sound Style", "Soft", "Soft", "Glass", "Bubble", "Minimal"));
        public final Setting.Number uiVolume = add(new Setting.Number("UI Volume", 0.4, 0.05, 1, 0.05, ""));
        public final Setting.Bool openSound = add(new Setting.Bool("Sound on Open", true));
        public final Setting.Choice sound = add(new Setting.Choice("Sound", "Chime", "Chime", "Bell", "Pop", "Glass", "Bubble"));
        public final Setting.Number volume = add(new Setting.Number("Volume", 0.35, 0.05, 1, 0.05, ""));

        public Theme() {
            super("Client Theme", "Colours of the Slime menus and HUD, and the soft sound when the menu opens.", Category.RENDER, true);
        }

        /** Puts the theme's colours into the GUI (defaults when the module is off). */
        public void apply() {
            int acc = isEnabled() ? accent.argb() | 0xFF000000 : 0xFF7CFF6B;
            int txt = isEnabled() ? text.argb() | 0xFF000000 : 0xFFF2F5F3;
            int bg = isEnabled() ? background.argb() | 0xFF000000 : 0xFF0C100E;
            Render2D.ACCENT = acc;
            Render2D.ACCENT_DARK = shade(acc, 0.62f);
            Render2D.BG = bg;
            Render2D.TEXT = txt;
            Render2D.SUBTEXT = Render2D.lerpColor(txt, bg, 0.42f);
            ClickGuiScreen.PANEL = 0xF5000000 | (bg & 0xFFFFFF);
            ClickGuiScreen.SIDEBAR = shade(bg, 0.72f);
            ClickGuiScreen.CARD = Render2D.lerpColor(bg, txt, 0.045f);
            ClickGuiScreen.CARD_HOVER = Render2D.lerpColor(bg, txt, 0.075f);
            ClickGuiScreen.LINE = Render2D.lerpColor(bg, txt, 0.09f);
            Render2D.CHIP = 0xFF1A211D;
            Render2D.TRACK = 0xFF26302A;
            Render2D.GLASS = isEnabled() && style.is("Liquid Glass");
            if (Render2D.GLASS) {
                // tinted films over the blurred world: the panel takes the glass colour, the cards a paler shade of it
                int glass = glassColor.argb() & 0xFFFFFF, a = Math.round((1 - clearness.f()) * 255);
                float[] hsb = java.awt.Color.RGBtoHSB(glass >> 16 & 255, glass >> 8 & 255, glass & 255, null);
                int film = Render2D.lerpColor(0xFFFFFFFF, 0xFF000000 | glass, hsb[1] * hsb[2] * 0.6f) & 0xFFFFFF;
                Render2D.GLASS_TINT = a << 24 | glass;
                Render2D.SUBTEXT = Render2D.lerpColor(txt, bg, 0.26f);
                ClickGuiScreen.PANEL = Render2D.GLASS_TINT;
                ClickGuiScreen.SIDEBAR = 0x12000000 | film;
                ClickGuiScreen.CARD = 0x14000000 | film;
                ClickGuiScreen.CARD_HOVER = 0x26000000 | film;
                ClickGuiScreen.LINE = 0x24000000 | film;
                Render2D.CHIP = 0x1C000000 | film;
                Render2D.TRACK = 0x30000000 | film;
            }
        }

        public void playOpenSound() {
            if (!isEnabled() || !openSound.on() || mc.getSoundManager() == null) return;
            float v = volume.f();
            var sounds = mc.getSoundManager();
            switch (sound.get()) {
                case "Bell" -> sounds.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, 1.0f, v));
                case "Pop" -> sounds.play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.ITEM_PICKUP), 1.0f, v));
                case "Glass" -> sounds.play(SimpleSoundInstance.forUI(SoundEvents.GLASS.breakSound().orElseThrow(), 1.2f, v));
                case "Bubble" -> sounds.play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP), 1.0f, v));
                default -> {
                    // two soft notes a fifth apart, like a little "ding"
                    sounds.play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.AMETHYST_BLOCK_CHIME), 1.5f, v));
                    sounds.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 2.0f, v * 0.45f));
                }
            }
        }
        @Override
        public void onTick() {
            apply();
        }

        @Override
        public void onDisable() {
            apply();
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** A tiny Slime menu in the chosen colours: sidebar, a module card with its switch, text lines. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            int acc = accent.argb() | 0xFF000000, txt = text.argb() | 0xFF000000, bg = background.argb() | 0xFF000000;
            float px = x + 10, py = y + 18, pw = w - 20, ph = h - 26;
            Render2D.roundRect(ctx, px, py, pw, ph, 6, Render2D.alpha(bg, alpha));
            Render2D.roundRect(ctx, px, py, 22, ph, 6, Render2D.alpha(shade(bg, 0.72f), alpha));
            for (int i = 0; i < 4; i++) Render2D.roundRect(ctx, px + 7, py + 8 + i * 14, 8, 8, 2, Render2D.alpha(i == 1 ? acc : Render2D.lerpColor(bg, txt, 0.3f), alpha));
            float t = PreviewArt.time();
            for (int k = 0; k < 3; k++) {
                float cy = py + 8 + k * 26;
                if (cy + 22 > py + ph) break;
                Render2D.roundRect(ctx, px + 28, cy, pw - 34, 22, 4, Render2D.alpha(Render2D.lerpColor(bg, txt, 0.06f), alpha));
                float room = pw - 34 - 38;
                PreviewArt.rect(ctx, px + 34, cy + 6, room * (0.7f - k * 0.12f), 3, Render2D.alpha(txt, alpha));
                PreviewArt.rect(ctx, px + 34, cy + 13, room * (0.95f - k * 0.15f), 2, Render2D.alpha(Render2D.lerpColor(txt, bg, 0.42f), alpha));
                boolean on = k != 1 || (t % 2.4f) < 1.2f;
                float sw = px + pw - 26;
                Render2D.roundRect(ctx, sw, cy + 7, 16, 8, 4, Render2D.alpha(on ? acc : Render2D.lerpColor(bg, txt, 0.15f), alpha));
                Render2D.roundRect(ctx, on ? sw + 9 : sw + 1, cy + 8, 6, 6, 3, Render2D.alpha(0xFFFFFFFF, alpha));
            }
        }
    }

    // ================================================================== hearts (Feather style)
    public static final class BetterHearts extends Module {
        public final Setting.Color row2 = add(new Setting.Color("Health 21-40", 0xFFFF9F2E));
        public final Setting.Color row3 = add(new Setting.Color("Health 41-60", 0xFF4DE84D));
        public final Setting.Color row4 = add(new Setting.Color("Health 61+", 0xFF4DD8FF));
        public final Setting.Bool healthText = add(new Setting.Bool("Show Health Number", false));

        public BetterHearts() {
            super("Better Hearts", "Minecraft's hearts in a single row: each extra 20 health colours them anew instead of stacking rows.", Category.HUD, false);
        }

        private int layerColor(int layer) {
            return switch (layer) {
                case 1 -> row2.argb(0.25f);
                case 2 -> row3.argb(0.5f);
                default -> row4.argb(0.75f);
            };
        }

        /** A heart of Minecraft's: layer 0 exactly as it is, every layer above that in its colour. */
        private void icon(GuiGraphicsExtractor ctx, String sprite, int x, int y, int layer) {
            if (layer == 0) TintedSprite.vanilla(ctx, "hud/heart/" + sprite, x, y);
            else TintedSprite.draw(ctx, "hud/heart/" + sprite, x, y, 9, layerColor(layer));
        }

        /** Fills the hearts with {@code value} half hearts; the newest layer lies over the one before it. */
        private void fill(GuiGraphicsExtractor ctx, int value, int x, int[] ys, int count, String type, String blink, boolean colored) {
            if (value <= 0) return;
            int layer = (value - 1) / 20, rem = value - layer * 20;
            for (int i = 0; i < count; i++) {
                int below = colored ? layer - 1 : 0, top = colored ? layer : 0;
                if (layer > 0) icon(ctx, type + "full" + blink, x + i * 8, ys[i], below);
                if (2 * i + 2 <= rem) icon(ctx, type + "full" + blink, x + i * 8, ys[i], top);
                else if (2 * i + 1 == rem) icon(ctx, type + "half" + blink, x + i * 8, ys[i], top);
            }
        }

        /** Minecraft's hearts in one row: health over 20 colours the hearts anew instead of adding rows. */
        public void draw(GuiGraphicsExtractor ctx, Player player, int x, int y, int regenIndex, float maxHealth, int health, int shown, int absorb, boolean blinking) {
            boolean hardcore = player != null && player.level().getLevelData().isHardcore();
            String hc = hardcore ? "hardcore_" : "", state = "";
            if (player != null && player.hasEffect(MobEffects.POISON)) state = "poisoned_";
            else if (player != null && player.hasEffect(MobEffects.WITHER)) state = "withered_";
            else if (player != null && player.isFullyFrozen()) state = "frozen_";
            int hp = Math.max(0, health), count = Math.max(1, Math.min(10, (int) Math.ceil(maxHealth / 2)));
            int[] ys = new int[count];
            java.util.Random shake = new java.util.Random(player == null ? 0 : player.tickCount / 2 * 312871L);
            for (int i = 0; i < count; i++) {
                ys[i] = y + (i == regenIndex ? -2 : 0);
                if (hp + absorb <= 4) ys[i] += shake.nextInt(2);
                TintedSprite.vanilla(ctx, "hud/heart/container" + (hardcore ? "_hardcore" : "") + (blinking ? "_blinking" : ""), x + i * 8, ys[i]);
            }
            // poison, wither and frost keep their own look on every layer
            boolean colored = state.isEmpty();
            if (blinking && shown > hp) fill(ctx, shown, x, ys, count, state + hc, "_blinking", colored);
            fill(ctx, hp, x, ys, count, state + hc, "", colored);
            fill(ctx, absorb, x, ys, count, "absorbing_" + hc, "", colored);
            if (healthText.on()) {
                String s = hp + (absorb > 0 ? "+" + absorb : "");
                int color = hp <= 20 ? 0xFFFF5555 : layerColor((hp - 1) / 20);
                // left of the hearts: the food bar takes the space on the right
                ctx.text(mc.font, s, x - 4 - mc.font.width(s), y, color, true);
            }
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            var m = ctx.pose();
            int[] values = {20, 33, 48};
            float sc = Math.min(1.5f, (w - 10) / 80f);
            for (int k = 0; k < 3; k++) {
                m.pushMatrix();
                m.translate(x + (w - 80 * sc) / 2, y + 22 + k * 22);
                m.scale(sc, sc);
                draw(ctx, mc.player, 0, 0, -1, 20, values[k], values[k], k == 2 ? 8 : 0, false);
                m.popMatrix();
            }
        }
    }

    // ================================================================== armor bar (Feather style)
    public static final class BetterArmor extends Module {
        public final Setting.Bool glint = add(new Setting.Bool("Enchantment Shimmer", true));
        public final Setting.Bool durability = add(new Setting.Bool("Darken When Damaged", true));

        public BetterArmor() {
            super("Better Armor Bar", "Minecraft's armor bar, each point coloured like the piece it comes from, with a shimmer for enchanted ones.", Category.HUD, false);
        }

        /** Colour of an armor piece: its material, or its dye for leather. */
        static int material(ItemStack s) {
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            if (id.startsWith("leather_")) {
                var dyed = s.get(DataComponents.DYED_COLOR);
                return dyed != null ? 0xFF000000 | dyed.rgb() : 0xFFA0653A;
            }
            if (id.startsWith("chainmail_")) return 0xFF9AA3AD;
            if (id.startsWith("iron_")) return 0xFFE4E7EA;
            if (id.startsWith("golden_")) return 0xFFF5D33B;
            if (id.startsWith("diamond_")) return 0xFF4DEBE0;
            if (id.startsWith("netherite_")) return 0xFF8A7484;
            if (id.startsWith("copper_")) return 0xFFE07B47;
            if (id.startsWith("turtle_")) return 0xFF4CAF50;
            return 0xFFFFFFFF;
        }

        static int armorPoints(ItemStack s, EquipmentSlot slot) {
            double sum = 0;
            ItemAttributeModifiers mods = s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            for (ItemAttributeModifiers.Entry e : mods.modifiers()) if (e.attribute().equals(Attributes.ARMOR)) sum += e.modifier().amount();
            return (int) Math.round(sum);
        }

        public void draw(GuiGraphicsExtractor ctx, Player player, int x, int y) {
            int total = player.getArmorValue();
            if (total <= 0) return;
            // which piece each armor point comes from, head to feet
            int[] colors = new int[20];
            boolean[] enchanted = new boolean[20];
            float[] wear = new float[20];
            int n = 0;
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack s = player.getItemBySlot(slot);
                if (s.isEmpty()) continue;
                int pts = armorPoints(s, slot), col = material(s);
                float w = s.isDamageableItem() ? 1 - (float) s.getDamageValue() / Math.max(1, s.getMaxDamage()) : 1;
                for (int k = 0; k < pts && n < 20; k++, n++) {
                    colors[n] = col;
                    enchanted[n] = s.isEnchanted();
                    wear[n] = w;
                }
            }
            for (; n < Math.min(20, total); n++) {
                colors[n] = 0xFFFFFFFF;
                wear[n] = 1;
            }
            drawBar(ctx, x, y, total, colors, enchanted, wear);
        }

        /** The ten armor icons of Minecraft: {@code total} points, each point with its piece's colour, enchantment and wear. */
        void drawBar(GuiGraphicsExtractor ctx, int x, int y, int total, int[] colors, boolean[] enchanted, float[] wear) {
            float t = (System.currentTimeMillis() % 2400L) / 2400f;
            for (int i = 0; i < 10; i++) {
                int ix = x + i * 8, a = 2 * i, b = a + 1;
                TintedSprite.vanilla(ctx, "hud/armor_empty", ix, y);
                if (a >= total) continue;
                int first = shown(colors[a], enchanted[a], wear[a], i, t);
                if (b >= total) {
                    TintedSprite.draw(ctx, "hud/armor_half", ix, y, 9, first);
                    continue;
                }
                int second = shown(colors[b], enchanted[b], wear[b], i, t);
                if (first == second) {
                    TintedSprite.draw(ctx, "hud/armor_full", ix, y, 9, first);
                } else {
                    // two pieces share this icon: each colours its half
                    TintedSprite.draw(ctx, "hud/armor_full", ix, y, 9, 0, 5 / 9f, first);
                    TintedSprite.draw(ctx, "hud/armor_full", ix, y, 9, 5 / 9f, 1, second);
                }
            }
        }

        /** A point's colour: darker when the piece is nearly broken, and a shimmer running along the bar. */
        private int shown(int color, boolean enchanted, float wear, int icon, float t) {
            if (durability.on() && wear < 0.35f) color = shade(color, 0.55f + wear);
            if (glint.on() && enchanted) {
                float d = (icon - t * 14) % 14;
                if (d < 0) d += 14;
                if (d < 2.5f) color = Render2D.lerpColor(color, 0xFFD9A6FF, 0.65f * (float) Math.sin(d / 2.5f * Math.PI));
            }
            return color;
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** Three sample sets: enchanted diamond, iron with a golden helmet and damaged boots, netherite and leather. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            // colour, points, colour, points … (the first set is all enchanted diamond)
            int[][] sets = {null, {0xFFF5D33B, 2, 0xFFE4E7EA, 6, 0xFFE4E7EA, 5, 0xFFE4E7EA, 2}, {0xFF8A7484, 3, 0xFF8A7484, 8, 0xFFA0653A, 2, 0xFFA0653A, 1}};
            var m = ctx.pose();
            for (int k = 0; k < 3; k++) {
                int[] colors = new int[20];
                boolean[] ench = new boolean[20];
                float[] wear = new float[20];
                int n = 0;
                if (k == 0) {
                    for (; n < 20; n++) { colors[n] = 0xFF4DEBE0; ench[n] = true; wear[n] = 1; }
                } else {
                    int[] s = sets[k];
                    for (int i = 0; i + 1 < s.length; i += 2) for (int j = 0; j < s[i + 1] && n < 20; j++, n++) {
                        colors[n] = s[i];
                        wear[n] = k == 1 && i == 6 ? 0.15f : 1;
                        ench[n] = k == 2 && i < 4;
                    }
                }
                float sc = Math.min(1.5f, (w - 10) / 80f);
                m.pushMatrix();
                m.translate(x + (w - 80 * sc) / 2, y + 22 + k * 22);
                m.scale(sc, sc);
                drawBar(ctx, 0, 0, n, colors, ench, wear);
                m.popMatrix();
            }
        }
    }

    // ================================================================== item highlight
    public static final class ItemHighlight extends Module {
        public final Setting.Number scale = add(new Setting.Number("Size", 1.8, 1, 3.5, 0.1, "x"));
        public final Setting.Bool glow = add(new Setting.Bool("Glowing Outline", true));
        public final Setting.Color color = add(new Setting.Color("Outline Color", 0xFFFFC94D));
        /** Exactly the items you pick (Choose… opens a searchable list of every item in the game). */
        public final Setting.Items items = add(new Setting.Items("Highlighted Items", "minecraft:diamond", "minecraft:emerald", "minecraft:netherite_ingot",
                "minecraft:netherite_scrap", "minecraft:ancient_debris", "minecraft:totem_of_undying", "minecraft:enchanted_golden_apple",
                "minecraft:golden_apple", "minecraft:nether_star", "minecraft:elytra")
                .picker("Item Highlight", "click an item to highlight it, click again to remove it", PRESETS));
        public final Setting.Bool enchanted = add(new Setting.Bool("Also Every Enchanted Item", false));
        public final Setting.Bool everything = add(new Setting.Bool("Every Item", false));
        /** 2.25: the same items in inventories and chests – a glowing frame behind them and drawn a bit bigger. */
        public final Setting.Bool inventory = add(new Setting.Bool("Inventory Highlight", true));
        public final Setting.Number inventoryScale = add(new Setting.Number("Inventory Item Size", 1.2, 1, 1.4, 0.05, "x"));

        /** Quick picks for the item picker: one click adds the whole group. */
        public static final String[][] PRESETS = {
                {"Valuables", "diamond", "emerald", "netherite_ingot", "netherite_scrap", "ancient_debris", "totem_of_undying", "enchanted_golden_apple",
                        "golden_apple", "nether_star", "elytra", "heart_of_the_sea", "trident", "mace", "heavy_core", "echo_shard", "enchanted_book", "beacon"},
                {"Ores", "diamond_ore", "deepslate_diamond_ore", "raw_iron", "raw_gold", "raw_copper", "iron_ingot", "gold_ingot", "copper_ingot",
                        "lapis_lazuli", "redstone", "quartz", "coal", "amethyst_shard"},
                {"PvP", "ender_pearl", "golden_apple", "enchanted_golden_apple", "totem_of_undying", "end_crystal", "respawn_anchor", "glowstone",
                        "obsidian", "experience_bottle", "splash_potion", "arrow", "wind_charge"}};

        public ItemHighlight() {
            super("Item Highlight", "Makes the dropped items you pick bigger and outlines them, so you spot them from far away – and makes them glow in your inventory.", Category.RENDER, false);
        }

        public boolean matches(ItemStack s) {
            if (!isEnabled() || s.isEmpty()) return false;
            if (everything.on() || (enchanted.on() && s.isEnchanted())) return true;
            return items.has(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** Two dropped items: a plain cobblestone and a diamond, bigger and outlined. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            float t = PreviewArt.time(), ground = y + h * 0.68f;
            // the plain one
            float bob = (float) Math.sin(t * 2.2f) * 1.5f, cx = x + w * 0.3f, s = 10;
            PreviewArt.rect(ctx, cx - s / 2, ground - 8 - s + bob, s, s, Render2D.alpha(0xFF8A8A8A, alpha));
            PreviewArt.rect(ctx, cx - s / 2 + 2, ground - 8 - s + 2 + bob, 3, 3, Render2D.alpha(0xFF6A6A6A, alpha));
            // the highlighted one
            float hs = 10 * scale.f(), hx = x + w * 0.68f, hy = ground - 8 - hs / 2 + (float) Math.sin(t * 2.2f + 1) * 1.5f;
            if (glow.on()) {
                int out = color.argb() | 0xFF000000;
                for (int[] d : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) PreviewArt.gem(ctx, hx + d[0] * 1.5f, hy + d[1] * 1.5f, hs, out, alpha);
            }
            PreviewArt.gem(ctx, hx, hy, hs, 0xFF4DEBE0, alpha);
        }
    }

    // ================================================================== post effects
    public static final class MotionBlur extends Module {
        // 2.37: Clean (the picture smears along the camera turn, no ghost images) and Speed (plus a zoom blur when you
        // fly or sprint fast) next to the old Classic trails
        public final Setting.Choice type = add(new Setting.Choice("Type", "Clean", "Clean", "Speed", "Classic"));
        public final Setting.Number strength = add(new Setting.Number("Strength", 5, 1, 10, 1, ""));

        public MotionBlur() {
            super("Motion Blur", "Blur when you turn and move. Clean smears the picture along the motion and stays sharp when you stand still; Speed adds a zoom blur when you go fast; Classic leaves soft trails of the last frames.", Category.RENDER, false);
        }

        public boolean classic() {
            return "Classic".equals(type.get());
        }

        public Identifier effect() {
            if (!classic()) {
                net.slimeclient.render.MotionBlurData.update(strength.get(), "Speed".equals(type.get()));
                return Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "motion_blur_clean");
            }
            return Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "motion_blur_" + (int) Math.round(strength.get()));
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** A player swaying from side to side, the frames before it blending in behind (more with more strength). */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            float t = PreviewArt.time(), feet = y + h * 0.68f + 2;
            int n = (int) Math.round(strength.get()) * 2;
            if (!classic()) {
                // Clean: one figure smeared along its motion – a short soft streak, no trail of old copies
                float v = (float) Math.cos(t * 2.6f) * 2.6f * w * 0.3f, len = v * 0.004f * strength.get().floatValue() * 3;
                for (int k = 0; k <= 10; k++) {
                    float px = x + w / 2 + (float) Math.sin(t * 2.6f) * w * 0.3f + len * (k / 10f - 0.5f);
                    PreviewArt.figure(ctx, px, feet, 1.6f, false, 0, alpha * (k == 5 ? 0.55f : 0.16f), 1);
                }
                return;
            }
            for (int k = n; k >= 0; k--) {
                float tt = t - k * 0.022f, px = x + w / 2 + (float) Math.sin(tt * 2.6f) * w * 0.3f;
                float a = k == 0 ? 1 : (1 - k / (n + 1f)) * 0.45f;
                PreviewArt.figure(ctx, px, feet, 1.6f, false, 0, alpha * a, 1);
            }
        }
    }

    public static final class Saturation extends Module {
        public final Setting.Number amount = add(new Setting.Number("Saturation", 140, 0, 200, 10, "%"));

        public Saturation() {
            super("Saturation", "Makes the world's colours more vivid – or greyer.", Category.RENDER, false);
        }

        public Identifier effect() {
            return Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "saturation_" + (int) Math.round(amount.get()));
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** The same scene twice: normal on the left, with your saturation on the right. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            float half = w / 2;
            PreviewArt.scene(ctx, x, y, w, h, alpha, 1);
            ctx.enableScissor((int) (x + half), (int) y, (int) (x + w), (int) (y + h));
            PreviewArt.scene(ctx, x, y, w, h, alpha, amount.f() / 100f);
            ctx.disableScissor();
            PreviewArt.rect(ctx, x + half, y + 14, 1, h - 14, Render2D.alpha(0xFFFFFFFF, alpha * 0.8f));
        }
    }

    public static final class AspectRatio extends Module {
        public final Setting.Choice preset = add(new Setting.Choice("Ratio", "4:3", "4:3", "5:4", "16:10", "16:9", "21:9", "Custom"));
        public final Setting.Number custom = add(new Setting.Number("Custom Ratio", 1.33, 0.8, 3, 0.01, ""));

        public AspectRatio() {
            super("Aspect Ratio", "Renders the world in another aspect ratio, stretched to your window (like a stretched resolution).", Category.RENDER, false);
        }

        public float ratio() {
            return switch (preset.get()) {
                case "5:4" -> 1.25f;
                case "16:10" -> 1.6f;
                case "16:9" -> 16 / 9f;
                case "21:9" -> 21 / 9f;
                case "Custom" -> custom.f();
                default -> 4 / 3f;
            };
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** Things get as much wider as the chosen ratio is narrower than a 16:9 screen (or slimmer on ultra-wide). */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            float stretch = (16 / 9f) / ratio(), feet = y + h * 0.68f + 2;
            PreviewArt.figure(ctx, x + w * 0.5f, feet, 1.8f, false, 0, alpha, stretch);
            PreviewScene.block(ctx, x + w * 0.2f, feet - 8, 14, alpha);
            PreviewScene.block(ctx, x + w * 0.8f, feet - 8, 14 * Math.min(2, stretch), alpha);
        }
    }

    // ================================================================== shaders
    /** Changes how your world looks, only for you. */
    public static final class WorldChanger extends Module {
        public final Setting.Bool wetGround = add(new Setting.Bool("Wet Ground", true));
        public final Setting.Number reflection = add(new Setting.Number("Reflection Strength", 0.8, 0.05, 1, 0.05, ""));
        public final Setting.Number reach = add(new Setting.Number("Reflection Reach", 0.7, 0.1, 1, 0.05, ""));
        public final Setting.Number coverage = add(new Setting.Number("Wet Coverage", 1, 0.1, 1, 0.05, ""));
        public final Setting.Number darkness = add(new Setting.Number("Ground Darkness", 0.4, 0, 1, 0.05, ""));
        public final Setting.Number ripples = add(new Setting.Number("Ripples", 0.2, 0, 1, 0.05, ""));
        public final Setting.Color tint = add(new Setting.Color("Wet Color", 0xFF6E7B8C));
        public final Setting.Bool rainOnly = add(new Setting.Bool("Only When It Rains", false));

        public WorldChanger() {
            super("World Changer", "Changes how your world looks: wet ground that mirrors everything standing on it.", Category.RENDER, false);
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** Left the dry ground, right the wet one, with the trees mirrored in it. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            float half = w / 2, ground = y + h * 0.62f;
            PreviewArt.scene(ctx, x, y, w, h, alpha, 1);
            if (wetGround.on()) {
                float a = alpha * reflection.f();
                PreviewArt.rect(ctx, x + half, ground, half, y + h - ground, Render2D.alpha(tint.argb(), a * 0.85f));
                for (int i = 0; i < 4; i++) {
                    float tx = x + half + half * (0.14f + i * 0.22f), length = (y + h - ground) * (0.9f - (i % 2) * 0.3f);
                    PreviewArt.rect(ctx, tx, ground, 4, length, Render2D.alpha(0xFF3B5E3F, a * 0.8f));
                }
            }
            PreviewArt.rect(ctx, x + half, y + 14, 1, h - 14, Render2D.alpha(0xFFFFFFFF, alpha * 0.8f));
        }
    }
    // ================================================================== view model
    public static final class ViewModel extends Module {
        public final Setting.Number mainX = add(new Setting.Number("Main Hand X", 0, -1, 1, 0.02, ""));
        public final Setting.Number mainY = add(new Setting.Number("Main Hand Y", 0, -1, 1, 0.02, ""));
        public final Setting.Number mainZ = add(new Setting.Number("Main Hand Z", 0, -1, 1, 0.02, ""));
        public final Setting.Number mainRotX = add(new Setting.Number("Main Hand Pitch", 0, -180, 180, 5, "°"));
        public final Setting.Number mainRotY = add(new Setting.Number("Main Hand Yaw", 0, -180, 180, 5, "°"));
        public final Setting.Number mainRotZ = add(new Setting.Number("Main Hand Roll", 0, -180, 180, 5, "°"));
        public final Setting.Number mainScale = add(new Setting.Number("Main Hand Size", 1, 0.2, 2, 0.05, "x"));
        public final Setting.Number offX = add(new Setting.Number("Off Hand X", 0, -1, 1, 0.02, ""));
        public final Setting.Number offY = add(new Setting.Number("Off Hand Y", 0, -1, 1, 0.02, ""));
        public final Setting.Number offZ = add(new Setting.Number("Off Hand Z", 0, -1, 1, 0.02, ""));
        public final Setting.Number offRotX = add(new Setting.Number("Off Hand Pitch", 0, -180, 180, 5, "°"));
        public final Setting.Number offRotY = add(new Setting.Number("Off Hand Yaw", 0, -180, 180, 5, "°"));
        public final Setting.Number offRotZ = add(new Setting.Number("Off Hand Roll", 0, -180, 180, 5, "°"));
        public final Setting.Number offScale = add(new Setting.Number("Off Hand Size", 1, 0.2, 2, 0.05, "x"));

        public ViewModel() {
            super("View Model", "Move, turn and resize the items in your main hand and off hand.", Category.RENDER, false);
        }
    }

    // ================================================================== afterimages
    public static final class Afterimages extends Module {
        /** Trail: the copies follow you. Snapshots: every so often a copy stops where you were and fades away there. */
        public final Setting.Choice mode = add(new Setting.Choice("Mode", "Trail", "Trail", "Snapshots"));
        public final Setting.Number count = add(new Setting.Number("Images", 5, 1, 10, 1, ""));
        public final Setting.Number spacing = add(new Setting.Number("Spacing", 60, 20, 200, 10, "ms"));
        public final Setting.Number every = add(new Setting.Number("Snapshot Every", 1, 0.2, 3, 0.1, "s"));
        public final Setting.Number stay = add(new Setting.Number("Snapshot Fade Time", 0.8, 0.2, 3, 0.1, "s"));
        public final Setting.Color color = add(new Setting.Color("Color", 0x9054D8FF, true));
        public final Setting.Bool fade = add(new Setting.Bool("Fade Out", true));
        public final Setting.Bool onlyMoving = add(new Setting.Bool("Only While Moving", true));
        public final Setting.Bool others = add(new Setting.Bool("Also on Other Players", false));

        public Afterimages() {
            super("Afterimages", "Ghostly copies of your skin trail behind you as you move.", Category.RENDER, false);
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** A player running back and forth, the copies at the spots it was {@code spacing} ms ago, tinted and fading. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 13000);
            float t = PreviewArt.time(), feet = y + h * 0.68f + 2;
            if (mode.is("Snapshots")) {
                // copies left behind every "every" seconds, standing still and fading over "stay" seconds
                float ev = every.f(), st = stay.f();
                for (int k = (int) Math.ceil(st / ev); k >= 1; k--) {
                    float born = (float) Math.floor(t / ev - k + 1) * ev, age = t - born;
                    if (age < 0 || age > st) continue;
                    int col = color.argb(0.5f);
                    float a = ((col >>> 24) / 255f) * (fade.on() ? 1 - age / st : 1);
                    PreviewArt.figure(ctx, x + w / 2 + (float) Math.sin(born * 1.6f) * w * 0.32f, feet, 1.6f, false, col | 0xFF000000, alpha * a, 1);
                }
                PreviewArt.figure(ctx, x + w / 2 + (float) Math.sin(t * 1.6f) * w * 0.32f, feet, 1.6f, false, 0, alpha, 1);
                return;
            }
            int n = (int) Math.round(count.get());
            for (int k = n; k >= 1; k--) {
                float tt = t - k * spacing.f() / 1000f, px = x + w / 2 + (float) Math.sin(tt * 1.6f) * w * 0.32f;
                int col = color.argb(k / (float) n);
                float a = ((col >>> 24) / 255f) * (fade.on() ? 1 - (k - 1f) / n : 1);
                PreviewArt.figure(ctx, px, feet, 1.6f, false, col | 0xFF000000, alpha * a, 1);
            }
            PreviewArt.figure(ctx, x + w / 2 + (float) Math.sin(t * 1.6f) * w * 0.32f, feet, 1.6f, false, 0, alpha, 1);
        }
    }

    // ================================================================== target
    public static final class Target extends Module {
        public final Setting.Bool outline = add(new Setting.Bool("Outline", true));
        public final Setting.Color outlineColor = add(new Setting.Color("Outline Color", 0xFFFF3B5C));
        public final Setting.Bool crystals = add(new Setting.Bool("Orbiting Crystals", true));
        public final Setting.Number crystalCount = add(new Setting.Number("Crystals", 4, 1, 8, 1, ""));
        public final Setting.Color crystalColor = add(new Setting.Color("Crystal Color", 0xFF7CE8FF));
        public final Setting.Bool ring = add(new Setting.Bool("Ground Ring", true));
        public final Setting.Color ringColor = add(new Setting.Color("Ring Color", 0xFFFF3B5C));
        public final Setting.Number speed = add(new Setting.Number("Speed", 1, 0.2, 3, 0.1, "x"));
        public final Setting.Number size = add(new Setting.Number("Size", 1, 0.5, 2, 0.1, "x"));
        public final Setting.Number hold = add(new Setting.Number("Keep After Looking Away", 2, 0, 6, 0.5, "s"));
        public final Setting.Bool players = add(new Setting.Bool("Players Only", false));

        public net.minecraft.world.entity.LivingEntity target;
        private long lastSeen;

        public Target() {
            super("Target", "Marks the living thing you look at or hit: a glowing outline, crystals orbiting it and a ring at its feet.", Category.RENDER, false);
        }

        public final Setting.Number range = add(new Setting.Number("Range", 32, 4, 64, 1, " blocks"));

        /** The living thing the crosshair points at, up to Range blocks away (vanilla only picks within reach). */
        private net.minecraft.world.entity.LivingEntity look() {
            if (mc.level == null || mc.player == null) return null;
            net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition(), end = eye.add(mc.player.getViewVector(1f).scale(range.get()));
            net.minecraft.world.entity.LivingEntity best = null;
            // nothing behind a wall can become the target
            double bestD = net.slimeclient.util.Visibility.wallDistanceSqr(eye, end);
            for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof net.minecraft.world.entity.LivingEntity l) || l == mc.player || !l.isAlive() || l.isInvisible()) continue;
                if (players.on() && !(l instanceof Player)) continue;
                var hit = l.getBoundingBox().inflate(0.25).clip(eye, end);
                if (hit.isPresent() && hit.get().distanceToSqr(eye) < bestD) {
                    bestD = hit.get().distanceToSqr(eye);
                    best = l;
                }
            }
            return best;
        }

        @Override
        public void onTick() {
            var l = look();
            if (l != null) {
                target = l;
                lastSeen = System.currentTimeMillis();
            } else if (target != null && (!target.isAlive() || target.isRemoved() || System.currentTimeMillis() - lastSeen > hold.get() * 1000)) {
                target = null;
            }
        }

        @Override
        public void onDisable() {
            target = null;
        }

        public boolean outlines(net.minecraft.world.entity.Entity e) {
            return isEnabled() && outline.on() && e == target && net.slimeclient.util.Visibility.visible(e);
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /** A zombie marked like in game: its outline, the pulsing ring at its feet and the crystals going round it. */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 14000);
            float t = PreviewArt.time() * speed.f(), sz = size.f(), cx = x + w / 2, feet = y + h * 0.68f + 4, u = 1.7f;
            float rx = 22 * sz, ry = 6 * sz;
            // ring at the feet (back half first)
            if (ring.on()) ringHalf(ctx, cx, feet, rx, ry, t, alpha, true);
            int nc = (int) Math.round(crystalCount.get());
            // crystals behind the zombie, then the zombie, then those in front
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) {
                    if (outline.on()) PreviewArt.outlined(ctx, cx, feet, u, true, outlineColor.argb(), alpha);
                    else PreviewArt.figure(ctx, cx, feet, u, true, 0, alpha, 1);
                }
                if (!crystals.on()) continue;
                for (int i = 0; i < nc; i++) {
                    double a = t * 1.8 + i * Math.PI * 2 / nc;
                    boolean front = Math.sin(a) > 0;
                    if (front != (pass == 1)) continue;
                    float px = cx + (float) Math.cos(a) * 20 * sz, py = feet - 30 + (float) Math.sin(t * 2.4 + i) * 4;
                    float s = (front ? 6 : 4.5f) * sz;
                    int col = crystalColor.argb(i / (float) nc) | 0xFF000000;
                    PreviewArt.rect(ctx, px - s * 0.25f, py - s, s * 0.5f, s * 2, Render2D.alpha(col, alpha));
                    PreviewArt.rect(ctx, px - s * 0.5f, py - s * 0.5f, s, s, Render2D.alpha(Render2D.lerpColor(col, 0xFFFFFFFF, 0.4f), alpha));
                }
            }
            if (ring.on()) ringHalf(ctx, cx, feet, rx, ry, t, alpha, false);
        }

        private void ringHalf(GuiGraphicsExtractor ctx, float cx, float cy, float rx, float ry, float t, float alpha, boolean back) {
            int seg = 48;
            for (int i = 0; i < seg; i++) {
                double a = i * Math.PI * 2 / seg;
                if ((Math.sin(a) < 0) != back) continue;
                float pulse = 0.55f + 0.45f * (float) Math.sin(a * 3 - t * 4);
                int col = ringColor.argb(i / (float) seg) | 0xFF000000;
                PreviewArt.rect(ctx, cx + (float) Math.cos(a) * rx - 1, cy + (float) Math.sin(a) * ry - 1, 2.5f, 2, Render2D.alpha(col, alpha * pulse));
            }
        }
    }

    // ================================================================== totem particles
    public static final class TotemParticles extends Module {
        public final Setting.Choice style = add(new Setting.Choice("Particles", "Colored", "Totem", "Colored", "Hearts", "Flames", "Soul", "End Rod", "Glow"));
        public final Setting.Color color = add(new Setting.Color("Color", 0xFF7CFF6B));
        public final Setting.Number amount = add(new Setting.Number("Amount", 1.5, 0.5, 3, 0.1, "x"));

        public TotemParticles() {
            super("Totem Particles", "Choose the particles (and their colour) when a totem of undying saves someone.", Category.RENDER, false);
        }

        public String describe() {
            return style.get().toLowerCase(Locale.ROOT);
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        /**
         * A totem pops every 2.4 s: the totem flashes up over the player and the burst flies out in the chosen particles,
         * colour and amount (flames, souls and end rods drift up, the others fall like the vanilla burst).
         */
        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 15000);
            float cycle = 2.4f, k = PreviewArt.time() % cycle, cx = x + w / 2, feet = y + h * 0.68f + 2, oy = feet - 30;
            PreviewArt.figure(ctx, cx, feet, 1.6f, false, 0, alpha, 1);
            // the totem itself, popping up and fading
            if (k < 0.9f) {
                float s = (k < 0.2f ? k / 0.2f : 1) * 1.6f, fa = alpha * Math.min(1, (0.9f - k) * 3);
                float tx = cx, ty = oy - 22 - k * 8;
                PreviewArt.rect(ctx, tx - 3 * s, ty - 4 * s, 6 * s, 8 * s, Render2D.alpha(0xFFE8C33A, fa));
                PreviewArt.rect(ctx, tx - 2 * s, ty - 3 * s, 1.5f * s, 1.5f * s, Render2D.alpha(0xFF2E9E4E, fa));
                PreviewArt.rect(ctx, tx + 0.5f * s, ty - 3 * s, 1.5f * s, 1.5f * s, Render2D.alpha(0xFF2E9E4E, fa));
                PreviewArt.rect(ctx, tx - 5 * s, ty, 10 * s, 2 * s, Render2D.alpha(0xFFD1A52A, fa));
            }
            String st = style.get();
            boolean rise = st.equals("Flames") || st.equals("Soul") || st.equals("End Rod");
            int n = (int) Math.round(34 * amount.get());
            for (int i = 0; i < n; i++) {
                float delay = PreviewArt.hash(i, 1) * 0.25f, life = 1.2f + PreviewArt.hash(i, 2) * 0.9f, age = k - delay;
                if (age < 0 || age > life) continue;
                double ang = PreviewArt.hash(i, 3) * Math.PI * 2;
                float sp = 30 + PreviewArt.hash(i, 4) * 55;
                float vx = (float) Math.cos(ang) * sp, vy = (float) Math.sin(ang) * sp * 0.8f - (rise ? 10 : 35);
                float g = rise ? -18 : 60;
                float px = cx + vx * age, py = oy + vy * age + g * age * age * 0.5f;
                if (rise) px += (float) Math.sin(age * 6 + i) * 3;
                float q = age / life, fade = alpha * (1 - q * q);
                int col = particleColor(st, i);
                float s = st.equals("End Rod") ? 2 : 3 + PreviewArt.hash(i, 5) * 1.8f;
                if (st.equals("Hearts")) PreviewArt.heart(ctx, px - 3, py - 2, 1.3f, Render2D.alpha(col, fade));
                else PreviewArt.rect(ctx, px - s / 2, py - s / 2, s, s, Render2D.alpha(col, fade));
            }
        }

        private int particleColor(String st, int i) {
            float r = PreviewArt.hash(i, 6);
            return switch (st) {
                case "Totem" -> new int[]{0xFFE8E02A, 0xFF8FD13C, 0xFFC6E36B, 0xFFF2C94C}[(int) (r * 4) % 4];
                case "Hearts" -> 0xFFFF3B5C;
                case "Flames" -> new int[]{0xFFFF6A1A, 0xFFFFB52E, 0xFFFFF0A0}[(int) (r * 3) % 3];
                case "Soul" -> r < 0.5f ? 0xFF4FE3FF : 0xFF2B9DB8;
                case "End Rod" -> 0xFFFFFFFF;
                case "Glow" -> r < 0.5f ? 0xFF7CFFF2 : 0xFF3DD9C9;
                default -> Render2D.lerpColor(color.argb(r) | 0xFF000000, 0xFFFFFFFF, r * 0.35f);
            };
        }
    }
}

package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.slimeclient.games.GameSound;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.PreviewArt;
import net.slimeclient.module.PreviewScene;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.37: three small helpers for your gear – Durability Alert (a warning before armour or a weapon breaks), Bow Charge
 * (a ring at the crosshair that fills while you draw a bow, crossbow or trident) and Hotbar Lock (locked hotbar slots
 * can't be dropped, moved or swapped by accident). They draw from {@link #overlay}, called after the HUD modules.
 */
public final class GearModules {
    private GearModules() {}

    private static final int RED = 0xFFFF5A5A, GOLD = 0xFFFFC94D;

    /** Called every frame after the HUD modules (not inside the HUD editor). */
    public static void overlay(GuiGraphicsExtractor ctx, int sw, int sh) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;
        if (ModuleManager.HOTBAR_LOCK != null && ModuleManager.HOTBAR_LOCK.isEnabled()) ModuleManager.HOTBAR_LOCK.drawLocks(ctx, sw, sh);
        if (ModuleManager.BOW_CHARGE != null && ModuleManager.BOW_CHARGE.isEnabled() && mc.gui.screen() == null) ModuleManager.BOW_CHARGE.drawRing(ctx, sw / 2f, sh / 2f);
        if (ModuleManager.DURABILITY_ALERT != null && ModuleManager.DURABILITY_ALERT.isEnabled()) ModuleManager.DURABILITY_ALERT.drawAlert(ctx, sw, sh);
    }

    private static float time() {
        return (System.currentTimeMillis() % 1_000_000L) / 1000f;
    }

    // =================================================================== Durability Alert
    public static final class DurabilityAlert extends Module {
        public final Setting.Number threshold = add(new Setting.Number("Warn Below", 10, 1, 50, 1, "%"));
        public final Setting.Bool armor = add(new Setting.Bool("Armor", true));
        public final Setting.Bool held = add(new Setting.Bool("Weapons & Tools", true));
        public final Setting.Bool elytra = add(new Setting.Bool("Elytra", true));
        public final Setting.Bool sound = add(new Setting.Bool("Sound", true));
        public final Setting.Bool blink = add(new Setting.Bool("Blink", true));

        private record Low(ItemStack stack, float left) {}

        /** items already warned about (by slot + item), so the sound plays once per item, not every tick */
        private final Set<String> warned = new HashSet<>();
        private final List<Low> low = new ArrayList<>();
        private float shown;
        private long lastFrame;

        public DurabilityAlert() {
            super("Durability Alert", "Warns you with a blinking card and a sound before your armour, elytra or weapon breaks.", Category.PLAYER, false);
        }

        @Override
        public void onTick() {
            low.clear();
            if (mc.player == null) return;
            float limit = threshold.f() / 100f;
            Set<String> now = new HashSet<>();
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack s = mc.player.getItemBySlot(slot);
                if (s.isEmpty() || !s.isDamageableItem() || s.getMaxDamage() <= 0) continue;
                boolean isElytra = s.is(Items.ELYTRA);
                boolean hand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
                if (isElytra ? !elytra.on() : hand ? !held.on() : !armor.on()) continue;
                if (!hand && !isElytra && slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
                float left = 1f - s.getDamageValue() / (float) s.getMaxDamage();
                if (left > limit) continue;
                low.add(new Low(s, left));
                String key = slot.name() + s.getItem();
                now.add(key);
                if (warned.add(key) && sound.on()) GameSound.play(GameSound.S.CHECK);
            }
            warned.retainAll(now);
        }

        @Override
        public void onDisable() {
            low.clear();
            warned.clear();
        }

        void drawAlert(GuiGraphicsExtractor ctx, int sw, int sh) {
            long t = System.nanoTime();
            float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (t - lastFrame) / 1e9f);
            lastFrame = t;
            shown += ((low.isEmpty() ? 0 : 1) - shown) * Math.min(1, dt * 10);
            if (shown < 0.02f || low.isEmpty()) return;
            draw(ctx, sw / 2f, sh * 0.2f, low, shown);
        }

        private void draw(GuiGraphicsExtractor ctx, float cx, float y, List<Low> list, float a) {
            float worst = 1;
            for (Low l : list) worst = Math.min(worst, l.left());
            // the closer to breaking, the faster it blinks
            float speed = worst < 0.04f ? 9 : 4.5f;
            float pulse = blink.on() ? 0.5f + 0.5f * (float) Math.sin(time() * speed) : 1;
            int n = Math.min(4, list.size());
            float w = 26 + n * 40, h = 30, x = cx - w / 2;
            glow(ctx, x, y, w, h, 8, alpha(RED, a * (0.25f + 0.45f * pulse)), 8);
            roundRect(ctx, x, y, w, h, 8, alpha(0xE8140B0B, a));
            roundOutline(ctx, x, y, w, h, 8, 1, alpha(RED, a * (0.5f + 0.5f * pulse)));
            // warning sign
            float ix = x + 13, iy = y + h / 2;
            roundRect(ctx, ix - 6, iy - 6, 12, 12, 6, alpha(RED, a * (0.6f + 0.4f * pulse)));
            centeredText(ctx, "!", ix, iy - 3.5f, textAlpha(0xFFFFFFFF, a), 1, false);
            for (int i = 0; i < n; i++) {
                Low l = list.get(i);
                float sx = x + 24 + i * 40;
                var m = ctx.pose();
                m.pushMatrix();
                m.translate(sx, y + 7);
                ctx.item(l.stack(), 0, 0);
                m.popMatrix();
                String pct = Math.max(0, Math.round(l.left() * 100)) + "%";
                text(ctx, pct, sx + 18, y + 8, textAlpha(lerpColor(RED, GOLD, Math.min(1, l.left() / Math.max(0.01f, threshold.f() / 100f))), a), 0.85f, true);
                int left = l.stack().getMaxDamage() - l.stack().getDamageValue();
                text(ctx, left + " left", sx + 18, y + 18, textAlpha(0xFFB0A0A0, a), 0.55f, false);
            }
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE), sword = new ItemStack(Items.NETHERITE_SWORD);
            chest.setDamageValue((int) (chest.getMaxDamage() * 0.93f));
            sword.setDamageValue((int) (sword.getMaxDamage() * 0.97f));
            draw(ctx, x + w / 2, y + h / 2 - 12, List.of(new Low(chest, 0.07f), new Low(sword, 0.03f)), alpha);
        }
    }

    // =================================================================== Bow Charge
    public static final class BowCharge extends Module {
        public final Setting.Choice style = add(new Setting.Choice("Style", "Ring", "Ring", "Bar"));
        public final Setting.Bool crossbow = add(new Setting.Bool("Crossbow", true));
        public final Setting.Bool trident = add(new Setting.Bool("Trident", true));
        public final Setting.Bool fullFlash = add(new Setting.Bool("Flash When Full", true));
        public final Setting.Color color = add(new Setting.Color("Color", 0xFF7CFF6B));

        private float charge, shown;
        private long fullSince, lastFrame;

        public BowCharge() {
            super("Bow Charge", "A ring at your crosshair fills up while you draw a bow, crossbow or trident – and flashes when the shot is at full power.", Category.PLAYER, false);
        }

        /** 0..1 how far the item in use is drawn, or -1 when nothing is being drawn */
        private float current() {
            if (mc.player == null || !mc.player.isUsingItem()) return -1;
            ItemStack s = mc.player.getUseItem();
            int ticks = mc.player.getTicksUsingItem();
            if (s.getItem() instanceof BowItem) return BowItem.getPowerForTime(ticks);
            if (s.getItem() instanceof CrossbowItem && crossbow.on()) {
                int d = Math.max(1, CrossbowItem.getChargeDuration(s, mc.player));
                return Math.min(1, ticks / (float) d);
            }
            if (s.getItem() instanceof TridentItem && trident.on()) return Math.min(1, ticks / 10f);
            return -1;
        }

        void drawRing(GuiGraphicsExtractor ctx, float cx, float cy) {
            long t = System.nanoTime();
            float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (t - lastFrame) / 1e9f);
            lastFrame = t;
            float c = current();
            shown += ((c >= 0 ? 1 : 0) - shown) * Math.min(1, dt * 14);
            if (c >= 0) charge += (c - charge) * Math.min(1, dt * 25);
            if (c >= 0 && c < 1) fullSince = 0;
            else if (c >= 1 && fullSince == 0) {
                fullSince = System.currentTimeMillis();
                if (fullFlash.on()) GameSound.play(GameSound.S.TICK);
            }
            if (shown < 0.02f) {
                charge = 0;
                return;
            }
            draw(ctx, cx, cy, charge, fullSince == 0 ? -1 : (System.currentTimeMillis() - fullSince) / 1000f, shown);
        }

        private void draw(GuiGraphicsExtractor ctx, float cx, float cy, float ch, float fullFor, float a) {
            boolean full = fullFor >= 0;
            int col = color.argb();
            float flash = full && fullFlash.on() ? Math.max(0, 1 - fullFor * 2.5f) : 0;
            int fill = full ? lerpColor(col, 0xFFFFFFFF, 0.35f + 0.65f * flash) : lerpColor(0xFFB8C0BA, col, ch);
            if (style.is("Bar")) {
                float w = 30, x = cx - w / 2, y = cy + 10;
                roundRect(ctx, x - 1, y - 1, w + 2, 5, 2.5f, alpha(0xC0000000, a));
                roundRect(ctx, x, y, Math.max(3, w * ch), 3, 1.5f, alpha(fill, a));
                if (full) glow(ctx, x, y, w, 3, 1.5f, alpha(col, a * (0.4f + flash)), 5);
                return;
            }
            int dots = 24;
            float r = 10 + flash * 3;
            if (full) glow(ctx, cx - r, cy - r, r * 2, r * 2, r, alpha(col, a * (0.18f + 0.5f * flash)), 6);
            for (int i = 0; i < dots; i++) {
                float ang = (float) (-Math.PI / 2 + i / (float) dots * Math.PI * 2);
                float px = cx + (float) Math.cos(ang) * r, py = cy + (float) Math.sin(ang) * r;
                boolean on = (i + 0.5f) / dots <= ch;
                float s = on ? 2.2f : 1.4f;
                roundRect(ctx, px - s / 2, py - s / 2, s, s, s / 2, alpha(on ? fill : 0x90000000, a * (on ? 1 : 0.6f)));
            }
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            float cyc = (PreviewArt.time() * 0.6f) % 1.4f, ch = Math.min(1, cyc);
            float cx = x + w / 2, cy = y + h / 2 + 4;
            roundRect(ctx, cx - 0.5f, cy - 4, 1, 8, 0, alpha(0xFFFFFFFF, alpha));
            roundRect(ctx, cx - 4, cy - 0.5f, 8, 1, 0, alpha(0xFFFFFFFF, alpha));
            var m = ctx.pose();
            m.pushMatrix();
            m.translate(cx, cy);
            m.scale(2, 2);
            draw(ctx, 0, 0, ch, cyc >= 1 ? cyc - 1 : -1, alpha);
            m.popMatrix();
        }
    }

    // =================================================================== Hotbar Lock
    public static final class HotbarLock extends Module {
        public final Setting.Bool[] slots = new Setting.Bool[9];
        public final Setting.Bool icons = add(new Setting.Bool("Show Locks On Hotbar", true));
        public final Setting.Bool message = add(new Setting.Bool("Show A Message", true));
        private long lastMsg;

        public HotbarLock() {
            super("Hotbar Lock", "Lock hotbar slots: what's in them can't be dropped, moved, shift-clicked or swapped by accident. Lock the slot you hold with the Hotbar Lock key (Controls), or pick slots here.", Category.PLAYER, false);
            for (int i = 0; i < 9; i++) slots[i] = add(new Setting.Bool("Lock Slot " + (i + 1), false));
        }

        public boolean locked(int hotbarSlot) {
            return isEnabled() && hotbarSlot >= 0 && hotbarSlot < 9 && slots[hotbarSlot].on();
        }

        /** the Hotbar Lock key: lock / unlock the slot you hold */
        public void toggleHeld() {
            if (mc.player == null) return;
            int i = mc.player.getInventory().getSelectedSlot();
            if (!isEnabled()) setEnabled(true);
            slots[i].toggle();
            GameSound.play(slots[i].on() ? GameSound.S.PLACE : GameSound.S.SOFT);
            mc.player.sendOverlayMessage(Component.literal((slots[i].on() ? "🔒 Slot " + (i + 1) + " locked" : "Slot " + (i + 1) + " unlocked")).withColor(slots[i].on() ? GOLD : 0xBFCAC2));
            net.slimeclient.config.ConfigManager.save();
        }

        /** Q on the held item */
        public boolean blockDrop() {
            if (mc.player == null || !locked(mc.player.getInventory().getSelectedSlot())) return false;
            tell(mc.player.getInventory().getSelectedSlot());
            return true;
        }

        /**
         * A click in an inventory: true = don't. Blocks picking up, shift-clicking, throwing and number-key swapping of
         * a locked hotbar slot, and number-key swaps that would put something else into one.
         */
        public boolean blockClick(AbstractContainerMenu menu, int slotId, int button, boolean swap, boolean passive) {
            if (!isEnabled() || mc.player == null || passive) return false;
            if (swap && button >= 0 && button < 9 && locked(button)) {
                tell(button);
                return true;
            }
            if (slotId < 0 || slotId >= menu.slots.size()) return false;
            Slot s = menu.getSlot(slotId);
            if (s.container != mc.player.getInventory()) return false;
            int i = s.getContainerSlot();
            if (!locked(i)) return false;
            tell(i);
            return true;
        }

        private void tell(int slot) {
            long now = System.currentTimeMillis();
            if (!message.on() || mc.player == null || now - lastMsg < 1200) return;
            lastMsg = now;
            mc.player.sendOverlayMessage(Component.literal("🔒 Slot " + (slot + 1) + " is locked (Hotbar Lock)").withColor(GOLD));
        }

        void drawLocks(GuiGraphicsExtractor ctx, int sw, int sh) {
            if (!icons.on()) return;
            float x0 = sw / 2f - 91;
            for (int i = 0; i < 9; i++) if (slots[i].on()) lock(ctx, x0 + i * 20 + 14, sh - 21, 1);
        }

        /** a tiny padlock with its top-left at x, y */
        static void lock(GuiGraphicsExtractor ctx, float x, float y, float a) {
            roundOutline(ctx, x + 1.5f, y, 5, 5, 2.5f, 1.2f, alpha(GOLD, a));
            roundRect(ctx, x, y + 3, 8, 5.5f, 1.2f, alpha(GOLD, a));
            roundRect(ctx, x + 3.4f, y + 4.6f, 1.2f, 2, 0.6f, alpha(0xFF3A2A00, a));
        }

        @Override
        public boolean hasPreview() {
            return true;
        }

        @Override
        public void drawPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
            PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
            ItemStack[] demo = {new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.GOLDEN_APPLE, 12),
                    new ItemStack(Items.ENDER_PEARL, 16), new ItemStack(Items.COBBLESTONE, 64), ItemStack.EMPTY, new ItemStack(Items.WATER_BUCKET),
                    new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.COOKED_BEEF, 32)};
            boolean[] lk = {true, false, true, false, false, false, false, true, false};
            float bw = 9 * 20 + 2, s = Math.min(1.2f, (w - 16) / bw), bx = x + (w - bw * s) / 2, by = y + h / 2 - 6;
            var m = ctx.pose();
            m.pushMatrix();
            m.translate(bx, by);
            m.scale(s, s);
            roundRect(ctx, 0, 0, bw, 22, 3, alpha(0xC0000000, alpha));
            for (int i = 0; i < 9; i++) {
                roundRect(ctx, 1 + i * 20, 1, 20, 20, 2, alpha(0x30FFFFFF, alpha));
                if (!demo[i].isEmpty()) ctx.item(demo[i], 3 + i * 20, 3);
                if (lk[i]) lock(ctx, 14 + i * 20, 0, alpha);
            }
            m.popMatrix();
        }
    }
}

package net.slimeclient.module.impl;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.bot.PracticeBot;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/** A bot with your skin that stands still in front of you and takes hits like a player, to practise PvP on. Only you see it. */
public final class PvpBotModule extends Module {
    public final Setting.Choice armor = add(new Setting.Choice("Armor", "Diamond", "None", "Leather", "Gold", "Chainmail", "Iron", "Diamond", "Netherite"));
    public final Setting.Number protection = add(new Setting.Number("Protection", 0, 0, 4, 1, ""));
    public final Setting.Choice held = add(new Setting.Choice("Held Item", "Diamond Sword", "Nothing", "Diamond Sword", "Netherite Sword", "Netherite Axe"));
    public final Setting.Bool raiseShield = add(new Setting.Bool("Raises Shield", false));
    public final Setting.Bool totems = add(new Setting.Bool("Totems", true));
    public final Setting.Number totemCount = add(new Setting.Number("Totem Count", 1, 1, 20, 1, ""));
    public final Setting.Number health = add(new Setting.Number("Health", 20, 2, 40, 1, ""));
    public final Setting.Number knockback = add(new Setting.Number("Knockback", 1, 0, 2, 0.1, "x"));
    public final Setting.Bool regen = add(new Setting.Bool("Regenerates", true));
    public final Setting.Bool respawn = add(new Setting.Bool("Respawns", true));
    public final Setting.Choice movement = add(new Setting.Choice("Movement", "Back To Its Spot", "Stands Still", "Back To Its Spot", "Walks To You"));
    public final Setting.Bool animated = add(new Setting.Bool("Player Animations", true));
    public final Setting.Bool lookAt = add(new Setting.Bool("Looks At You", false));
    public final Setting.Bool showHealth = add(new Setting.Bool("Show Health", true));
    public final Setting.Bool moveHere = add(new Setting.Bool("Move In Front Of Me", false));

    private PracticeBot bot;

    public PvpBotModule() {
        super("PvP Bot", "Spawns a bot with your skin that only you can see. It takes hits like a player, can hold up a shield or walk to you, to practise PvP on.", Category.PLAYER, false);
    }

    public int totemsLeft() {
        return totems.on() ? (int) Math.round(totemCount.get()) : 0;
    }

    public PracticeBot bot() {
        return bot;
    }

    private void inFront(PracticeBot b) {
        double yaw = Math.toRadians(mc.player.getYRot());
        Vec3 at = mc.player.position().add(-Math.sin(yaw) * 3, 0, Math.cos(yaw) * 3);
        b.place(at, mc.player.getYRot() + 180);
    }

    @Override
    public void onTick() {
        if (mc.level == null || mc.player == null) {
            bot = null;
            return;
        }
        if (bot == null || bot.isRemoved() || bot.level() != mc.level) {
            bot = new PracticeBot(mc.level, this);
            inFront(bot);
            mc.level.addEntity(bot);
        }
        if (moveHere.on()) {
            moveHere.set(false);
            inFront(bot);
        }
    }

    @Override
    public void onDisable() {
        if (bot != null && mc.level != null && bot.level() == mc.level) mc.level.removeEntity(bot.getId(), Entity.RemovalReason.DISCARDED);
        bot = null;
    }
}

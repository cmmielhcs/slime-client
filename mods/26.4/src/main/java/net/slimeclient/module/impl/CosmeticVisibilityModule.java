package net.slimeclient.module.impl;

import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.net.Friends;

import java.util.UUID;

/** Which cosmetics of other players you see: everyone's, only your friends', or nobody's, and each kind on its own. */
public final class CosmeticVisibilityModule extends Module {
    public final Setting.Choice from = add(new Setting.Choice("Show Cosmetics Of", "Everyone", "Everyone", "Friends", "Nobody"));
    public final Setting.Bool capes = add(new Setting.Bool("Capes", true));
    public final Setting.Bool shields = add(new Setting.Bool("Shields", true));
    public final Setting.Bool wings = add(new Setting.Bool("Wings", true));
    public final Setting.Bool bandanas = add(new Setting.Bool("Bandanas", true));
    public final Setting.Bool pets = add(new Setting.Bool("Pets", true));
    public final Setting.Bool auras = add(new Setting.Bool("Auras", true));
    public final Setting.Bool deaths = add(new Setting.Bool("Death Effects", true));

    public CosmeticVisibilityModule() {
        super("Cosmetic Visibility", "Choose whose cosmetics you see (everyone, only friends, nobody) and hide single kinds, like only wings.",
                Category.RENDER, false);
    }

    @Override
    public void onTick() {
        if (from.is("Friends")) Friends.keepFresh(60_000);
    }

    /** {@code l} without what you do not want to see on this player. */
    public Cosmetics.Look filter(UUID uuid, Cosmetics.Look l) {
        boolean all = from.is("Everyone") || (from.is("Friends") && Friends.isFriend(uuid));
        if (!all) return new Cosmetics.Look(null, null, null, null, null, null, null, l.capeOnElytra(), l.companionLeft(), l.plus());
        return new Cosmetics.Look(capes.on() ? l.cape() : null, shields.on() ? l.shield() : null, wings.on() ? l.wings() : null,
                bandanas.on() ? l.bandana() : null, pets.on() ? l.companion() : null, deaths.on() ? l.death() : null,
                auras.on() ? l.aura() : null, l.capeOnElytra(), l.companionLeft(), l.plus());
    }
}

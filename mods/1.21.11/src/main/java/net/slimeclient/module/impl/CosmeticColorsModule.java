package net.slimeclient.module.impl;

import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/** Your cosmetics in your own colours; everyone with Slime Client sees them that way. */
public final class CosmeticColorsModule extends Module {
    public final Setting.Bool cape = add(new Setting.Bool("Recolor Cape", false));
    public final Setting.Color capeColor = add(new Setting.Color("Cape Color", 0xFF7CFF6B));
    public final Setting.Bool wings = add(new Setting.Bool("Recolor Wings", false));
    public final Setting.Color wingsColor = add(new Setting.Color("Wings Color", 0xFF4DB8FF));
    public final Setting.Bool shield = add(new Setting.Bool("Recolor Shield", false));
    public final Setting.Color shieldColor = add(new Setting.Color("Shield Color", 0xFFFF9F43));
    public final Setting.Bool bandana = add(new Setting.Bool("Recolor Bandana", false));
    public final Setting.Color bandanaColor = add(new Setting.Color("Bandana Color", 0xFFFF4DD8));
    public final Setting.Bool pet = add(new Setting.Bool("Recolor Pet", false));
    public final Setting.Color petColor = add(new Setting.Color("Pet Color", 0xFFC77DFF));
    public final Setting.Bool aura = add(new Setting.Bool("Recolor Aura", false));
    public final Setting.Color auraColor = add(new Setting.Color("Aura Color", 0xFFFFD84D));

    private String sent;
    private long changedAt;

    public CosmeticColorsModule() {
        super("Cosmetic Colors", "Give your cape, wings, shield, bandana, pet and aura a colour of your own. Other Slime players see it too.",
                Category.RENDER, false);
    }

    /** The colour for a cosmetic type ("cape", "wings", ...), or 0 when it keeps its own. */
    public int color(String type) {
        return switch (type) {
            case "cape" -> cape.on() ? capeColor.get() : 0;
            case "wings" -> wings.on() ? wingsColor.get() : 0;
            case "shield" -> shield.on() ? shieldColor.get() : 0;
            case "bandana" -> bandana.on() ? bandanaColor.get() : 0;
            case "companion" -> pet.on() ? petColor.get() : 0;
            case "aura" -> aura.on() ? auraColor.get() : 0;
            default -> 0;
        };
    }

    private String signature() {
        StringBuilder sb = new StringBuilder().append(isEnabled());
        for (String t : net.slimeclient.cosmetic.CosmeticTint.TYPES) sb.append(':').append(Integer.toHexString(color(t)));
        return sb.toString();
    }

    /** Tells the Slime server about new colours, once you stop dragging the colour bars. */
    private void check() {
        String now = signature();
        if (sent == null) {
            sent = now;
            return;
        }
        if (now.equals(sent)) {
            changedAt = 0;
            return;
        }
        if (changedAt == 0) changedAt = System.currentTimeMillis();
        Cosmetics.invalidate();
        if (System.currentTimeMillis() - changedAt > 1200) {
            sent = now;
            changedAt = 0;
            Cosmetics.commit();
        }
    }

    @Override
    public void onTick() {
        check();
    }

    @Override
    public void onEnable() {
        Cosmetics.invalidate();
        if (sent != null) Cosmetics.commit();
        sent = signature();
    }

    @Override
    public void onDisable() {
        Cosmetics.invalidate();
        Cosmetics.commit();
        sent = signature();
    }
}

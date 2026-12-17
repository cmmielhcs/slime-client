package net.slimeclient.module.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.SoundBank;

import java.util.Locale;

/**
 * Hit Sound (2.28): a sound of your choice every time you hit something. The sounds are recordings the launcher puts in
 * ~/.slimeclient/sounds (hit_*.wav); only you hear it, nothing is sent to the server.
 */
public final class HitSoundModule extends Module {
    public static final String[] SOUNDS = {"Punch", "Crit", "Bonk", "Retro", "Clang", "Pop", "Bass", "Slash"};

    public final Setting.Choice sound = add(new Setting.Choice("Sound", "Punch", SOUNDS));
    public final Setting.Number volume = add(new Setting.Number("Volume", 70, 0, 100, 5, "%"));
    public final Setting.Bool vary = add(new Setting.Bool("Vary Pitch", true));
    public final Setting.Bool playersOnly = add(new Setting.Bool("Players Only", false));
    public final Setting.Bool comboPitch = add(new Setting.Bool("Higher On Combo", false));

    private Entity lastTarget;
    private long lastAt;
    private int combo;

    public HitSoundModule() {
        super("Hit Sound", "Plays a sound of your choice whenever you hit something.", Category.PLAYER, false);
    }

    /** Called for every hit you land (Hooks.ATTACK). */
    public void onAttack(Entity target) {
        if (!isEnabled() || target == null) return;
        if (playersOnly.on() && !(target instanceof Player)) return;
        if (!(target instanceof LivingEntity) && !(target instanceof Player)) return;
        long now = System.currentTimeMillis();
        combo = target == lastTarget && now - lastAt < 2500 ? Math.min(combo + 1, 8) : 0;
        lastTarget = target;
        lastAt = now;
        float pitch = 1f;
        if (vary.on()) pitch *= 0.94f + (float) Math.random() * 0.12f;
        if (comboPitch.on()) pitch *= (float) Math.pow(2, combo / 12.0);
        play(sound.get(), pitch);
    }

    /** Plays a sound of the list (also used by the preview in the settings). */
    public void play(String which, float pitch) {
        float master = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
        SoundBank.play("hit_" + which.toLowerCase(Locale.ROOT), volume.f() / 100f * master, pitch);
    }
}

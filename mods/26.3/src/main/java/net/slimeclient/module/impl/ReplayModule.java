package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.replay.ReplayRecorder;
import net.slimeclient.util.Render2D;

/**
 * Replay (2.26, rebuilt 2.32 like the Replay Mod): F7 starts and stops recording – everything the server sends is
 * saved, so the replay looks exactly like the game did. K sets a marker. J lists your replays and opens the replay
 * editor (timeline with markers, speed, free / follow / first-person / top-down camera, camera paths, player list).
 * While recording, a small REC badge shows on the HUD (move it in the HUD editor).
 */
public final class ReplayModule extends HudModule {
    public final Setting.Choice length = add(new Setting.Choice("Max Length", "30 min", "5 min", "10 min", "30 min", "60 min", "No limit"));
    public final Setting.Choice auto = add(new Setting.Choice("Record Automatically", "Off", "Off", "Servers", "Singleplayer", "Always"));

    public ReplayModule() {
        super("Replay", "F7 records everything like the Replay Mod, K sets a marker, J opens your replays – watch them with a free camera, through a player's eyes, from above or along a camera path.", true, 0.5f, 0.06f);
    }

    /** Minutes, 0 = no limit. */
    public int maxMinutes() {
        String v = length.get();
        return v.startsWith("No") ? 0 : Integer.parseInt(v.split(" ")[0]);
    }

    /** Start recording by itself when you join? */
    public boolean autoRecord(boolean singleplayer) {
        return switch (auto.get()) {
            case "Always" -> true;
            case "Servers" -> !singleplayer;
            case "Singleplayer" -> singleplayer;
            default -> false;
        };
    }

    @Override
    public void onTick() {
        ReplayRecorder.tick(mc);
    }

    @Override
    public void onDisable() {
        if (ReplayRecorder.recording()) ReplayRecorder.stop(mc);
    }

    @Override
    public float width() {
        return Render2D.width("PAUSED 00:00:00") + 22;
    }

    @Override
    public float height() {
        return 14;
    }

    @Override
    public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
        if (!editing && !ReplayRecorder.recording()) return;
        super.render(ctx, sw, sh, editing);
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        panel(ctx, width(), height());
        float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 250.0);
        Render2D.roundRect(ctx, 5, 4, 6, 6, 3, Render2D.alpha(0xFFFF4D5A, pulse));
        int secs = editing && !ReplayRecorder.recording() ? 83 : ReplayRecorder.seconds();
        String t = (ReplayRecorder.paused() ? "PAUSED " : "REC ") + net.slimeclient.replay.ReplayFile.time(secs * 1000L);
        Render2D.text(ctx, t, 15, 3, valueColor(0), 1, true);
    }
}

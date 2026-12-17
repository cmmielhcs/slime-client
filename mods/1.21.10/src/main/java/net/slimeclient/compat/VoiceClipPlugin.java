package net.slimeclient.compat;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.slimeclient.util.ClipAudio;
import net.slimeclient.util.ClipRecorder;

/**
 * 2.37: Simple Voice Chat plugin (the "voicechat" entrypoint, only loaded when Simple Voice Chat is installed). It only
 * listens: whatever is spoken – other players nearby, your group and your own microphone – goes into {@link ClipAudio}
 * while Clips is recording, so a saved clip has the voice chat in it. Nothing about the voice chat itself changes.
 */
public final class VoiceClipPlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return "slimeclient_clips";
    }

    @Override
    public void registerEvents(EventRegistration reg) {
        reg.registerEvent(ClientReceiveSoundEvent.EntitySound.class, this::heard);
        reg.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, this::heard);
        reg.registerEvent(ClientReceiveSoundEvent.StaticSound.class, this::heard);
        reg.registerEvent(ClientSoundEvent.class, e -> {
            try {
                if (ClipRecorder.voice()) ClipAudio.add(ClipAudio.SELF, e.getRawAudio(), 0.9f);
            } catch (Throwable ignored) {
            }
        });
    }

    private void heard(ClientReceiveSoundEvent e) {
        try {
            // the game's sound already has the others in it (as loud as you heard them) – only without it add them here
            if (ClipRecorder.voice() && !net.slimeclient.util.GameAudio.live()) ClipAudio.add(e.getId(), e.getRawAudio(), 1f);
        } catch (Throwable ignored) {
        }
    }
}

package net.slimeclient.module.impl;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

import java.util.List;
import java.util.Locale;

/** 2.28: Chat Macros (a message or command on a key) and Streamer Mode (hides what viewers should not see). */
public final class ChatTools {
    private ChatTools() {}

    // ------------------------------------------------------------------ Chat Macros
    public static final class ChatMacros extends Module {
        public static final int KEYS = 6;
        public static final KeyMapping[] KEY = new KeyMapping[KEYS];

        public final Setting.Words macros = add(new Setting.Words("Macros",
                "Line 1 is Macro 1, line 2 is Macro 2 … (bind the keys in Controls). Start with / for a command.", "gg", "/spawn"));
        private long lastSent;

        public ChatMacros() {
            super("Chat Macros", "Send a message or run a command with one key. Bind Macro 1–6 in Minecraft's Controls.", Category.PLAYER, false);
        }

        /** Registers the six keys (unbound until you set them). Called once from SlimeClient.init. */
        public static void registerKeys(KeyMapping.Category category) {
            for (int i = 0; i < KEYS; i++) {
                KEY[i] = net.slimeclient.platform.Platform.key(new KeyMapping("key.slimeclient.macro" + (i + 1),
                        InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
            }
        }

        @Override
        public void onEnable() {
            // presses made while it was off don't all fire now
            for (KeyMapping k : KEY) if (k != null) while (k.consumeClick()) ;
        }

        @Override
        public void onTick() {
            if (mc.player == null || mc.getConnection() == null) return;
            List<String> list = macros.get();
            for (int i = 0; i < KEYS; i++) {
                if (KEY[i] == null) continue;
                while (KEY[i].consumeClick()) {
                    if (i >= list.size()) continue;
                    long now = System.currentTimeMillis();
                    if (now - lastSent < 800) continue; // never spam the server
                    lastSent = now;
                    String m = list.get(i).trim();
                    if (m.isEmpty()) continue;
                    if (m.startsWith("/")) mc.getConnection().sendCommand(m.substring(1));
                    else mc.getConnection().sendChat(m.length() > 256 ? m.substring(0, 256) : m);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Streamer Mode
    public static final class StreamerMode extends Module {
        public final Setting.Bool address = add(new Setting.Bool("Hide Server Address", true));
        public final Setting.Bool coords = add(new Setting.Bool("Hide Coordinates", true));
        public final Setting.Bool whispers = add(new Setting.Bool("Hide Private Messages", true));
        public final Setting.Bool hideWords = add(new Setting.Bool("Hide Messages With IPs", true));

        private static final String[] PRIVATE = {"whispers to you", "-> me]", "-> you]", "» me", "flüstert dir", "te susurra", "[msg]", "(whisper)", "from:"};

        public StreamerMode() {
            super("Streamer Mode", "Hides the server address, your coordinates and private messages while you stream or record.", Category.PLAYER, false);
        }

        public boolean hideAddress() {
            return isEnabled() && address.on();
        }

        public boolean hideCoords() {
            return isEnabled() && coords.on();
        }

        /** Should this chat message (lower case) not be shown? */
        public boolean hidesMessage(String low) {
            if (!isEnabled()) return false;
            if (whispers.on()) for (String p : PRIVATE) if (low.contains(p)) return true;
            return hideWords.on() && low.matches(".*\\b\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\b.*");
        }

        public static String lower(String s) {
            return s.toLowerCase(Locale.ROOT);
        }
    }
}

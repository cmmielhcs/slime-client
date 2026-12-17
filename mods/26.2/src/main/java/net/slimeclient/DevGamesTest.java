package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.slimeclient.gui.FriendsScreen;
import net.slimeclient.gui.MinigamesScreen;
import net.slimeclient.gui.WordsScreen;
import net.slimeclient.module.ModuleManager;

/**
 * Dev-only (-Dslimeclient.gamestest=true, run with -Puitest -Pgamestest): in the UI test world, the 2.16 things – chat
 * moved with highlighted, hidden and split messages, a boss bar moved and bigger, the Minigames menu and every game,
 * the Friends screen and the word list editor. Screenshots of each, then quits.
 */
final class DevGamesTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.gamestest");
    private static final String[] GAMES = {"tetris", "pong", "flappy", "snake", "stack", "minesweeper", "tictactoe", "connect4", "battleship", "chess", "reversi", "dots", "gomoku", "rps", "pongvs"};
    private static MinigamesScreen screen;

    private DevGamesTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Games test: {}", msg.getString()));
    }

    private static void say(Minecraft mc, String text) {
        mc.gui.hud.getChat().addServerSystemMessage(Component.literal(text));
    }

    static void tick(Minecraft mc, int w) {
        switch (w) {
            case 30 -> {
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("bossbar add slime:test \"The Slime King\"");
                mc.player.connection.sendCommand("bossbar set slime:test players @a");
                mc.player.connection.sendCommand("bossbar set slime:test color green");
                mc.player.connection.sendCommand("bossbar set slime:test value 70");
                var chat = ModuleManager.CHAT;
                chat.setEnabled(true);
                chat.highlight.get().add("diamond");
                chat.hide.get().add("buy cheap");
                var split = ModuleManager.SPLIT_CHAT;
                split.setEnabled(true);
                split.words.get().add("party");
                split.rx = 0.45f;
                split.ry = 0.3f;
                split.lines.set(5.0);
                var boss = ModuleManager.BOSS_BAR;
                boss.setEnabled(true);
                boss.rx = 0.62f;
                boss.ry = 0.08f;
                boss.scale.set(1.4);
                chat.rx = 0.01f;
                chat.ry = 0.6f;
            }
            case 40 -> {
                say(mc, "<Alex> anyone got a diamond pickaxe?");
                say(mc, "<Spammer> buy cheap coins at example");
                say(mc, "<Steve> hello everyone");
                say(mc, "[Party] Alex: ready for the next round?");
                say(mc, "Notch whispers to you: nice cape!");
                say(mc, "<" + mc.player.getName().getString() + "> my own message");
                say(mc, "<Steve> hey " + mc.player.getName().getString() + ", come here");
            }
            case 60 -> shot(mc, "games_01_chat_bossbar.png");
            case 62 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
            case 72 -> shot(mc, "games_02_chat_open.png");
            case 74 -> {
                screen = new MinigamesScreen(null);
                mc.gui.setScreen(screen);
            }
            case 100 -> shot(mc, "games_03_menu.png");
            default -> {
                int k = w - 102;
                if (k >= 0 && k < GAMES.length * 40) {
                    int i = k / 40, step = k % 40;
                    if (step == 0) {
                        if (!(mc.gui.screen() instanceof MinigamesScreen)) mc.gui.setScreen(screen);
                        screen.devPlay(GAMES[i]);
                    }
                    if (step == 6 && GAMES[i].equals("battleship")) {
                        try {
                            var f = MinigamesScreen.class.getDeclaredField("game");
                            f.setAccessible(true);
                            if (f.get(screen) instanceof net.slimeclient.games.SeaBattleGame sb) sb.devDemo();
                        } catch (ReflectiveOperationException ignored) {
                        }
                    }
                    if (step == 36) shot(mc, "games_1" + i + "_" + GAMES[i] + ".png");
                    return;
                }
                int e = w - (102 + GAMES.length * 40);
                switch (e) {
                    case 0 -> mc.gui.setScreen(new FriendsScreen(null));
                    case 30 -> shot(mc, "games_20_friends.png");
                    case 32 -> mc.gui.setScreen(new WordsScreen(null, ModuleManager.CHAT.highlight));
                    case 46 -> shot(mc, "games_21_words.png");
                    case 48 -> mc.gui.setScreen(new net.slimeclient.gui.HudEditorScreen());
                    case 64 -> shot(mc, "games_22_hud_editor.png");
                    case 70 -> mc.stop();
                    default -> {}
                }
            }
        }
    }
}

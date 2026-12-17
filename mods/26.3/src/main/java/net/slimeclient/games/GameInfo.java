package net.slimeclient.games;

import java.util.function.Supplier;

/** A minigame in the Minigames menu. {@code id} is what the Slime server's leaderboard knows it as. */
public record GameInfo(String id, String name, String tagline, int color, boolean versus, String unit, Supplier<Game> make) {
    public static final GameInfo[] ALL = {
            new GameInfo("tetris", "Slime Blocks", "Stack falling blocks, clear lines", 0xFF7CFF6B, false, "pts", BlocksGame::new),
            new GameInfo("pong", "Paddle Clash", "Out-play the computer, score goals", 0xFF4DB8FF, false, "goals", PaddleGame::new),
            new GameInfo("flappy", "Flappy Slime", "Bounce through the gaps", 0xFFFFC94D, false, "gaps", FlappyGame::new),
            new GameInfo("snake", "Slime Snake", "Eat, grow, don't bite yourself", 0xFF4DFFE0, false, "pts", SnakeGame::new),
            new GameInfo("stack", "Tower Stack", "Drop each layer right on top", 0xFFFF9F43, false, "layers", StackGame::new),
            new GameInfo("minesweeper", "Minefield", "Clear the field, flag the mines", 0xFFFF5D5D, false, "s", MinesGame::new),
            new GameInfo("tictactoe", "Tic Tac Toe", "Three in a row", 0xFFC77DFF, true, "wins", TicTacToeGame::new),
            new GameInfo("connect4", "Four in a Row", "Drop discs, connect four", 0xFFFF4DD8, true, "wins", FourGame::new),
            new GameInfo("battleship", "Sea Battle", "Sink the fleet · airstrike, torpedo, sonar, mines", 0xFF3FA2FF, true, "wins", SeaBattleGame::new),
            new GameInfo("chess", "Chess", "The classic, against a friend or the computer", 0xFFE8E2D0, true, "wins", ChessGame::new),
            new GameInfo("reversi", "Reversi", "Trap their discs to flip them", 0xFF34C46B, true, "wins", ReversiGame::new),
            new GameInfo("dots", "Dots & Boxes", "Close a box, keep it, go again", 0xFFFFC94D, true, "wins", DotsGame::new),
            new GameInfo("gomoku", "Five in a Row", "Five stones in a line on a big board", 0xFFFF9F43, true, "wins", GomokuGame::new),
            new GameInfo("rps", "Hand Duel", "Rock, paper, scissors – first to three", 0xFF4DFFE0, true, "wins", RpsGame::new),
            new GameInfo("pongvs", "Paddle Duel", "Paddle Clash against a friend, first to five", 0xFFFF5D7A, true, "wins", PaddleDuelGame::new),
    };

    public static GameInfo byId(String id) {
        for (GameInfo g : ALL) if (g.id.equals(id)) return g;
        return null;
    }

    /** A score as the leaderboard shows it. */
    public String format(long score) {
        if (id.equals("minesweeper")) return score / 60 > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d", score / 60, score % 60) : score + "s";
        return String.format(java.util.Locale.ROOT, "%,d", score).replace(',', '.') + " " + unit;
    }
}

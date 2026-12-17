package net.slimeclient.games;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * A two-player game, against the computer or a friend. Player 0 always starts: online, the one who sent the invite
 * is player 0; against the computer you are player 0 unless {@link #cpuStarts} says otherwise.
 */
public abstract class VersusGame extends Game {
    public enum Mode { CPU, ONLINE }

    public Mode mode = Mode.CPU;
    /** "easy", "normal" or "hard" against the computer. */
    public String level = "normal";
    /** Which side you are (0 starts). */
    public int me = 0;
    public String opponent = "Computer";
    /** The online match this game belongs to, or null. */
    public String matchId;
    public boolean cpuStarts;
    /** The opponent left or resigned. */
    public boolean opponentLeft;
    private CompletableFuture<Object> thinking;
    private java.util.function.Consumer<Object> onThought;
    protected float thinkTime;

    public int them() {
        return 1 - me;
    }

    public boolean online() {
        return mode == Mode.ONLINE;
    }

    /** The opponent's move arrived (online). */
    public abstract void remote(String move);

    /** Whose turn it is (0 or 1), or -1 when both act at once. */
    public abstract int turn();

    public boolean myTurn() {
        return !over && turn() == me;
    }

    protected void send(String move) {
        if (online() && host != null) host.send(this, move);
    }

    /** Ends the game: 1 = you won, 0 = draw, -1 = you lost. */
    protected void finish(int result) {
        if (over) return;
        over = true;
        title = result > 0 ? "You win!" : result < 0 ? "You lose" : "Draw";
        if (result > 0) {
            GameSound.play(GameSound.S.WIN);
            fx.confetti(140, 200, 120, 260);
        } else if (result < 0) GameSound.play(GameSound.S.LOSE);
        else GameSound.play(GameSound.S.DRAW);
        if (host != null) host.versusOver(this, result > 0 ? "win" : result < 0 ? "loss" : "draw");
    }

    public void opponentGone(String reason) {
        if (over) return;
        opponentLeft = true;
        subtitle = opponent + (reason.equals("resigned") ? " resigned" : " left the game");
        finish(1);
    }

    /** The opponent closed the match without sending its last move (an older client): end without a result. */
    public void endedRemotely(String why) {
        if (over) return;
        over = true;
        opponentLeft = true;
        title = "Game over";
        subtitle = why;
        GameSound.play(GameSound.S.DRAW);
    }

    /** Runs the computer's search off the render thread; {@code done} gets the result in a later update(). */
    @SuppressWarnings("unchecked")
    protected <T> void think(Supplier<T> search, java.util.function.Consumer<T> done) {
        thinking = CompletableFuture.supplyAsync(() -> (Object) search.get());
        onThought = o -> done.accept((T) o);
        thinkTime = 0;
    }

    protected boolean thinking() {
        return thinking != null;
    }

    /** Call at the start of update(): delivers the computer's move once it is ready (and it had a moment to "think"). */
    protected void pollThinking(float dt, float minDelay) {
        if (thinking == null) return;
        thinkTime += dt;
        if (!thinking.isDone() || thinkTime < minDelay) return;
        Object r;
        try {
            r = thinking.join();
        } catch (Exception e) {
            r = null;
        }
        thinking = null;
        var f = onThought;
        onThought = null;
        if (!over && f != null) f.accept(r);
    }

    @Override
    public String scoreText() {
        return null;
    }

    @Override
    public boolean pausable() {
        return mode == Mode.CPU;
    }

    /** Text under the board: whose turn it is. */
    protected String status() {
        if (over) return title;
        if (online() && turn() != me) return "Waiting for " + opponent + "…";
        if (!online() && turn() != me) return "Computer is thinking…";
        return "Your turn";
    }
}

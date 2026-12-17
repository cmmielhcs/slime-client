package net.slimeclient.emote;

/** What a player's render state carries for their emote: mixed into the state vanilla hands to the model. */
public interface EmoteState {
    /** {@code id} 0 is no emote, otherwise the emote's ordinal + 1. */
    void slime$emote(int id, float time, float rise, float weight);

    int slime$id();

    float slime$time();

    float slime$rise();

    float slime$weight();

    /** The player's part in a Kurumi duel, or null. */
    void slime$setDuel(KurumiDuel.View v);

    KurumiDuel.View slime$duel();

    default Emote slime$current() {
        int id = slime$id();
        return id <= 0 ? null : Emote.values()[id - 1]; // below 0: a player-built emote (CustomEmote)
    }
}

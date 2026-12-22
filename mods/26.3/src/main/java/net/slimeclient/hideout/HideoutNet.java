package net.slimeclient.hideout;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.slimeclient.cosmetic.DecoModels;
import net.slimeclient.net.SlimeNet;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** What the Hideout screens show: your hideout, your clan's, your friends', the decorations and today's deco shop. */
public final class HideoutNet {
    private HideoutNet() {}

    /** GET /api/hideout, or null before it arrived. */
    public static volatile JsonObject data;
    public static volatile String error;
    public static volatile List<DecoModels.Info> decos = List.of();
    public static volatile Set<String> owned = Set.of();
    private static volatile boolean loading;

    public static DecoModels.Info info(String id) {
        for (DecoModels.Info i : decos) if (i.id().equals(id)) return i;
        return null;
    }

    public static void refresh() {
        if (loading) return;
        loading = true;
        if (decos.isEmpty()) SlimeNet.get("/api/decos").whenComplete((e, err) -> {
            if (err == null) decos = DecoModels.read(e.getAsJsonObject().getAsJsonArray("decos"));
        });
        SlimeNet.get("/api/hideout").whenComplete((e, err) -> {
            loading = false;
            take(e, err, null);
        });
    }

    private static void take(JsonElement e, Throwable err, Consumer<String> done) {
        String why = err == null ? null : SlimeNet.errorText(err);
        if (err == null) {
            JsonObject o = e.getAsJsonObject();
            Set<String> own = new HashSet<>();
            for (JsonElement x : o.getAsJsonArray("owned")) own.add(x.getAsString());
            owned = own;
            data = o;
        }
        error = why;
        if (done != null) Minecraft.getInstance().execute(() -> done.accept(why));
    }

    /** Settings, builders: every one of these answers with the new overview. {@code done} gets null or what went wrong. */
    public static void change(String path, JsonObject body, Consumer<String> done) {
        SlimeNet.post(path, body).whenComplete((e, err) -> take(e, err, done));
    }

    public static void buy(String id, Consumer<String> done) {
        JsonObject b = new JsonObject();
        b.addProperty("id", id);
        SlimeNet.post("/api/deco/buy", b).whenComplete((e, err) -> {
            if (err == null) {
                JsonObject o = e.getAsJsonObject();
                if (o.has("points")) SlimeNet.account.points = o.get("points").getAsInt();
                Set<String> own = new HashSet<>(owned);
                own.add(id);
                owned = own;
            }
            String why = err == null ? null : SlimeNet.errorText(err);
            Minecraft.getInstance().execute(() -> done.accept(why));
        });
    }

    public static void find(String name, Consumer<JsonElement> done, Consumer<String> failed) {
        JsonObject b = new JsonObject();
        b.addProperty("name", name);
        SlimeNet.post("/api/hideout/find", b).whenComplete((e, err) -> Minecraft.getInstance().execute(() -> {
            if (err == null) done.accept(e.getAsJsonObject().get("found"));
            else failed.accept(SlimeNet.errorText(err));
        }));
    }
}

package net.slimeclient.emote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.slimeclient.net.SlimeNet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.28: emotes players build themselves in the launcher's Emote Builder. Keyframes of the six body parts (degrees, model
 * angles); frame i moves to the next over its time with smoothstep, and without loop the last one goes back to standing –
 * the same as the launcher's preview (emotebuilder.js poseAt).
 */
public final class CustomEmote {
    private CustomEmote() {}

    /** One emote: per frame its time (ms) and 18 angles (head, body, right arm, left arm, right leg, left leg × x y z). */
    public static final class Def {
        public final String id, name;
        public final boolean loop;
        final int[] ms;
        final float[][] pose;
        final int total;
        /** A small number for the render state (the state carries it as a negative emote id). */
        final int handle;

        Def(String id, String name, boolean loop, int[] ms, float[][] pose, int handle) {
            this.id = id;
            this.name = name;
            this.loop = loop;
            this.ms = ms;
            this.pose = pose;
            this.handle = handle;
            int t = 0;
            for (int m : ms) t += m;
            this.total = Math.max(1, t);
        }

        /** Seconds, or 0 when it loops. */
        public float seconds() {
            return loop ? 0 : total / 1000f;
        }
    }

    private static final String[] PARTS = {"h", "b", "ra", "la", "rl", "ll"};
    private static final Map<String, Def> BY_ID = new ConcurrentHashMap<>();
    private static final List<Def> BY_HANDLE = new ArrayList<>();
    private static final Set<String> ASKING = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> MISSING = new ConcurrentHashMap<>();

    /** Your active one, as the server said; refreshed now and then. */
    private static volatile String mine;
    private static long mineAt;
    private static boolean mineAsking;

    public static synchronized Def parse(String id, JsonObject o) {
        JsonArray fr = o.getAsJsonArray("frames");
        int n = Math.min(24, fr.size());
        int[] ms = new int[n];
        float[][] pose = new float[n][18];
        for (int i = 0; i < n; i++) {
            JsonObject f = fr.get(i).getAsJsonObject();
            ms[i] = Math.max(50, Math.min(5000, f.get("d").getAsInt()));
            JsonObject p = f.getAsJsonObject("p");
            for (int k = 0; k < 6; k++) {
                JsonArray a = p.has(PARTS[k]) ? p.getAsJsonArray(PARTS[k]) : null;
                for (int j = 0; j < 3; j++) pose[i][k * 3 + j] = a == null || a.size() <= j ? 0 : Math.max(-180, Math.min(180, a.get(j).getAsFloat()));
            }
        }
        Def old = BY_ID.get(id);
        int handle = old != null ? old.handle : BY_HANDLE.size() + 1;
        Def d = new Def(id, o.has("name") ? o.get("name").getAsString() : "Custom", o.has("loop") && o.get("loop").getAsBoolean(), ms, pose, handle);
        if (old != null) BY_HANDLE.set(handle - 1, d);
        else BY_HANDLE.add(d);
        BY_ID.put(id, d);
        return d;
    }

    /** A loaded emote, or null (then it is fetched; ask again a moment later). */
    public static Def get(String id) {
        Def d = BY_ID.get(id);
        if (d != null) return d;
        fetch(id);
        return null;
    }

    static Def byHandle(int handle) {
        synchronized (CustomEmote.class) {
            return handle >= 1 && handle <= BY_HANDLE.size() ? BY_HANDLE.get(handle - 1) : null;
        }
    }

    private static void fetch(String id) {
        if (!SlimeNet.configured() || !ASKING.add(id)) return;
        Long miss = MISSING.get(id);
        if (miss != null && System.currentTimeMillis() - miss < 60_000) { ASKING.remove(id); return; }
        JsonObject b = new JsonObject();
        JsonArray ids = new JsonArray();
        ids.add(id);
        b.add("ids", ids);
        SlimeNet.post("/api/emotes/custom/get", b).whenComplete((o, err) -> {
            ASKING.remove(id);
            if (err == null && o != null && o.isJsonObject() && o.getAsJsonObject().has(id)) {
                try { parse(id, o.getAsJsonObject().getAsJsonObject(id)); } catch (RuntimeException e) { MISSING.put(id, System.currentTimeMillis()); }
            } else MISSING.put(id, System.currentTimeMillis());
        });
    }

    /** Asks the server which of your emotes is active (and loads them all), at most every 30 s unless forced. */
    public static void refreshMine(boolean force) {
        long now = System.currentTimeMillis();
        if (!SlimeNet.configured() || mineAsking || !force && now - mineAt < 30_000) return;
        mineAsking = true;
        mineAt = now;
        SlimeNet.get("/api/emotes/custom").whenComplete((o, err) -> {
            mineAsking = false;
            if (err != null || o == null || !o.isJsonObject()) return;
            JsonObject r = o.getAsJsonObject();
            for (JsonElement e : r.getAsJsonArray("emotes")) {
                JsonObject eo = e.getAsJsonObject();
                try { parse(eo.get("id").getAsString(), eo); } catch (RuntimeException ignored) {}
            }
            mine = r.has("active") && !r.get("active").isJsonNull() ? r.get("active").getAsString() : null;
        });
    }

    /** The Custom Emote key: plays your active one, or stops it when it is playing. */
    public static void key(Minecraft mc) {
        if (mc.player == null) return;
        Emotes.Playing p = Emotes.of(mc.player.getUUID());
        if (p != null && p.custom != null && p.stopping == 0) { Emotes.stop(); return; }
        Def d = mine == null ? null : BY_ID.get(mine);
        if (d == null) {
            refreshMine(true);
            if (mine == null && mineAt > 0) net.slimeclient.util.McCompat.toast(3, "Custom Emote", "Build one in the launcher: Community → Emotes");
            else net.slimeclient.util.McCompat.toast(3, "Custom Emote", "Loading… press again");
            return;
        }
        Emotes.playCustom(d);
        refreshMine(false); // pick up edits from the launcher
    }

    private static float ease(float x) {
        return x * x * (3 - 2 * x);
    }

    /** The 18 angles (degrees) at {@code ms} into the emote. */
    static float[] at(Def d, float ms) {
        float t = d.loop ? ms % d.total : Math.min(ms, d.total);
        int n = d.ms.length;
        float[] out = new float[18];
        for (int i = 0; i < n; i++) {
            if (t <= d.ms[i] || i == n - 1) {
                float[] a = d.pose[i], b = i + 1 < n ? d.pose[i + 1] : d.loop ? d.pose[0] : new float[18];
                float k = ease(Math.max(0, Math.min(1, t / d.ms[i])));
                for (int j = 0; j < 18; j++) out[j] = a[j] + (b[j] - a[j]) * k;
                return out;
            }
            t -= d.ms[i];
        }
        return out;
    }

    private static void set(ModelPart part, float[] a, int k, float w) {
        float r = (float) (Math.PI / 180);
        part.xRot += (a[k * 3] * r - part.xRot) * w;
        part.yRot += (a[k * 3 + 1] * r - part.yRot) * w;
        part.zRot += (a[k * 3 + 2] * r - part.zRot) * w;
    }

    /** Poses the model (EmoteModelMixin): {@code handle} from the render state, {@code time} in seconds. */
    public static void pose(HumanoidModel<?> m, int handle, float time, float weight) {
        Def d = byHandle(handle);
        if (d == null || weight <= 0) return;
        float[] a = at(d, time * 1000);
        float w = Math.min(1, weight);
        set(m.head, a, 0, w);
        set(m.body, a, 1, w);
        set(m.rightArm, a, 2, w);
        set(m.leftArm, a, 3, w);
        set(m.rightLeg, a, 4, w);
        set(m.leftLeg, a, 5, w);
    }
}

package net.slimeclient.hideout;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.slimeclient.cosmetic.ApexData;
import net.slimeclient.cosmetic.ApexOut;
import net.slimeclient.cosmetic.ApexRender;
import net.slimeclient.cosmetic.Badges;
import net.slimeclient.cosmetic.CosmeticFeatureRenderer;
import net.slimeclient.cosmetic.DecoModels;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.McCompat;
import net.slimeclient.util.Render2D;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.43: the decorations standing in a hideout: drawing them, bumping into them, looking at them, and (for who may change the
 * hideout) placing, moving and taking them away. Positions come from the Slime server only.
 */
public final class HideoutDecos {
    private HideoutDecos() {}

    private static final float REACH = 6, NEAR = 13, SPARKS = 26;
    private static final int BUDGET = 46_000;
    private static final long START = System.nanoTime();

    /** One placed decoration. */
    private static final class Placed {
        final int id;
        final String deco;
        final float x, y, z, r, s;
        final JsonObject data;
        final Matrix4f at = new Matrix4f(), back;
        final DecoModels.Model model;
        final float mx, my, mz, radius;
        final List<AABB> solid = new ArrayList<>();
        DecoModels.Still near, far;
        HideoutGuest body;
        UUID bodyId;
        int light;
        long lightAt;
        float dist;

        Placed(JsonObject d) {
            data = d;
            id = d.has("i") ? d.get("i").getAsInt() : -1;
            deco = d.get("d").getAsString();
            x = d.get("x").getAsFloat();
            y = d.get("y").getAsFloat();
            z = d.get("z").getAsFloat();
            r = d.get("r").getAsFloat();
            s = d.get("s").getAsFloat();
            at.translate(x, y, z).rotateY((float) Math.toRadians(r)).scale(s);
            back = at.invert(new Matrix4f());
            model = DecoModels.get(deco);
            float[] v = view(deco, model);
            Vector3f mid = at.transformPosition(new Vector3f((v[0] + v[3]) / 2, (v[1] + v[4]) / 2, (v[2] + v[5]) / 2));
            mx = mid.x;
            my = mid.y;
            mz = mid.z;
            radius = (float) Math.sqrt(sq(v[3] - v[0]) + sq(v[4] - v[1]) + sq(v[5] - v[2])) / 2 * s;
            if (model != null) for (float[] b : model.solid) solid(b);
        }

        /** What you bump into. Turned boxes are cut into small upright ones, because the game only knows straight boxes. */
        private void solid(float[] b) {
            boolean straight = Math.abs(r % 90) < 0.5f || Math.abs(r % 90) > 89.5f;
            int nx = straight ? 1 : Math.max(1, Math.min(8, Math.round((b[3] - b[0]) * s / 0.25f))), nz = straight ? 1 : Math.max(1, Math.min(8, Math.round((b[5] - b[2]) * s / 0.25f)));
            for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) {
                float x0 = b[0] + (b[3] - b[0]) * i / nx, x1 = b[0] + (b[3] - b[0]) * (i + 1) / nx, z0 = b[2] + (b[5] - b[2]) * k / nz, z1 = b[2] + (b[5] - b[2]) * (k + 1) / nz;
                Vector3f lo = new Vector3f(1e9f), hi = new Vector3f(-1e9f), p = new Vector3f();
                if (straight) for (int c = 0; c < 8; c++) {
                    at.transformPosition(p.set((c & 1) == 0 ? x0 : x1, (c & 2) == 0 ? b[1] : b[4], (c & 4) == 0 ? z0 : z1));
                    lo.min(p);
                    hi.max(p);
                } else {
                    float half = Math.max((x1 - x0), (z1 - z0)) * s / 2;
                    at.transformPosition(p.set((x0 + x1) / 2, b[1], (z0 + z1) / 2));
                    lo.set(p.x - half, p.y, p.z - half);
                    hi.set(p.x + half, p.y + (b[4] - b[1]) * s, p.z + half);
                }
                solid.add(new AABB(lo.x, lo.y, lo.z, hi.x, hi.y, hi.z));
            }
        }
    }

    private static float sq(float v) {
        return v * v;
    }

    /** The box around a decoration with what is on it (the figure of a statue, the cloth of a banner). */
    private static float[] view(String id, DecoModels.Model m) {
        return switch (id) {
            case "statue" -> new float[]{-0.62f, 0, -0.62f, 0.62f, 2.65f, 0.62f};
            case "clanbanner" -> new float[]{-1.26f, -2.15f, 0, 1.26f, 0.1f, 0.25f};
            default -> m == null ? new float[]{-0.5f, 0, -0.5f, 0.5f, 1, 0.5f} : m.view;
        };
    }

    private static final Map<Integer, Placed> PLACED = new LinkedHashMap<>();
    private static JsonObject tv;
    private static String tvShown = "";

    // ------------------------------------------------------------------ what the server says
    static void all(JsonArray list) {
        for (Integer i : new ArrayList<>(PLACED.keySet())) drop(i);
        for (JsonElement e : list) {
            Placed p = new Placed(e.getAsJsonObject());
            PLACED.put(p.id, p);
        }
        lights();
    }

    static void set(JsonObject d, boolean mine) {
        Placed p = new Placed(d);
        boolean fresh = !PLACED.containsKey(p.id);
        drop(p.id);
        PLACED.put(p.id, p);
        lights();
        burst(p, fresh);
    }

    static void remove(int id, boolean sound) {
        Placed p = PLACED.get(id);
        if (p == null) return;
        drop(id);
        lights();
        if (sound) GameSound.play(GameSound.S.TICK, 0.8f, 0.5f);
    }

    private static void drop(int id) {
        Placed p = PLACED.remove(id);
        if (p != null) dropBody(p);
    }

    private static void dropBody(Placed p) {
        var level = Minecraft.getInstance().level;
        if (p.body != null && level != null) level.removeEntity(p.body.getId(), Entity.RemovalReason.DISCARDED);
        if (p.bodyId != null) SlimeNet.STATUES.remove(p.bodyId);
        p.body = null;
        p.bodyId = null;
    }

    static void clear() {
        for (Integer i : new ArrayList<>(PLACED.keySet())) drop(i);
        placing = null;
        looked = null;
        tv = null;
        tvShown = "";
        POOL.clear();
        DecoModels.unload();
    }

    private static void lights() {
        Map<Integer, Integer> out = new HashMap<>();
        for (Placed p : PLACED.values()) {
            if (p.model == null) continue;
            for (int[] l : p.model.lights) {
                Vector3f v = p.at.transformPosition(new Vector3f(l[0], l[1] + 0.3f, l[2] + (p.model.mount.equals("wall") ? 0.3f : 0)));
                int x = (int) Math.floor(v.x), y = (int) Math.floor(v.y), z = (int) Math.floor(v.z);
                if (Hideout.grid(x, y, z)) out.merge(Hideout.cell(x, y, z), Math.max(1, Math.min(15, l[3])), Math::max);
            }
        }
        Hideout.lights(out);
    }

    private static void burst(Placed p, boolean fresh) {
        GameSound.play(GameSound.S.TICK, fresh ? 1.7f : 1.3f, 0.6f);
        var level = Minecraft.getInstance().level;
        if (level == null || !fresh) return;
        for (int i = 0; i < 14; i++) {
            double a = i / 14.0 * Math.PI * 2;
            level.addParticle(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, p.mx + Math.cos(a) * p.radius * 0.7, p.my, p.mz + Math.sin(a) * p.radius * 0.7, Math.cos(a) * 0.05, 0.05, Math.sin(a) * 0.05);
        }
    }

    /** The clip on the TVs: {v, w, h, n, ms} or null. The pictures come over a normal request, once per clip. */
    static void tv(JsonElement e) {
        tv = e == null || !e.isJsonObject() ? null : e.getAsJsonObject();
        String v = tv == null ? "" : tv.get("v").getAsString();
        if (v.equals(tvShown)) return;
        tvShown = v;
        DecoTextures.clip(null);
        if (tv == null) return;
        JsonObject b = new JsonObject();
        b.addProperty("key", Hideout.key);
        SlimeNet.post("/api/hideout/tv/get", b).thenAccept(r -> {
            byte[] png = Base64.getDecoder().decode(r.getAsJsonObject().get("png").getAsString());
            Minecraft.getInstance().execute(() -> {
                if (v.equals(tvShown)) DecoTextures.clip(png);
            });
        });
    }

    // ------------------------------------------------------------------ bumping into them
    /** Adds the boxes of the decorations around {@code box} to what the player collides with. */
    public static List<VoxelShape> collide(List<VoxelShape> list, Entity who, AABB box) {
        if (PLACED.isEmpty() || !Hideout.inside() || who != Minecraft.getInstance().player) return list;
        AABB feet = who.getBoundingBox();
        List<VoxelShape> out = null;
        for (Placed p : PLACED.values()) {
            if (Math.abs(p.mx - feet.getCenter().x) > p.radius + 4 || Math.abs(p.mz - feet.getCenter().z) > p.radius + 4) continue;
            for (AABB b : p.solid) {
                // whoever already stands in one (it was put there just now) can walk out
                if (!b.intersects(box) || b.intersects(feet.deflate(0.01))) continue;
                if (out == null) out = new ArrayList<>(list);
                out.add(Shapes.create(b));
            }
        }
        return out == null ? list : out;
    }

    // ------------------------------------------------------------------ looking at one
    private static Placed looked;

    private static Vec3 eye() {
        return Minecraft.getInstance().player.getEyePosition();
    }

    /** Distance along the ray to the box, or -1. */
    private static float hit(float[] b, Vector3f o, Vector3f d) {
        float lo = 0, hi = 1e9f;
        for (int i = 0; i < 3; i++) {
            float v = d.get(i), p = o.get(i);
            if (Math.abs(v) < 1e-7f) {
                if (p < b[i] || p > b[i + 3]) return -1;
                continue;
            }
            float a = (b[i] - p) / v, c = (b[i + 3] - p) / v;
            lo = Math.max(lo, Math.min(a, c));
            hi = Math.min(hi, Math.max(a, c));
        }
        return lo <= hi ? lo : -1;
    }

    private static Placed look(Minecraft mc) {
        if (placing != null || McCompat.screen() != null) return null;
        Vec3 e = eye(), v = mc.player.getLookAngle();
        double wall = REACH;
        BlockHitResult block = mc.level.clip(new ClipContext(e, e.add(v.scale(REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (block.getType() != HitResult.Type.MISS) wall = block.getLocation().distanceTo(e) + 0.12;
        Placed best = null;
        for (Placed p : PLACED.values()) {
            if (sq((float) (p.mx - e.x)) + sq((float) (p.my - e.y)) + sq((float) (p.mz - e.z)) > sq(REACH + p.radius)) continue;
            // the ray in the piece's own space: distances there are 1 / size of ours
            Vector3f o = p.back.transformPosition(new Vector3f((float) e.x, (float) e.y, (float) e.z)), d = p.back.transformDirection(new Vector3f((float) v.x, (float) v.y, (float) v.z));
            float t = hit(view(p.deco, p.model), o, d);
            if (t < 0 || t > wall) continue;
            wall = t;
            best = p;
        }
        return best;
    }

    // ------------------------------------------------------------------ placing
    /** What is in your hand to be placed: a new one, or a placed one you picked up. */
    private static final class Hand {
        DecoModels.Info info;
        Placed moved;
        float turn, size = 1;
        /** where it would stand now; null when you look at nothing */
        Placed ghost;
        boolean ok;
        String why;
    }

    private static Hand placing;
    private static String note;
    private static long noteAt;

    static void note(String s) {
        note = s;
        noteAt = System.currentTimeMillis();
    }

    public static boolean placing() {
        return placing != null;
    }

    static void stopPlacing() {
        placing = null;
    }

    public static void start(DecoModels.Info d) {
        if (!Hideout.inside() || !Hideout.edit) return;
        placing = new Hand();
        placing.info = d;
    }

    private static void pickUp(Placed p) {
        Hand h = new Hand();
        h.moved = p;
        h.info = HideoutNet.info(p.deco);
        h.size = p.s;
        placing = h;
        GameSound.play(GameSound.S.TICK, 1.1f, 0.5f);
    }

    /** For the dev test: stand in front of the n-th decoration. */
    public static void testLook(Minecraft mc, int n) {
        Placed p = new ArrayList<>(PLACED.values()).get(n);
        double a = Math.toRadians(p.r);
        mc.player.setPos(p.x + Math.sin(a) * 2.6, 21, p.z + Math.cos(a) * 2.6);
        mc.player.setYRot(180 - p.r);
        mc.player.setXRot(5);
    }

    public static int count() {
        return PLACED.size();
    }

    private static double snap(double v, double g) {
        return Math.round(v / g) * g;
    }

    private static void aim(Minecraft mc, Hand h) {
        h.ghost = null;
        h.ok = false;
        String id = h.moved != null ? h.moved.deco : h.info.id();
        DecoModels.Model m = DecoModels.get(id);
        if (m == null) return;
        Vec3 e = eye(), v = mc.player.getLookAngle();
        BlockHitResult hit = mc.level.clip(new ClipContext(e, e.add(v.scale(8)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        boolean miss = hit.getType() == HitResult.Type.MISS, fine = mc.player.isShiftKeyDown();
        double grid = fine ? 1 / 16.0 : 0.25;
        Vec3 at = hit.getLocation();
        var n = hit.getDirection();
        double x = at.x, y = at.y, z = at.z;
        float turn;
        h.why = null;
        if (m.mount.equals("wall")) {
            if (miss || n.getStepY() != 0) h.why = "This hangs on a wall – look at one.";
            turn = (float) Math.toDegrees(Math.atan2(n.getStepX(), n.getStepZ()));
            if (n.getStepX() == 0) x = snap(x, grid);
            else z = snap(z, grid);
            float[] b = view(id, m);
            y = snap(y - (b[1] + b[4]) / 2 * h.size, grid); // you look at its middle
        } else {
            boolean up = m.mount.equals("ceiling");
            // a lamp on a table: the tops of other decorations count as floor
            if (!up) {
                double best = miss ? 8 : at.distanceTo(e);
                for (Placed p : PLACED.values()) {
                    if (p == h.moved) continue;
                    for (AABB b : p.solid) {
                        if (v.y >= -0.02 || e.y <= b.maxY) continue;
                        double t = (b.maxY - e.y) / v.y, px = e.x + v.x * t, pz = e.z + v.z * t;
                        if (t > best || px < b.minX || px > b.maxX || pz < b.minZ || pz > b.maxZ) continue;
                        best = t;
                        x = px;
                        y = b.maxY;
                        z = pz;
                        miss = false;
                        n = net.minecraft.core.Direction.UP;
                    }
                }
            }
            if (miss) h.why = up ? "This hangs from a ceiling – look up at one." : "Look at the floor.";
            else if (n.getStepY() != (up ? -1 : 1)) {
                if (up) h.why = "This hangs from a ceiling – look up at one.";
                else {
                    // you look at a wall: in front of it, down on the floor
                    float[] b = view(id, m);
                    double off = Math.max(b[5] - b[2], b[3] - b[0]) / 2 * h.size + 0.02;
                    x += n.getStepX() * off;
                    z += n.getStepZ() * off;
                    BlockHitResult down = mc.level.clip(new ClipContext(new Vec3(x, y, z), new Vec3(x, y - 5, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
                    if (down.getType() == HitResult.Type.MISS) h.why = "There is no floor here.";
                    else y = down.getLocation().y;
                }
            }
            x = snap(x, grid);
            z = snap(z, grid);
            turn = (float) snap(Math.toDegrees(Math.atan2(e.x - x, e.z - z)), fine ? 15 : 45) + h.turn;
        }
        if (!Hideout.buildable((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))) h.why = "The hideout ends here.";
        else if (h.moved == null && PLACED.size() >= Hideout.maxDeco) h.why = "This hideout is full: " + Hideout.maxDeco + " decorations.";
        JsonObject o = h.moved != null ? h.moved.data.deepCopy() : new JsonObject();
        o.addProperty("d", id);
        o.addProperty("x", x);
        o.addProperty("y", y);
        o.addProperty("z", z);
        o.addProperty("r", ((turn % 360) + 360) % 360);
        o.addProperty("s", h.size);
        if (h.moved == null && id.equals("clanbanner") && net.slimeclient.net.Clan.inClan) o.addProperty("tag", net.slimeclient.net.Clan.tag);
        h.ghost = new Placed(o);
        h.ok = h.why == null;
    }

    private static void place(Hand h) {
        if (h.ghost == null || !h.ok) {
            note(h.why == null ? "Look at the floor." : h.why);
            return;
        }
        Placed g = h.ghost;
        JsonObject o = Hideout.msg(h.moved != null ? "mv" : "add");
        if (h.moved != null) o.addProperty("i", h.moved.id);
        else o.addProperty("d", g.deco);
        o.addProperty("x", g.x);
        o.addProperty("y", g.y);
        o.addProperty("z", g.z);
        o.addProperty("r", g.r);
        o.addProperty("s", g.s);
        Hideout.send(o);
        if (h.moved != null) placing = null; // a new one stays in the hand: lanterns come in rows
    }

    // ------------------------------------------------------------------ mouse
    private static boolean swallow;

    /** Left click. True = the game does nothing with it. */
    public static boolean attack() {
        if (!Hideout.inside()) return false;
        if (placing != null) {
            placing = null;
            swallow = true;
            return true;
        }
        if (looked != null && Hideout.edit) {
            JsonObject o = Hideout.msg("del");
            o.addProperty("i", looked.id);
            Hideout.send(o);
            looked = null;
            swallow = true;
            return true;
        }
        if (!Hideout.edit) {
            note("You are visiting – only the owner can change things here.");
            return true;
        }
        return false;
    }

    /** Holding the left button: true = nothing breaks. */
    public static boolean holdingAttack() {
        if (!Hideout.inside()) return false;
        if (!Minecraft.getInstance().options.keyAttack.isDown()) swallow = false;
        return !Hideout.edit || swallow || placing != null || looked != null;
    }

    /** Right click. True = the game does nothing with it. */
    public static boolean use() {
        if (!Hideout.inside()) return false;
        if (placing != null) {
            place(placing);
            return true;
        }
        if (looked == null) return false; // doors, trapdoors and buttons still work for visitors, only in their own game
        boolean sneak = Minecraft.getInstance().player.isShiftKeyDown();
        if (looked.deco.equals("arcade") && !(sneak && Hideout.edit)) {
            net.slimeclient.gui.MinigamesScreen.open(null);
            return true;
        }
        if (!Hideout.edit) return true;
        if (looked.deco.equals("statue") && !sneak) {
            JsonObject o = Hideout.msg("look");
            o.addProperty("i", looked.id);
            Hideout.send(o);
            note("The statue wears what you wear now.");
            return true;
        }
        pickUp(looked);
        return true;
    }

    /** The mouse wheel turns what you are placing (with Ctrl: its size). */
    public static boolean scroll(double by) {
        if (placing == null || McCompat.screen() != null) return false;
        boolean wall = placing.ghost != null && placing.ghost.model != null && placing.ghost.model.mount.equals("wall");
        if (wall || Minecraft.getInstance().options.keySprint.isDown()) placing.size = Math.max(0.5f, Math.min(2, placing.size + (by > 0 ? 0.1f : -0.1f)));
        else placing.turn += by > 0 ? 15 : -15;
        GameSound.play(GameSound.S.TICK, 1.5f, 0.25f);
        return true;
    }

    // ------------------------------------------------------------------ every tick
    static void tick(Minecraft mc) {
        if (placing != null && placing.moved != null && PLACED.get(placing.moved.id) != placing.moved) placing = null;
        long now = System.currentTimeMillis();
        for (Placed p : PLACED.values()) {
            if (now - p.lightAt > 600) {
                p.lightAt = now;
                p.light = light(mc, p);
            }
            if (p.deco.equals("statue") && p.body == null && p.data.has("uuid")) statue(mc, p);
        }
    }

    private static int light(Minecraft mc, Placed p) {
        int block = 0, sky = 0;
        boolean wall = p.model != null && p.model.mount.equals("wall");
        for (int i = 0; i < 3; i++) {
            Vector3f v = wall ? p.at.transformPosition(new Vector3f((i - 1) * 0.5f, 0.4f, 0.4f)) : new Vector3f(p.mx, i == 0 ? p.my : i == 1 ? p.my + p.radius * 0.6f : p.y + 0.3f, p.mz);
            BlockPos b = BlockPos.containing(v.x, v.y, v.z);
            block = Math.max(block, mc.level.getBrightness(LightLayer.BLOCK, b));
            sky = Math.max(sky, mc.level.getBrightness(LightLayer.SKY, b));
        }
        return (block | 1) << 4 | (sky | 1) << 20; // in steps of two, so more pieces are drawn together
    }

    /** The player on the pedestal, wearing what its owner wore when it was set up (the server wrote that down). */
    private static void statue(Minecraft mc, Placed p) {
        String u = p.data.get("uuid").getAsString();
        UUID owner = u.contains("-") ? UUID.fromString(u) : new UUID(Long.parseUnsignedLong(u.substring(0, 16), 16), Long.parseUnsignedLong(u.substring(16), 16));
        UUID id = UUID.nameUUIDFromBytes(("slime-statue:" + Hideout.key + ":" + p.id).getBytes());
        SlimeNet.statue(id, p.data.has("look") ? p.data.getAsJsonObject("look") : new JsonObject());
        String name = p.data.has("name") ? p.data.get("name").getAsString() : "Slime";
        p.bodyId = id;
        p.body = new HideoutGuest(mc.level, id, name, owner, true);
        p.body.put(p.x, p.y + 0.625f * p.s, p.z, -p.r, 0, p.s);
        mc.level.addEntity(p.body);
    }

    // ------------------------------------------------------------------ drawing
    private static final Map<Integer, ApexOut> POOL = new HashMap<>();
    private static final Matrix4f M = new Matrix4f();

    private static ApexOut group(int light) {
        return POOL.computeIfAbsent(light, k -> new ApexOut());
    }

    private static final int FULL = 0xF000F0;

    public static void register() {
        net.slimeclient.platform.Hooks.BEFORE_ENTITIES.add((slimeM, slimeQ) -> render(slimeM != null ? slimeM : new PoseStack(), new SubmitNodeCollector(slimeQ != null ? slimeQ : Minecraft.getInstance().renderBuffers().bufferSource())));
    }

    private static void render(PoseStack m, SubmitNodeCollector c) {
        if (!Hideout.inside() || m == null || c == null) return;
        Minecraft mc = Minecraft.getInstance();
        double[] cam = McCompat.camera();
        if (cam == null || mc.player == null) return;
        double yaw = Math.toRadians(cam[3]), pitch = Math.toRadians(cam[4]);
        float fx = (float) (-Math.sin(yaw) * Math.cos(pitch)), fy = (float) -Math.sin(pitch), fz = (float) (Math.cos(yaw) * Math.cos(pitch));
        float[] right = {(float) -Math.cos(yaw), 0, (float) -Math.sin(yaw)}, up = {(float) (-Math.sin(yaw) * Math.sin(pitch)), (float) Math.cos(pitch), (float) (Math.cos(yaw) * Math.sin(pitch))};
        double t = (System.nanoTime() - START) / 1e9;
        // the widest view angle (corner to corner), to leave out what is behind you
        double aspect = mc.getWindow().getGuiScaledWidth() / (double) Math.max(1, mc.getWindow().getGuiScaledHeight()), tan = Math.tan(Math.toRadians(McCompat.fov()) / 2);
        double half = Math.min(1.5, Math.atan(tan * Math.sqrt(1 + aspect * aspect)) + 0.12), cos = Math.cos(half), sin = Math.sin(half);
        for (ApexOut o : POOL.values()) for (ApexOut.Batch b : o.batches) b.n = 0;
        List<Placed> seen = new ArrayList<>();
        Placed moved = placing == null ? null : placing.moved;
        for (Placed p : PLACED.values()) {
            if (p.model == null || p == moved) continue;
            float dx = (float) (p.mx - cam[0]), dy = (float) (p.my - cam[1]), dz = (float) (p.mz - cam[2]), far = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), r = p.radius + 0.4f;
            p.dist = Math.max(0, far - p.radius);
            if (far > r) {
                double along = dx * fx + dy * fy + dz * fz, side = Math.sqrt(Math.max(0, far * far - along * along));
                if (side * cos - along * sin > r || p.dist > 40 * p.radius + 30) continue;
            }
            seen.add(p);
        }
        seen.sort((a, b) -> Float.compare(a.dist, b.dist));
        ApexOut full = group(FULL);
        int quads = 0;
        for (Placed p : seen) {
            boolean near = p.dist < NEAR && quads + p.model.quads < BUDGET;
            DecoModels.Still s;
            if (near) {
                if (p.near == null) p.near = new DecoModels.Still(p.model, p.at);
                s = p.near;
                quads += p.model.quads;
            } else {
                DecoModels.Model f = DecoModels.far(p.deco);
                quads += f.quads;
                if (quads > BUDGET * 2) break;
                if (p.far == null) p.far = new DecoModels.Still(f, p.at);
                s = p.far;
            }
            ApexOut lit = group(p.light);
            DecoModels.draw(s, p.at, t, p.dist < SPARKS, right, up, lit, full);
            if (p.dist < 30) extras(p, t, lit, full, right, up);
        }
        if (placing != null && placing.ghost != null) {
            Placed g = placing.ghost;
            DecoModels.Model f = DecoModels.far(g.deco);
            DecoModels.draw(new DecoModels.Still(f, g.at), g.at, t, false, right, up, group(FULL - 0x100010), full);
            ring(g, placing.ok, t, full);
        } else if (looked != null && Hideout.edit) corners(looked, full);
        m.pushPose();
        m.translate(-cam[0], -cam[1], -cam[2]);
        for (Map.Entry<Integer, ApexOut> e : POOL.entrySet()) if (!e.getValue().isEmpty()) ApexRender.submit(m, c, e.getValue(), e.getKey(), OverlayTexture.NO_OVERLAY, null);
        m.popPose();
    }

    /** A bright ring under what you are placing: green when it can stand there. */
    private static void ring(Placed g, boolean ok, double t, ApexOut out) {
        int col = ok ? 0xFF3CFF7A : 0xFFFF4A4A;
        float[] v = view(g.deco, g.model);
        float r = Math.max(v[3] - v[0], v[5] - v[2]) * 0.62f + 0.03f * (float) Math.sin(t * 5);
        if (g.model.mount.equals("wall")) M.set(g.at).translate(0, (v[1] + v[4]) / 2, 0.03f);
        else M.set(g.at).translate(0, g.model.mount.equals("ceiling") ? -0.02f : 0.02f, 0).rotateX((float) (g.model.mount.equals("ceiling") ? Math.PI / 2 : -Math.PI / 2));
        // cell 3 of the atlas is a ring
        DecoModels.picture(out, ApexData.ADD, DecoModels.ATLAS, M, -r, -r, r, r, 0, 3.02f / 8, 0, 3.98f / 8, 1, col);
    }

    /** Thin bright corners around the decoration you look at. */
    private static void corners(Placed p, ApexOut out) {
        float[] v = view(p.deco, p.model);
        float w = 0.012f, e = 0.03f;
        for (int c = 0; c < 8; c++) {
            float x = (c & 1) == 0 ? v[0] - e : v[3] + e, y = (c & 2) == 0 ? v[1] : v[4] + e, z = (c & 4) == 0 ? v[2] - e : v[5] + e;
            float sx = (c & 1) == 0 ? 1 : -1, sy = (c & 2) == 0 ? 1 : -1, sz = (c & 4) == 0 ? 1 : -1, l = 0.16f;
            bar(out, p.at, x, y, z, x + sx * l, y + w, z + w);
            bar(out, p.at, x, y, z, x + w, y + sy * l, z + w);
            bar(out, p.at, x, y, z, x + w, y + w, z + sz * l);
        }
    }

    private static void bar(ApexOut out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1) {
        int c = 0xFF8CFFB0;
        float a = Math.min(x0, x1), b = Math.max(x0, x1), d = Math.min(y0, y1), e = Math.max(y0, y1), f = Math.min(z0, z1), g = Math.max(z0, z1);
        DecoModels.face(out, ApexData.GLOW, m, new float[]{a, d, g, b, d, g, b, e, g, a, e, g}, c);
        DecoModels.face(out, ApexData.GLOW, m, new float[]{b, d, f, a, d, f, a, e, f, b, e, f}, c);
        DecoModels.face(out, ApexData.GLOW, m, new float[]{b, d, g, b, d, f, b, e, f, b, e, g}, c);
        DecoModels.face(out, ApexData.GLOW, m, new float[]{a, d, f, a, d, g, a, e, g, a, e, f}, c);
        DecoModels.face(out, ApexData.GLOW, m, new float[]{a, e, g, b, e, g, b, e, f, a, e, f}, c);
        DecoModels.face(out, ApexData.GLOW, m, new float[]{a, d, f, b, d, f, b, d, g, a, d, g}, c);
    }

    // ------------------------------------------------------------------ what the trophies show
    private static final float[][] CUPS = {{0, 1.4f}, {-0.5f, 1.4f}, {0.5f, 1.4f}, {0.04f, 0.755f}, {-0.46f, 0.755f}, {0.54f, 0.755f}, {0, 0.12f}, {-0.5f, 0.12f}, {0.5f, 0.12f}};

    private static void extras(Placed p, double t, ApexOut lit, ApexOut full, float[] right, float[] up) {
        switch (p.deco) {
            case "statue" -> {
                if (p.dist < 9 && p.data.has("name")) {
                    String n = p.data.get("name").getAsString();
                    DecoModels.text(lit, ApexData.SOLID, p.at, n, 0, 0.335f, Math.min(0.0088f, 0.37f / (n.length() * 6)), 0xFF4A2E08, x -> 0.4955f);
                }
            }
            case "badgewall" -> {
                JsonArray a = p.data.has("badges") ? p.data.getAsJsonArray("badges") : new JsonArray();
                List<Integer> have = new ArrayList<>();
                for (JsonElement e : a) for (int i = 0; i < Badges.ALL.size(); i++) if (Badges.ALL.get(i).id().equals(e.getAsString())) have.add(i);
                int n = Math.min(24, have.size()), cols = n <= 4 ? Math.max(1, n) : n <= 10 ? 5 : n <= 15 ? 5 : 8, rows = (n + cols - 1) / cols;
                float cw = 2.7f / Math.max(cols, 4), ch = 1.36f / Math.max(rows, 1), sz = Math.min(0.62f, Math.min(cw, ch) * 0.8f) / 2;
                for (int i = 0; i < n; i++) {
                    int row = i / cols, in = row == rows - 1 ? n - row * cols : cols;
                    float x = (i % cols - (in - 1) / 2f) * cw, y = 0.7f + ((rows - 1) / 2f - row) * ch;
                    float[] v = Badges.ALL.get(have.get(i)).v();
                    float bob = 0.012f * (float) Math.sin(t * 1.6 + i * 1.3);
                    DecoModels.picture(full, ApexData.GLOW, DecoModels.BADGES - have.get(i), p.at, x - sz, y - sz + bob, x + sz, y + sz + bob, 0.085f, 0, v[0], 1, v[1], -1);
                }
                if (n == 0) DecoModels.text(full, ApexData.GLOW, p.at, "NO BADGES YET", 0, 0.65f, 0.022f, 0xFF7F8AB0, x -> 0.06f);
            }
            case "cupshelf" -> {
                JsonArray a = p.data.has("cups") ? p.data.getAsJsonArray("cups") : new JsonArray();
                int slot = 0, more = 0;
                for (int k = 0; k < 3 && k < a.size(); k++) for (int i = 0; i < a.get(k).getAsInt(); i++) {
                    if (slot >= CUPS.length) {
                        more++;
                        continue;
                    }
                    M.set(p.at).translate(CUPS[slot][0], CUPS[slot][1], 0.3f);
                    slot++;
                    DecoModels.Model cup = p.dist < 8 ? DecoModels.get("cup" + (k + 1)) : DecoModels.far("cup" + (k + 1));
                    if (cup != null) DecoModels.draw(cupStill(p, slot, cup, k), M, t, p.dist < 10, right, up, lit, full);
                }
                if (slot == 0) DecoModels.text(full, ApexData.GLOW, p.at, "WIN A TOURNAMENT", 0, 1.5f, 0.0135f, 0xFFB79A5A, x -> 0.07f);
                if (more > 0) DecoModels.text(full, ApexData.GLOW, p.at, "+" + more, 0.72f, 0.17f, 0.012f, 0xFFFFE28A, x -> 0.561f);
            }
            case "cliptv" -> screen(p, t, full);
            case "clanbanner" -> banner(p, t, lit, full);
            default -> { }
        }
    }

    private static final Map<String, DecoModels.Still> CUP_STILLS = new HashMap<>();

    private static DecoModels.Still cupStill(Placed p, int slot, DecoModels.Model m, int k) {
        String id = p.x + "," + p.y + "," + p.z + "," + p.r + "," + p.s + ":" + slot + ":" + k + ":" + m.quads;
        if (CUP_STILLS.size() > 200) CUP_STILLS.clear();
        return CUP_STILLS.computeIfAbsent(id, q -> new DecoModels.Still(m, new Matrix4f(M)));
    }

    private static void screen(Placed p, double t, ApexOut full) {
        float x = 1.24f, y0 = 0.05f, y1 = 1.44f, z = 0.103f;
        if (tv != null && DecoTextures.hasClip()) {
            int n = Math.max(1, tv.get("n").getAsInt()), ms = Math.max(30, tv.get("ms").getAsInt()), f = (int) ((long) (t * 1000) / ms % n);
            DecoModels.picture(full, ApexData.GLOW, DecoModels.TV, p.at, -x, y0, x, y1, z, 0, (f + 0.02f) / n, 1, (f + 0.98f) / n, -1);
            return;
        }
        // no clip for you: the slime logo wanders over a dark screen
        DecoModels.face(full, ApexData.GLOW, p.at, new float[]{-x, y0, z, x, y0, z, x, y1, z, -x, y1, z}, 0xFF0B1712);
        float px = (float) Math.sin(t * 0.43) * 0.9f, py = 0.75f + (float) Math.sin(t * 0.61) * 0.42f, s = 0.2f;
        DecoModels.picture(full, ApexData.GLOW, DecoModels.TV, p.at, px - s, py - s, px + s, py + s, z + 0.002f, 0, 0, 1, 1, -1);
    }

    private static float cloth(float x, double t) {
        return 0.125f + 0.035f * (float) Math.sin((x + 1.05f) / 2.1f * 14.4f - t * 1.9);
    }

    private static void banner(Placed p, double t, ApexOut lit, ApexOut full) {
        int col = 0xFF3C9A3A;
        try {
            if (p.data.has("color")) col = 0xFF000000 | Integer.parseInt(p.data.get("color").getAsString().replace("#", ""), 16);
        } catch (NumberFormatException ignored) {
            // the plain green
        }
        int gold = 0xFFFFE28A, dark = Gfx.shade(col, 0.55f), f = 24;
        for (int i = 0; i < f; i++) {
            float x0 = -1.05f + i * 2.1f / f, x1 = x0 + 2.1f / f, z0 = cloth(x0, t), z1 = cloth(x1, t), e0 = end(x0), e1 = end(x1);
            int c = Gfx.mix(col, dark, 0.35f + 0.35f * (z0 - z1) / 0.03f); // light and shadow of the folds
            boolean edge = i == 0 || i == f - 1;
            strip(lit, p.at, x0, x1, z0, z1, -0.06f, -0.16f, -0.06f, -0.16f, gold);
            strip(lit, p.at, x0, x1, z0, z1, -0.16f, e0 + 0.08f, -0.16f, e1 + 0.08f, edge ? gold : c);
            strip(lit, p.at, x0, x1, z0, z1, e0 + 0.08f, e0, e1 + 0.08f, e1, gold);
        }
        String tag = p.data.has("tag") ? p.data.get("tag").getAsString() : "CLAN";
        DecoModels.text(full, ApexData.GLOW, p.at, tag, 0, -0.98f, Math.min(0.075f, 1.75f / Math.max(1, tag.length() * 6)), 0xFFFFFFFF, x -> cloth(x, t) + 0.012f);
        if (p.data.has("level")) DecoModels.text(full, ApexData.GLOW, p.at, "LEVEL " + p.data.get("level").getAsInt(), 0, -1.3f, 0.025f, gold, x -> cloth(x, t) + 0.012f);
        int wins = p.data.has("wins") ? p.data.get("wins").getAsInt() : 0;
        if (wins > 0) DecoModels.text(full, ApexData.GLOW, p.at, wins + (wins == 1 ? " WAR WON" : " WARS WON"), 0, -1.56f, 0.019f, 0xFFE8E0C8, x -> cloth(x, t) + 0.012f);
    }

    private static float end(float x) {
        return -1.81f - 0.32f * (1 - Math.abs(x) / 1.05f);
    }

    /** One upright strip of the cloth, seen from both sides. */
    private static void strip(ApexOut out, Matrix4f m, float x0, float x1, float z0, float z1, float a0, float b0, float a1, float b1, int c) {
        DecoModels.face(out, ApexData.SOLID, m, new float[]{x0, b0, z0, x1, b1, z1, x1, a1, z1, x0, a0, z0}, c);
        DecoModels.face(out, ApexData.SOLID, m, new float[]{x1, b1, z1 - 0.004f, x0, b0, z0 - 0.004f, x0, a0, z0 - 0.004f, x1, a1, z1 - 0.004f}, c);
    }

    // ------------------------------------------------------------------ on the screen
    public static void hud(GuiGraphics ctx, int w, int h) {
        if (!Hideout.inside()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (placing != null) aim(mc, placing);
        looked = look(mc);
        String who = Hideout.edit ? "Building" : "Visiting";
        int col = Hideout.edit ? 0xFF6BFF8A : 0xFFFFD36B;
        float tw = Gfx.width(Hideout.title, 0.95f), sw = Gfx.width(who, 0.62f), bw = tw + sw + 34;
        float x = (w - bw) / 2, y = 26; // under the compass
        Gfx.glow(ctx, x, y, bw, 18, 9, Gfx.alpha(col, 0.2f), 6);
        Gfx.round(ctx, x, y, bw, 18, 9, 0xC80C110E);
        Gfx.outline(ctx, x, y, bw, 18, 9, 1, Gfx.alpha(col, 0.4f));
        Gfx.text(ctx, Hideout.title, x + 10, y + 5.5f, 0xFFFFFFFF, 0.95f);
        Gfx.round(ctx, x + tw + 17, y + 4, sw + 9, 10, 5, Gfx.alpha(col, 0.18f));
        Gfx.text(ctx, who, x + tw + 21.5f, y + 6.7f, col, 0.62f);
        if (McCompat.screen() == null) {
            String a = null, b = null;
            int c = 0xFFFFFFFF;
            if (placing != null) {
                a = placing.info == null ? "" : placing.info.name();
                boolean wall = placing.ghost != null && placing.ghost.model != null && placing.ghost.model.mount.equals("wall");
                b = placing.why != null ? placing.why : "Right click: place · Left click: stop · Wheel: " + (wall ? "size" : "turn · Ctrl + wheel: size") + " · Sneak: exact";
                if (placing.why != null) c = 0xFFFF9A9A;
            } else if (looked != null) {
                DecoModels.Info i = HideoutNet.info(looked.deco);
                a = i == null ? looked.deco : i.name();
                if (i != null) c = net.slimeclient.cosmetic.Cosmetics.rarityColor(i.rarity()) | 0xFF000000;
                boolean arcade = looked.deco.equals("arcade"), statue = looked.deco.equals("statue");
                if (Hideout.edit) b = "Left click: put away · " + (arcade ? "Right click: play · Sneak + right click: move" : statue ? "Right click: wear what I wear · Sneak + right click: move" : "Right click: move");
                else if (arcade) b = "Right click: play";
            }
            if (a != null) {
                Gfx.centerShadow(ctx, a, w / 2f, h / 2f + 16, c, 0.85f);
                if (b != null) Gfx.centerShadow(ctx, b, w / 2f, h / 2f + 27, placing != null && placing.why != null ? 0xFFFF9A9A : 0xFFC4CEC7, 0.62f);
            } else if (Hideout.edit) {
                String k = net.slimeclient.SlimeClient.pingKey == null ? "G" : net.slimeclient.SlimeClient.pingKey.getTranslatedKeyMessage().getString();
                Gfx.centerShadow(ctx, k + ": decorations", w / 2f, y + 22, 0xB0C4CEC7, 0.6f);
            }
        }
        long age = System.currentTimeMillis() - noteAt;
        if (note != null && age < 3200) {
            float al = Math.min(1, (3200 - age) / 400f), nw = Gfx.width(note, 0.8f) + 22;
            Gfx.round(ctx, (w - nw) / 2, h - 78, nw, 17, 7, Gfx.alpha(0xF0181311, al));
            Gfx.outline(ctx, (w - nw) / 2, h - 78, nw, 17, 7, 1, Gfx.alpha(0xFFFFB45C, al * 0.6f));
            Gfx.center(ctx, note, w / 2f, h - 73, Gfx.alpha(0xFFFFE2C0, al), 0.8f);
        }
    }
}

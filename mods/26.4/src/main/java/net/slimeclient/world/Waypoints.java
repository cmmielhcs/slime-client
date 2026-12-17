package net.slimeclient.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.SlimeClient;
import net.slimeclient.games.Gfx;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.McCompat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Waypoints: places you mark in a world (per server or singleplayer world, per dimension), drawn on the HUD with a beam,
 * name and distance; one for where you last died; and sharing with a friend or your whole party through the Slime server.
 * The marks are projected onto the screen by hand (eye position, yaw, pitch, FOV), so this is the same code on every
 * Minecraft version. Saved in config/slimeclient-waypoints.json.
 */
public final class Waypoints {
    private Waypoints() {}

    public static final class Point {
        public String name;
        public int x, y, z;
        public String dim;
        public int color;
        public boolean visible = true, death;
        public long at;

        public Point(String name, int x, int y, int z, String dim, int color) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dim = dim;
            this.color = color;
            this.at = System.currentTimeMillis();
        }
    }

    /** A waypoint someone shared with you, waiting for "Add". */
    public record Shared(String from, String world, Point point) {}

    public static final int[] COLORS = {0xFF7CFF6B, 0xFF4DB8FF, 0xFFFFC94D, 0xFFFF5D5D, 0xFFB04DFF, 0xFFFF9F43, 0xFF5CF2FF, 0xFFFFFFFF};
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-waypoints.json");
    private static JsonObject worlds = new JsonObject();
    public static final List<Shared> INCOMING = new ArrayList<>();
    private static boolean loaded;
    private static long lastInbox, lastTickNanos;
    private static boolean wasDead;

    // ------------------------------------------------------------------ storage
    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(FILE)) return;
            JsonObject o = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
            if (o.has("worlds")) worlds = o.getAsJsonObject("worlds");
            if (o.has("incoming")) for (JsonElement e : o.getAsJsonArray("incoming")) {
                JsonObject j = e.getAsJsonObject();
                INCOMING.add(new Shared(j.get("from").getAsString(), j.get("world").getAsString(), fromJson(j.getAsJsonObject("point"))));
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not read waypoints", e);
        }
    }

    public static void save() {
        JsonObject o = new JsonObject();
        o.add("worlds", worlds);
        JsonArray in = new JsonArray();
        for (Shared s : INCOMING) {
            JsonObject j = new JsonObject();
            j.addProperty("from", s.from());
            j.addProperty("world", s.world());
            j.add("point", toJson(s.point()));
            in.add(j);
        }
        o.add("incoming", in);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not save waypoints", e);
        }
    }

    private static JsonObject toJson(Point p) {
        JsonObject j = new JsonObject();
        j.addProperty("name", p.name);
        j.addProperty("x", p.x);
        j.addProperty("y", p.y);
        j.addProperty("z", p.z);
        j.addProperty("dim", p.dim);
        j.addProperty("color", String.format(Locale.ROOT, "#%06X", p.color & 0xFFFFFF));
        j.addProperty("visible", p.visible);
        j.addProperty("death", p.death);
        j.addProperty("at", p.at);
        return j;
    }

    private static Point fromJson(JsonObject j) {
        int color = 0xFF7CFF6B;
        try {
            color = 0xFF000000 | Integer.parseInt(j.get("color").getAsString().substring(1), 16);
        } catch (Exception ignored) {
        }
        Point p = new Point(j.has("name") ? j.get("name").getAsString() : "Waypoint", j.get("x").getAsInt(), j.get("y").getAsInt(), j.get("z").getAsInt(),
                j.has("dim") ? j.get("dim").getAsString() : "minecraft:overworld", color);
        if (j.has("visible")) p.visible = j.get("visible").getAsBoolean();
        if (j.has("death")) p.death = j.get("death").getAsBoolean();
        if (j.has("at")) p.at = j.get("at").getAsLong();
        return p;
    }

    /** "server:host" or "world:Name" for where you are now, or null in the menus. */
    public static String worldKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) return "world:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        var s = mc.getCurrentServer();
        return "server:" + (s == null ? "?" : s.ip.toLowerCase(Locale.ROOT));
    }

    /** "minecraft:overworld" etc. (taken from the key's text, which every version prints the same way). */
    public static String dimension() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "minecraft:overworld";
        String s = mc.level.dimension().toString();
        int i = s.lastIndexOf(" / ");
        return i < 0 ? s : s.substring(i + 3).replace("]", "").trim();
    }

    public static String dimensionLabel(String dim) {
        if (dim == null) return "";
        return switch (dim) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> dim.substring(dim.indexOf(':') + 1);
        };
    }

    /** The waypoints of this world (every dimension). Changes go through {@link #save()}. */
    public static List<Point> list() {
        load();
        String key = worldKey();
        List<Point> out = new ArrayList<>();
        if (key == null || !worlds.has(key)) return out;
        for (JsonElement e : worlds.getAsJsonArray(key)) out.add(fromJson(e.getAsJsonObject()));
        return out;
    }

    public static void store(List<Point> points) {
        String key = worldKey();
        if (key == null) return;
        JsonArray a = new JsonArray();
        for (Point p : points) a.add(toJson(p));
        worlds.add(key, a);
        cache = null;
        save();
    }

    public static Point here(String name) {
        Minecraft mc = Minecraft.getInstance();
        int n = list().size();
        return new Point(name, (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()),
                dimension(), COLORS[n % COLORS.length]);
    }

    public static void add(Point p) {
        List<Point> l = list();
        l.add(p);
        store(l);
    }

    // ------------------------------------------------------------------ every tick
    public static void tick(Minecraft mc) {
        lastTickNanos = System.nanoTime();
        load();
        boolean dead = mc.player != null && (mc.player.isDeadOrDying() || mc.player.getHealth() <= 0);
        if (dead && !wasDead && ModuleManager.WAYPOINTS != null && ModuleManager.WAYPOINTS.isEnabled() && ModuleManager.WAYPOINTS.deathPoints.on()) {
            List<Point> l = list();
            l.removeIf(p -> p.death);
            Point d = here("Death");
            d.color = 0xFFFF5D5D;
            d.death = true;
            l.add(d);
            store(l);
        }
        wasDead = dead;
        long now = System.currentTimeMillis();
        if (SlimeNet.configured() && now - lastInbox > 30_000) {
            lastInbox = now;
            SlimeNet.post("/api/waypoints/inbox", new JsonObject()).thenAccept(el -> {
                if (el == null || !el.isJsonObject() || !el.getAsJsonObject().has("waypoints")) return;
                for (JsonElement e : el.getAsJsonObject().getAsJsonArray("waypoints")) {
                    JsonObject j = e.getAsJsonObject();
                    mc.execute(() -> received(j.get("from").getAsString(), j.getAsJsonObject("wp")));
                }
            });
        }
    }

    /** From the inbox: a friend shared a waypoint. */
    public static void received(String from, JsonObject wp) {
        load();
        Point p = fromJson(wp);
        String world = wp.has("server") && !wp.get("server").getAsString().isBlank() ? "server:" + wp.get("server").getAsString().toLowerCase(Locale.ROOT) : "";
        INCOMING.add(new Shared(from, world, p));
        save();
        McCompat.toast(2, "§b⚑ " + from + " shared a waypoint", p.name + " · " + p.x + " " + p.y + " " + p.z);
    }

    public static void accept(Shared s) {
        INCOMING.remove(s);
        add(s.point());
    }

    public static void dismiss(Shared s) {
        INCOMING.remove(s);
        save();
    }

    /** Sends a waypoint to a friend (their name) or to everyone in your party ("party"). */
    public static void share(Point p, String to, Consumer<String> done) {
        JsonObject wp = toJson(p);
        String key = worldKey();
        if (key != null && key.startsWith("server:")) wp.addProperty("server", key.substring(7));
        JsonObject b = new JsonObject();
        b.addProperty("to", to);
        b.add("wp", wp);
        Minecraft mc = Minecraft.getInstance();
        SlimeNet.post("/api/waypoints/share", b).whenComplete((el, err) -> mc.execute(() -> {
            if (err != null) {
                done.accept(SlimeNet.errorText(err));
                return;
            }
            int n = el != null && el.isJsonObject() && el.getAsJsonObject().has("sent") ? el.getAsJsonObject().getAsJsonArray("sent").size() : 0;
            done.accept(n == 0 ? "Nobody to send it to" : null);
        }));
    }

    // ------------------------------------------------------------------ drawing
    private static List<Point> cache;
    private static String cacheKey;

    /** The marks on the HUD (called after the HUD modules). */
    public static void renderHud(GuiGraphicsExtractor ctx) {
        Minecraft mc = Minecraft.getInstance();
        var mod = ModuleManager.WAYPOINTS;
        if (mod == null || !mod.isEnabled() || mc.player == null || mc.level == null) return;
        String key = worldKey() + "|" + dimension();
        if (cache == null || !key.equals(cacheKey)) {
            cacheKey = key;
            cache = new ArrayList<>();
            String dim = dimension();
            for (Point p : list()) if (p.visible && dim.equals(p.dim)) cache.add(p);
        }
        if (cache.isEmpty()) return;
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        // between the last tick's position and this one's
        float a = Math.min(1f, (System.nanoTime() - lastTickNanos) / 50_000_000f);
        double ex = mc.player.xo + (mc.player.getX() - mc.player.xo) * a;
        double ey = mc.player.yo + (mc.player.getY() - mc.player.yo) * a + mc.player.getEyeHeight();
        double ez = mc.player.zo + (mc.player.getZ() - mc.player.zo) * a;
        double yaw = Math.toRadians(mc.player.getYRot()), pitch = Math.toRadians(mc.player.getXRot());
        // from the camera, not the eyes: in third person (F5) it sits behind or in front of the player
        double pex = ex, pey = ey, pez = ez; // the distance shown is still from the player
        double[] cam = net.slimeclient.util.McCompat.camera();
        if (cam != null) {
            ex = cam[0]; ey = cam[1]; ez = cam[2];
            yaw = Math.toRadians(cam[3]); pitch = Math.toRadians(cam[4]);
        }
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double ux = -Math.sin(yaw) * Math.sin(pitch), uy = Math.cos(pitch), uz = Math.cos(yaw) * Math.sin(pitch);
        double tan = Math.tan(Math.toRadians(McCompat.fov()) / 2), aspect = sw / (double) sh;
        double max = mod.maxDistance.get();
        for (Point p : cache) {
            double dx = p.x + 0.5 - ex, dy = p.y + 0.5 - ey, dz = p.z + 0.5 - ez;
            double qx = p.x + 0.5 - pex, qy = p.y + 0.5 - pey, qz = p.z + 0.5 - pez;
            double dist = Math.sqrt(qx * qx + qy * qy + qz * qz);
            if (max > 0 && dist > max) continue;
            float[] s = project(dx, dy, dz, fx, fy, fz, rx, rz, ux, uy, uz, tan, aspect, sw, sh);
            if (s == null) continue;
            float near = (float) Math.max(0.55, Math.min(1, 24 / Math.max(1, dist) + 0.55));
            int col = p.color;
            if (mod.beams.on()) {
                float[] top = project(dx, dy + 90, dz, fx, fy, fz, rx, rz, ux, uy, uz, tan, aspect, sw, sh);
                float ty = top == null ? 0 : Math.max(0, top[1]);
                if (ty < s[1] - 6) {
                    Gfx.rect(ctx, s[0] - 2.5f, ty, 5, s[1] - 6 - ty, Gfx.alpha(col, 0.10f));
                    Gfx.rect(ctx, s[0] - 1f, ty, 2, s[1] - 6 - ty, Gfx.alpha(col, 0.38f));
                }
            }
            // the mark: a diamond, then the name and distance on a small plate
            float d = 5 * near;
            Gfx.glow(ctx, s[0] - d, s[1] - d, d * 2, d * 2, d, Gfx.alpha(col, 0.45f), 6);
            for (int i = 0; i < (int) Math.ceil(d); i++) {
                float w = (d - i) * 2;
                Gfx.rect(ctx, s[0] - w / 2, s[1] - i - 0.5f, w, 1, col);
                Gfx.rect(ctx, s[0] - w / 2, s[1] + i - 0.5f, w, 1, col);
            }
            boolean aim = Math.abs(s[0] - sw / 2f) < 40 && Math.abs(s[1] - sh / 2f) < 40;
            String label = p.name + (mod.distance.on() ? "  " + (dist < 1000 ? Math.round(dist) + "m" : String.format(Locale.ROOT, "%.1fkm", dist / 1000)) : "");
            float sc = (aim ? 0.85f : 0.7f) * near, lw = Gfx.width(label, sc) + 8;
            Gfx.round(ctx, s[0] - lw / 2, s[1] - d - 14 * sc - 4, lw, 12 * sc + 2, 3, aim ? 0xC0101512 : 0x90101512);
            Gfx.center(ctx, label, s[0], s[1] - d - 14 * sc - 1.5f, aim ? 0xFFFFFFFF : Gfx.mix(col, 0xFFFFFFFF, 0.55f), sc);
            if (aim) Gfx.center(ctx, p.x + " " + p.y + " " + p.z, s[0], s[1] + d + 3, 0xFFB0BAB3, 0.6f);
        }
    }

    private static float[] project(double dx, double dy, double dz, double fx, double fy, double fz, double rx, double rz,
                                   double ux, double uy, double uz, double tan, double aspect, int sw, int sh) {
        double cz = dx * fx + dy * fy + dz * fz;
        if (cz < 0.2) return null;
        double cx = dx * rx + dz * rz, cy = dx * ux + dy * uy + dz * uz;
        double nx = cx / cz / (tan * aspect), ny = cy / cz / tan;
        if (Math.abs(nx) > 1.3 || Math.abs(ny) > 1.3) return null;
        return new float[]{(float) (sw / 2.0 + nx * sw / 2.0), (float) (sh / 2.0 - ny * sh / 2.0)};
    }
}

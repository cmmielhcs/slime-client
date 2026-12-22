package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.games.GameSound;
import net.slimeclient.hideout.Hideout;
import net.slimeclient.hideout.HideoutLink;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.McCompat;
import net.slimeclient.world.Marks;
import net.slimeclient.world.Waypoints;
import net.slimeclient.world.WorldHost;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 2.43: Party Pings. Look at a place and press the key: everybody in your party who is on the same server (or in the same
 * friend's world) sees a mark there for a few seconds. Off on servers whose rules don't allow sharing places – the Slime
 * server keeps that list and drops pings there too.
 */
public final class PartyPings {
    private PartyPings() {}

    public static final String[] KINDS = {"go", "danger", "loot", "help"}, NAMES = {"Go here", "Danger", "Loot", "Help me"}, SIGNS = {"!", "X", "$", "+"};
    public static final int[] COLORS = {0xFF6BFF8A, 0xFFFF5A5A, 0xFFFFD04D, 0xFF6BC8FF};

    private record Ping(String from, double x, double y, double z, String dim, int kind, long at) {}

    private static final List<Ping> PINGS = new ArrayList<>();
    private static List<String> blocked = List.of();
    private static HideoutLink link;
    private static boolean open;
    private static long triedAt, sentAt;

    /** "server:<address>" or "friend:<host's uuid>"; null in a world nobody else can be in. */
    private static String world() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || Hideout.inside()) return null;
        if (mc.hasSingleplayerServer()) return WorldHost.hosting() ? "friend:" + mc.getUser().getProfileId().toString().replace("-", "") : null;
        String friend = FriendWorlds.host();
        if (friend != null) return "friend:" + friend.replace("-", "");
        var s = mc.getCurrentServer();
        if (s == null || s.ip == null) return null;
        String ip = s.ip.trim().toLowerCase(Locale.ROOT);
        return "server:" + (ip.endsWith(":25565") ? ip.substring(0, ip.length() - 6) : ip);
    }

    private static boolean forbidden(String w) {
        if (!w.startsWith("server:")) return false;
        String host = w.substring(7).split(":")[0];
        for (String b : blocked) if (host.equals(b) || host.endsWith("." + b)) return true;
        return false;
    }

    private static boolean on() {
        return ModuleManager.PARTY_PINGS != null && ModuleManager.PARTY_PINGS.isEnabled();
    }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean want = on() && Party.inParty && SlimeNet.configured() && mc.level != null && !Hideout.inside();
        if (!want && link != null) {
            link.close();
            link = null;
            open = false;
        } else if (want && link == null && now - triedAt > 15_000) {
            triedAt = now;
            HideoutLink[] me = new HideoutLink[1];
            me[0] = link = new HideoutLink("/ws/live", o -> mc.execute(() -> on(o)), why -> mc.execute(() -> {
                if (link == me[0]) {
                    link = null;
                    open = false;
                }
            }));
        }
        PINGS.removeIf(p -> now - p.at > life());
    }

    private static long life() {
        return ModuleManager.PARTY_PINGS == null ? 9000 : Math.round(ModuleManager.PARTY_PINGS.seconds.get() * 1000);
    }

    private static void on(JsonObject o) {
        String t = o.get("t").getAsString();
        if (t.equals("hello")) {
            open = true;
            List<String> b = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("pingBlocked")) b.add(e.getAsString());
            blocked = b;
        }
        if (!t.equals("ping") || !on()) return;
        if (!o.get("w").getAsString().equals(world())) return;
        int k = 0;
        for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(o.get("k").getAsString())) k = i;
        add(new Ping(o.get("from").getAsString(), o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(), o.get("d").getAsString(), k, System.currentTimeMillis()));
    }

    private static void add(Ping p) {
        PINGS.removeIf(q -> q.from.equals(p.from)); // one mark each, the newest
        PINGS.add(p);
        if (ModuleManager.PARTY_PINGS.sound.on()) GameSound.play(p.kind == 1 ? GameSound.S.CHECK : GameSound.S.INVITE, p.kind == 1 ? 0.8f : 1.2f, 0.7f);
    }

    /** Can you ping here? Null, or why not. */
    public static String refused() {
        if (!on()) return "Party Pings is off (Slime menu, Modules).";
        if (!Party.inParty) return "Party Pings need a party – invite friends in the Slime menu.";
        String w = world();
        if (w == null) return "Nobody of your party can be in this world.";
        if (forbidden(w)) return "Party Pings are off on this server – its rules don't allow them.";
        if (!open) return "Party Pings are connecting – try again in a moment.";
        return null;
    }

    public static void ping(int kind) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        String no = refused();
        if (no != null) {
            McCompat.toast(3, "§eParty Ping", no);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - sentAt < 450) return;
        Vec3 e = mc.player.getEyePosition(), to = e.add(mc.player.getLookAngle().scale(160));
        var hit = mc.level.clip(new ClipContext(e, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return; // the sky
        sentAt = now;
        Vec3 p = hit.getLocation();
        JsonObject o = new JsonObject();
        o.addProperty("t", "ping");
        o.addProperty("x", p.x);
        o.addProperty("y", p.y);
        o.addProperty("z", p.z);
        o.addProperty("d", Waypoints.dimension());
        o.addProperty("w", world());
        o.addProperty("k", KINDS[kind]);
        link.send(o);
        add(new Ping(McCompat.playerName(), p.x, p.y, p.z, Waypoints.dimension(), kind, now));
    }

    public static void renderHud(GuiGraphicsExtractor ctx) {
        if (PINGS.isEmpty() || Minecraft.getInstance().level == null) return;
        long now = System.currentTimeMillis();
        String dim = Waypoints.dimension();
        for (Ping p : PINGS) {
            if (!p.dim.equals(dim)) continue;
            long left = life() - (now - p.at);
            Marks.draw(ctx, p.x, p.y + 0.4, p.z, SIGNS[p.kind], p.from + (p.kind == 0 ? "" : ": " + NAMES[p.kind]), COLORS[p.kind], (now - p.at) / 1000f, Math.min(1, left / 600f), ModuleManager.PARTY_PINGS.size.f());
        }
    }
}

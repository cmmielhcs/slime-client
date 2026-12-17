package net.slimeclient.cosmetic;

import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;
import net.slimeclient.net.SlimeExtras;
import net.slimeclient.net.SlimeNet;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The badges next to a Slime player's name: Slime (everyone), Slime+ and the ones the owner gives (Beta, Bug Hunter,
 * Designer, Partner) and the owner's own. Each is a strip of 32x32 frames (textures/badge/&lt;id&gt;.png, made by tools/gen-badges.js);
 * "shine" badges stay on frame 0 and sweep through the others now and then, the rest loop.
 */
public final class Badges {
    public record Badge(String id, String name, ResourceLocation tex, int frames, int frameMs, boolean shine) {
        /** The frame to show now. */
        public int frame() {
            if (frames <= 1) return 0;
            if (shine) return BadgeShine.frame() * frames / BadgeShine.FRAMES;
            return (int) ((System.currentTimeMillis() / frameMs) % frames);
        }

        /** The frame's v range in the strip, {v0, v1}. */
        public float[] v() {
            int f = frame();
            return new float[] {f / (float) frames, (f + 1) / (float) frames};
        }
    }

    private static ResourceLocation tex(String file) {
        return ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/badge/" + file + ".png");
    }

    public static final Badge SLIME = new Badge("slime", "Slime", tex("slime"), 1, 1000, false);
    public static final Badge PLUS = new Badge("plus", "Slime+", tex("plus_shine"), 16, 50, true);
    public static final List<Badge> ALL = List.of(SLIME, PLUS,
            new Badge("beta", "Beta", tex("beta"), 16, 50, true),
            new Badge("bughunter", "Bug Hunter", tex("bughunter"), 24, 95, false),
            new Badge("designer", "Designer", tex("designer"), 32, 80, false),
            new Badge("partner", "Partner", tex("partner"), 48, 65, false),
            // the Battle Pass: Apex owners, and Apex level 100 of a season
            new Badge("apex", "Apex", tex("apex"), 48, 60, false),
            new Badge("apexmaster", "Apex Master", tex("apexmaster"), 48, 60, false),
            // collector badges (2.19): own every shop cosmetic of a rarity; the server takes them away when a new one comes out
            new Badge("collector_rare", "Rare Collector", tex("collector_rare"), 16, 50, true),
            new Badge("collector_epic", "Epic Collector", tex("collector_epic"), 24, 90, false),
            new Badge("collector_legendary", "Legendary Collector", tex("collector_legendary"), 32, 80, false),
            new Badge("collector_mythic", "Mythic Collector", tex("collector_mythic"), 48, 65, false),
            new Badge("collector_ultra", "ULTRA Collector", tex("collector_ultra"), 48, 55, false),
            // 2.21: had 100,000 Slimepoints at once - kept for good
            new Badge("millionaire", "Millionaire", tex("millionaire"), 48, 55, false),
            new Badge("points500k", "500K Club", tex("points500k"), 48, 55, false),
            new Badge("points1m", "Slime Tycoon", tex("points1m"), 64, 50, false),
            // 2.25: played 500 / 1,000 hours with Slime Client - kept for good
            new Badge("hours500", "500 Hours", tex("hours500"), 48, 60, false),
            new Badge("hours1000", "1000 Hours", tex("hours1000"), 64, 50, false),
            // 2.33: given and taken by the owner
            new Badge("moderator", "Moderator", tex("moderator"), 40, 60, false),
            // only the owner has it
            new Badge("owner", "Owner", tex("owner"), 64, 50, false));

    private Badges() {}

    public static Badge byId(String id) {
        for (Badge b : ALL) if (b.id.equals(id)) return b;
        return null;
    }

    /** The badge a player shows: their choice from the server, else Slime+ / Slime. */
    public static Badge of(UUID uuid, boolean plus) {
        Badge b = null;
        if (uuid != null) b = Cosmetics.isLocalPlayer(uuid) ? byId(SlimeExtras.badge) : byId(SlimeExtras.BADGE.get(uuid));
        return b != null ? b : plus ? PLUS : SLIME;
    }

    /** Your own badge. */
    public static Badge mine() {
        Badge b = byId(SlimeExtras.badge);
        return b != null ? b : SlimeNet.account.plus() ? PLUS : SLIME;
    }

    /** The player whose nametag is drawn right now (set by the nametag mixin just before it draws the badge). */
    public static UUID drawing;
    public static boolean drawingPlus;

    public static ResourceLocation texFor(boolean plus) {
        return of(drawing, plus).tex();
    }

    public static float[] vFor(boolean plus) {
        return of(drawing, plus).v();
    }

    private static List<Badge> owned() {
        List<Badge> out = new ArrayList<>();
        for (Badge b : ALL) if (SlimeExtras.badges.contains(b.id) || b == SLIME || (b == PLUS && SlimeNet.account.plus())) out.add(b);
        return out;
    }

    public static String[] ownedIds() {
        return owned().stream().map(Badge::id).toArray(String[]::new);
    }

    public static String[] ownedNames() {
        return owned().stream().map(Badge::name).toArray(String[]::new);
    }
}

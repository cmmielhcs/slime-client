package net.slimeclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * The eight bundles of the second anime page ("anime-cosmetics (1).html") as the page moves them: Abyss, Tide Valkyrie,
 * Storm Crown (series "Elemental Realm") and Twilight Blades, Star Rapier, Ice Falcon (with its Sky Bow version), Gold
 * Blossom Knight, Ice Rose Blade ("Sword Realm"). The models, recordings and styles come from the page's export
 * (tools/anime2); ApexFx calls in here for what is special about them: the back weapons' glow on a wing beat, the
 * diadem / crown / ribbon ticks, the nine auras (the page's NA.upd closures), the Blossom Fairy, the long coats and the
 * armour (its own slot).
 */
public final class Anime2Fx {
    private Anime2Fx() {}

    private static final float PI = (float) Math.PI, TAU = PI * 2;

    /** The page's bundle keys. */
    public static boolean is(String family) {
        if (family == null) return false;
        return switch (family) {
            case "abyss", "tide", "gale", "blade", "lightning", "sniper", "knight", "frost" -> true;
            default -> false;
        };
    }

    /** The bundle (page key) of one of their items, null for every other id. */
    static String bundle(String id) {
        return switch (id) {
            case "abysscrown", "abysswings", "abysscape", "abyssshield", "abyssarmor", "abyssdeath", "abyssaura" -> "abyss";
            case "tidediadem", "tidewings", "tidecape", "tideshield", "tidearmor", "tidedeath", "tideaura" -> "tide";
            case "galecrown", "galewings", "galecape", "galeshield", "galearmor", "galedeath", "galeaura" -> "gale";
            case "twilighthood", "twilightblades", "twilightcoat", "twilightarmor", "twilightdeath", "twilightaura", "twilightfairy" -> "blade";
            case "rapierdiadem", "rapierhip", "rapiercape", "rapierarmor", "rapierdeath", "rapieraura" -> "lightning";
            case "falconscarf", "falconrifle", "falconjacket", "falconarmor", "falcondeath", "falconaura" -> "sniper";
            case "goldknighttiara", "goldknightsword", "goldknightcape", "goldknightarmor", "goldknightdeath", "goldknightaura" -> "knight";
            case "icerosecollar", "icerosesword", "icerosecoat", "icerosearmor", "icerosedeath", "iceroseaura" -> "frost";
            // <drop239-armors>
            case "hypernovaarmor" -> "hypernovaarmor";
            case "koisamurai" -> "koisamurai";
            case "celestialarmor" -> "celestialarmor";
            case "chromearmor" -> "chromearmor";
            case "coralarmor" -> "coralarmor";
            case "marblearmor" -> "marblearmor";
            case "rangerarmor" -> "rangerarmor";
            case "melonarmor" -> "melonarmor";
            // </drop239-armors>
            default -> null;
        };
    }

    static String emoteBundle(String key) {
        return switch (key) {
            case "abyssstrike" -> "abyss";
            case "tiderise" -> "tide";
            case "galewhirl" -> "gale";
            case "twilightstorm" -> "blade";
            case "rapierflash" -> "lightning";
            case "falconshot" -> "sniper";
            // the Sky Bow version's own emote
            case "falconarrow" -> "sniper.himmel";
            case "goldknightstorm" -> "knight";
            case "icerosebloom" -> "frost";
            default -> null;
        };
    }

    static String deathBundle(String id) {
        return switch (id) {
            case "abyssdeath" -> "abyss";
            case "tidedeath" -> "tide";
            case "galedeath" -> "gale";
            case "twilightdeath" -> "blade";
            case "rapierdeath" -> "lightning";
            case "falcondeath" -> "sniper";
            case "goldknightdeath" -> "knight";
            case "icerosedeath" -> "frost";
            default -> null;
        };
    }

    /** Hood, scarf / ribbons, collar: the page hangs them on the body (its neck), they don't turn with the head. */
    static boolean neck(String family) {
        return "blade".equals(family) || "sniper".equals(family) || "frost".equals(family);
    }

    // ------------------------------------------------------------------ helpers
    static float sin(float a) {
        return (float) Math.sin(a);
    }

    static float cos(float a) {
        return (float) Math.cos(a);
    }

    static float frac(float a) {
        return a - (float) Math.floor(a);
    }

    static float clamp(float x) {
        return Math.max(0, Math.min(1, x));
    }

    static float rnd(Random r, float a, float b) {
        return a + (b - a) * r.nextFloat();
    }

    private static boolean bow(String bundle) {
        return bundle != null && bundle.endsWith(".himmel");
    }

    /** The style's colour {@code key} ("g1", "g2") as RGB, white if it has none. */
    static int col(String bundle, String key) {
        try {
            var o = com.google.gson.JsonParser.parseString(ApexData.get(ApexFx.data(bundle)).style).getAsJsonObject();
            if (o.has(key) && !o.get(key).isJsonNull()) return Integer.parseInt(o.get(key).getAsString().replace("#", "").substring(0, 6), 16);
        } catch (Exception ignored) {
        }
        return 0xFFFFFF;
    }

    private static boolean styleBool(String bundle, String key) {
        try {
            var o = com.google.gson.JsonParser.parseString(ApexData.get(ApexFx.data(bundle)).style).getAsJsonObject();
            return o.has(key) && o.get(key).getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ back weapons (the "wings" slot)
    /** The back item's tick (bladeBack / rapierHip / rifleBack / bowBack / knightBack / roseBack): {@code b} the wing-beat boost. */
    static void wingsTick(ApexFx.Inst in, String bundle, float t, float b) {
        switch (ApexFx.family(bundle)) {
            case "blade", "knight", "frost" -> {
                for (int i = 0; ; i++) {
                    int g = in.tag("glow." + i);
                    if (g < 0) break;
                    in.size(g, 1 + b * .6f, 1, 1 + b * .6f);
                }
            }
            case "lightning" -> {
                in.rot(in.tag("hip"), -2.45f, 0, .04f * sin(t * 1.4f));
                in.size(in.tag("hipglow"), 1 + b, 1, 1 + b);
            }
            case "sniper" -> {
                float s = 1 + b * .8f;
                if (bow(bundle)) in.size(in.tag("glow.0"), s, s, s);
                else in.size(in.tag("rifleglow"), s, s, s);
            }
            default -> {}
        }
    }

    /** Sparks off the blades on a wing beat (blades, knight), snow off the ice rose sword all the time. */
    static void wingsFx(ApexFx.Rig r, ApexFx.Inst in, String bundle, float dt, float b) {
        String fa = ApexFx.family(bundle);
        int g1 = col(bundle, "g1");
        Random q = r.rnd;
        float per = Math.min(1, dt * 60);
        if ("blade".equals(fa) || "knight".equals(fa)) {
            if (b <= .2f || q.nextFloat() >= b * ("knight".equals(fa) ? .6f : .5f) * per) return;
            int n = 0;
            while (in.tag("glow." + n) >= 0) n++;
            if (n == 0) return;
            int g = in.tag("glow." + q.nextInt(n));
            Vector3f p = in.point(g, 0, rnd(q, 2, "knight".equals(fa) ? 20 : 18), 0), w = r.fromRoot(p.x, p.y, p.z);
            int c = "knight".equals(fa) && q.nextBoolean() ? 0xFFFFFF : g1;
            r.parts.use(bundle).spawn(w.x, w.y, w.z, 0, rnd(q, 1, 3), 0, "knight".equals(fa) ? rnd(q, .8f, 1.4f) : rnd(q, .6f, 1.2f),
                    "knight".equals(fa) ? rnd(q, .5f, .8f) : rnd(q, .4f, .7f), "knight".equals(fa) ? -.6f : -1, "knight".equals(fa) ? 2 : .5f, ApexFx.hdr(c, 1.8f), Float.NaN);
        } else if ("frost".equals(fa)) {
            if (q.nextFloat() >= (.08f + b * .5f) * per) return;
            int g = in.tag("glow.0");
            if (g < 0) return;
            Vector3f p = in.point(g, 0, rnd(q, 2, 18), 0), w = r.fromRoot(p.x, p.y, p.z);
            r.parts.use(bundle).spawn(w.x, w.y, w.z, 0, rnd(q, -1, 1), 0, rnd(q, .8f, 1.4f), rnd(q, .35f, .6f), 1, 1.5f,
                    ApexFx.hdr(q.nextBoolean() ? g1 : 0xFFFFFF, 1.8f), r.ground());
        }
    }

    // ------------------------------------------------------------------ head / neck
    static void bandanaTick(ApexFx.Inst in, String bundle, float t, boolean moving) {
        switch (ApexFx.family(bundle)) {
            case "abyss" -> {
                // abyssCrown: the gem breathes
                float s = 1 + .04f * sin(t * 4);
                in.size(in.tag("gem"), s, s, s);
            }
            case "tide" -> {
                // tideCirclet: the little wings sway
                for (int i = 0; i < 2; i++) in.rot(in.tag("dwing." + i), 0, (i == 1 ? -1 : 1) * .06f * sin(t * 2.2f), 0);
            }
            case "sniper" -> {
                // skyRibbons: two long ribbons from the shoulders, waving down their segments
                float mv = moving ? 1 : 0;
                for (int ci = 0; ci < 2; ci++) {
                    for (int k = 0; ; k++) {
                        int sg = in.tag("chain." + ci + "." + k);
                        if (sg < 0) break;
                        in.rot(sg, (k > 0 ? .16f : .9f + .5f * mv) + .12f * sin(t * 2.6f - k * .55f + ci),
                                0, (ci == 1 ? 1 : -1) * (k > 0 ? .05f : .25f) + .06f * sin(t * 1.9f - k * .5f + ci * 2));
                    }
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ capes and coats
    /** True if the page's cape is longer / shorter than Minecraft's or cut out (split coat, torn hem): ApexFx draws it. */
    public static boolean ownCoat(String bundle) {
        if (bundle == null || !is(ApexFx.family(bundle)) || ApexData.get(ApexFx.data(bundle)) == null) return false;
        return Math.abs(len(bundle) - 1) > .01f || alpha(bundle);
    }

    /** The cape's length (the page's nCapeMesh len: 1 = Minecraft's 16 px). */
    public static float len(String bundle) {
        return ApexFx.styleNum(bundle, "capeLen", 1);
    }

    /** The cape is cut out (alpha): split coats, torn hems. */
    public static boolean alpha(String bundle) {
        return styleBool(bundle, "capeAlpha");
    }

    /** The cape's trims (collar, clasps) on the body: {@code ax} / {@code az} the cape's swing as Minecraft's cape has it. */
    static void cape(ApexOut out, String bundle, Matrix4f base, float ax, float az) {
        ApexFx.Inst in = ApexFx.inst(bundle, "cape");
        if (in == null) return;
        in.rot(0, ax, 0, -az);
        in.solve(new Matrix4f()).emit(out, base, -1);
    }

    // ------------------------------------------------------------------ armour (its own slot)
    /** One body part's armour ("head", "body", "armR", "armL", "legR", "legL") through {@code base} (page part frame → part). */
    public static void armor(ApexOut out, String bundle, String part, Matrix4f base) {
        ApexFx.Inst in = ApexFx.inst(bundle, "armor." + part);
        if (in == null) return;
        in.solve(new Matrix4f()).emit(out, base, -1);
    }

    /** The page's part frame (pivots: head 0,24 / body 0,18 / arms ±6,22 / legs ±2,12) → Minecraft's part (1/16 block, y down). */
    public static Matrix4f partBase(String part) {
        float dx = switch (part) {
            case "armR" -> -1;
            case "armL" -> 1;
            case "legR" -> -.1f;
            case "legL" -> .1f;
            default -> 0;
        };
        Matrix4f m = new Matrix4f().translate(dx / 16f, 0, 0);
        // the body: the page's body bone sits at y 18 (hips), Minecraft's at the neck (page y 24)
        if ("body".equals(part)) m.translate(0, 6 / 16f, 0);
        return m.scale(1 / 16f, -1 / 16f, -1 / 16f);
    }

    public static final String[] PARTS = {"head", "body", "armR", "armL", "legR", "legL"};

    // ------------------------------------------------------------------ auras (the page's NA.upd closures)
    private static void discs(ApexFx.Inst in, float t) {
        for (int i = 0; ; i++) {
            int d = in.tag("disc." + i);
            if (d < 0) break;
            float sz = in.ud(d, "sz", 20), op = in.ud(d, "op", .6f), spd = in.ud(d, "spd", .3f);
            in.rot(d, -PI / 2, 0, t * spd);
            in.op[d] = op * (.8f + .2f * sin(t * 2.3f + sz));
        }
    }

    private static void ringsUp(ApexFx.Inst in, float t) {
        for (int i = 0; ; i++) {
            int m = in.tag("ringh." + i);
            if (m < 0) break;
            float q = frac(t * in.ud(m, "spd", 1) * .25f), s = 1 - .25f * q;
            in.pos[m * 3 + 1] = ApexFx.lerp(in.ud(m, "h0", 0), in.ud(m, "h1", 24), q);
            in.op[m] = .85f * sin(q * PI);
            in.size(m, s, s, s);
        }
    }

    static void aura(ApexOut out, ApexFx.Rig r, Matrix4f base, float t, float dt) {
        String bundle = r.aura;
        ApexFx.Inst in = ApexFx.inst(bundle, "aura");
        if (in == null) return;
        discs(in, t);
        ringsUp(in, t);
        switch (ApexFx.family(bundle)) {
            case "abyss" -> {
                // eight flames around you, flickering
                for (int i = 0; ; i++) {
                    int f = in.tag("p." + i);
                    if (f < 0) break;
                    in.scl[f * 3 + 1] = Math.max(.2f, .7f + .4f * sin(t * 11 + i * 1.9f));
                }
            }
            case "tide" -> {
                // three water rings rising one after another, bubbles spiralling up
                for (int i = 0; i < 3; i++) {
                    int m = in.tag("ringh." + i);
                    if (m < 0) continue;
                    float q = frac(t * .25f + i / 3f), s = 1 - .3f * q;
                    in.pos[m * 3 + 1] = q * 30;
                    in.op[m] = .8f * sin(q * PI);
                    in.size(m, s, s, s);
                }
                for (int i = 0; ; i++) {
                    int b = in.tag("p." + i);
                    if (b < 0) break;
                    float q = frac(t * .2f + in.ud(b, "o", 0)), a = in.ud(b, "a", 0) + t * .6f, s = .6f + q;
                    in.at(b, cos(a) * 9, q * 28, sin(a) * 9);
                    in.size(b, s, s, s);
                    in.op[b] = .5f * sin(q * PI);
                }
            }
            case "gale" -> {
                // three rings of leaves turning at their heights, three wind arcs whirling
                float[][] rings = {{5, 2}, {15, -1.4f}, {25, 2.6f}};
                for (int j = 0; j < 3; j++) {
                    int g = in.tag("p." + j);
                    in.rot(g, 0, t * rings[j][1], 0);
                    if (g >= 0) in.pos[g * 3 + 1] = rings[j][0] + sin(t * 1.2f + j) * 1.2f;
                }
                for (int k = 0; k < 3; k++) {
                    int m = in.tag("p." + (3 + k));
                    in.rot(m, PI / 2, 0, t * (2 + k) + k * 2);
                    if (m >= 0) in.pos[m * 3 + 1] = 4 + k * 9 + sin(t + k) * 2;
                }
            }
            case "blade" -> {
                // six glowing blade shards circling
                for (int i = 0; ; i++) {
                    int m = in.tag("p." + i);
                    if (m < 0) break;
                    float a = t * .9f + i / 6f * TAU;
                    in.at(m, cos(a) * 10, 10 + sin(t * 1.6f + i) * 3, sin(a) * 10);
                    in.rot(m, 0, -a, .4f * sin(t + i));
                }
            }
            case "lightning" -> {
                // star shards rising in a slow spiral
                for (int i = 0; ; i++) {
                    int m = in.tag("p." + i);
                    if (m < 0) break;
                    float q = frac(t * .3f + in.ud(m, "o", 0)), a = in.ud(m, "a", 0) + t * .3f;
                    in.at(m, cos(a) * 10, q * 30, sin(a) * 10);
                    in.op[m] = .8f * sin(q * PI);
                    in.rot(m, 0, t * 3, 0);
                }
            }
            case "sniper" -> {
                if (bow(bundle)) {
                    // six arrows circling at their heights, pointing the way they fly
                    for (int i = 0; ; i++) {
                        int m = in.tag("p." + i);
                        if (m < 0) break;
                        float a = t * .8f + i / 6f * TAU;
                        in.at(m, cos(a) * 11, 8 + i * 3 + sin(t * 1.4f + i) * 1.5f, sin(a) * 11);
                        in.rot(m, 0, -a + PI, 0);
                    }
                } else {
                    // the crosshair circling you, always looking at you
                    int ch = in.tag("p.0");
                    if (ch >= 0) {
                        float a = t * .7f, s = 1 + .15f * sin(t * 5);
                        in.at(ch, cos(a) * 12, 14 + sin(t * 1.3f) * 4, sin(a) * 12);
                        in.rot(ch, 0, (float) Math.atan2(-cos(a), -sin(a)), 0);
                        in.size(ch, s, s, s);
                    }
                }
            }
            case "knight" -> {
                // golden petals swirling up
                for (int i = 0; ; i++) {
                    int m = in.tag("p." + i);
                    if (m < 0) break;
                    float ua = in.ud(m, "a", 0), q = frac(t * .25f + in.ud(m, "o", 0)), a = ua + t * .9f, rr = in.ud(m, "r", 10);
                    in.at(m, cos(a) * rr, 2 + q * 26, sin(a) * rr);
                    in.rot(m, t * 2 + ua, t * 3, ua);
                    in.op[m] = .85f * sin(q * PI);
                }
            }
            case "frost" -> {
                // ice crystals circling the other way, turning
                for (int i = 0; ; i++) {
                    int m = in.tag("p." + i);
                    if (m < 0) break;
                    float a = in.ud(m, "a", 0) - t * .6f;
                    in.at(m, cos(a) * 11, 6 + i * 2.4f + sin(t * 1.5f + i) * 1.4f, sin(a) * 11);
                    in.rot(m, 0, t * 2, 0);
                }
            }
            default -> {}
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        int dot = ApexFx.texId("a2_dot");
        ApexFx.auraBits(out, base, r.fx, r.fy, r.fz, t, bundle, dot >= 0 ? dot : ApexFx.texId("dot"));
    }

    // ------------------------------------------------------------------ the Blossom Fairy (fairyPetUpd)
    static ApexFx.Inst fairy(ApexFx.Rig r, ApexFx.Inst in, float dt, float t) {
        ApexFx.Pet pe = r.petState;
        Random q = r.rnd;
        // the trick (the page's P): loopings around you every 8–14 s
        if (!pe.init) {
            pe.pos.set(r.fromRoot(0, 0, 0)).add(r.dirFromRoot(0, 0, -7)).add(r.dirFromRoot(9, 0, 0));
            pe.pos.y = r.fy + 24;
            pe.center.set(0, 0, 0);
            pe.yaw = r.yaw;
            pe.init = true;
            pe.mode = "walk";
            pe.nextEat = t + rnd(q, 5, 9);
        }
        if (pe.nextEat > t + 60) pe.nextEat = t + rnd(q, 5, 9);
        if (!"trick".equals(pe.mode) && t > pe.nextEat) {
            pe.mode = "trick";
            pe.timer = 2.0f;
        }
        boolean trick = "trick".equals(pe.mode);
        Vector3f target;
        float spin = 0, flip = 0;
        r.parts.use(r.pet);
        if (trick) {
            pe.timer -= dt;
            float k = clamp(1 - pe.timer / 2.0f), a = r.yaw + k * TAU * 1.5f;
            target = new Vector3f(r.fx + sin(a) * 11, r.fy + 22 + sin(k * PI) * 12, r.fz + cos(a) * 11);
            spin = k * TAU * 2;
            flip = sin(k * PI) * TAU;
            if (q.nextFloat() < dt * 60) sparks(r, pe.pos, 1, q.nextBoolean() ? 0xBFE6FF : 0xFFFFFF, 3, -.5f, .8f, 1.6f, .3f, .6f);
            if (pe.timer < 0) {
                pe.mode = "walk";
                pe.nextEat = t + rnd(q, 8, 14);
                sparks(r, pe.pos, 24, 0xBFE6FF, 9, -.5f, .5f, 1.2f, .3f, .7f);
            }
        } else {
            target = r.fromRoot(0, 0, 0).add(r.dirFromRoot(0, 0, -7)).add(r.dirFromRoot(9 + 1.5f * sin(t * .7f), 0, 0));
            target.y = r.fy + 24 + 1.6f * sin(t * 2.1f);
        }
        // a spring towards the target (pe.center is the velocity)
        Vector3f vel = pe.center;
        vel.add(new Vector3f(target).sub(pe.pos).mul(dt * (trick ? 28 : 9)));
        vel.mul((float) Math.exp(-dt * (trick ? 6 : 3.6f)));
        pe.pos.add(new Vector3f(vel).mul(dt));
        float hv = (float) Math.hypot(vel.x, vel.z);
        float look = hv > 3 ? (float) Math.atan2(vel.x, vel.z) : (float) Math.atan2(r.fx - pe.pos.x, r.fz - pe.pos.z);
        pe.yaw += ApexFx.wrap(look - pe.yaw) * (1 - (float) Math.exp(-dt * 5));
        in.at(0, pe.pos.x, pe.pos.y, pe.pos.z);
        in.rot(0, 0, pe.yaw + spin, 0);
        in.rot(in.tag("body"), Math.min(.45f, Math.max(0, hv * .03f)) + flip, 0, sin(t * 1.7f) * .08f);
        float fl = sin(t * (trick ? 44 : 30));
        for (int i = 0; i < 4; i++) {
            int w = in.tag("wings." + i);
            in.rot(w, .15f, in.ud(w, "s", i < 2 ? 1 : -1) * (.55f + .45f * fl), 0);
        }
        for (int i = 0; i < 2; i++) in.rot(in.tag("arms." + i), -.2f + .15f * sin(t * 2 + i), 0, (i == 1 ? 1 : -1) * (.35f + .15f * sin(t * 2.6f + i)));
        in.rot(in.tag("head"), -.08f + .06f * sin(t * 1.3f), sin(t * .9f) * .3f, 0);
        in.rot(in.tag("hairB"), .15f + .06f * sin(t * 3), 0, 0);
        in.solve(new Matrix4f());
        // glitter falling off her
        if (q.nextFloat() < dt * 9) {
            Vector3f b = in.point(0, rnd(q, -1.5f, 1.5f), rnd(q, 3, 6), -1);
            r.parts.spawn(b.x, b.y, b.z, 0, rnd(q, -1.5f, .5f), 0, rnd(q, .8f, 1.6f), rnd(q, .25f, .45f), .6f, .6f,
                    ApexFx.hdr(q.nextFloat() < .6f ? 0xCFEAFF : 0xFFFFFF, 1.9f), Float.NaN);
        }
        return in;
    }

    /** The page's sparks(): {@code n} bits flying out of a point. */
    private static void sparks(ApexFx.Rig r, Vector3f p, int n, int col, float spd, float grav, float l0, float l1, float s0, float s1) {
        Random q = r.rnd;
        for (int i = 0; i < n; i++) {
            Vector3f d = new Vector3f(q.nextFloat() - .5f, q.nextFloat() - .5f, q.nextFloat() - .5f);
            if (d.lengthSquared() < 1e-6f) d.set(0, 1, 0);
            d.normalize().mul(spd * rnd(q, .3f, 1));
            r.parts.spawn(p.x, p.y, p.z, d.x, d.y, d.z, rnd(q, l0, l1), rnd(q, s0, s1), grav, .4f, 1.2f, ApexFx.hdr(col, 1.8f), Float.NaN);
        }
    }
}

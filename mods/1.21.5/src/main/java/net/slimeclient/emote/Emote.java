package net.slimeclient.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.slimeclient.emote.EmoteSound.Sfx;
import net.slimeclient.emote.EmoteSound.Track;

/**
 * The emotes and how they move. {@link #pose} bends the limbs, {@link #body} moves the whole player. Both only change
 * how the player is drawn: where they really stand stays the same, so this is nothing a server could mind.
 * Angles are the model's: arms point down at 0, up at -PI, and a right arm goes outwards with a positive zRot.
 */
public enum Emote {
    TWERK("twerk", "Twerk", 0, null),
    SPIDER("spider", "Spider Hang", 0, Track.HERO, new Cue(0.2f, Sfx.THWIP), new Cue(0.5f, Sfx.ZIP)),
    FLOSS("floss", "Floss", 0, Track.FUNK),
    DAB("dab", "Dab", 2.4f, null, new Cue(0.05f, Sfx.POP)),
    ROBOT("robot", "Robot", 0, Track.CHIP),
    DISCO("disco", "Disco", 0, Track.DISCO),
    HEADSPIN("headspin", "Headspin", 0, Track.BOOMBAP, new Cue(0.1f, Sfx.WHOOSH)),
    BACKFLIP("backflip", "Backflip", 1.7f, null, new Cue(0.22f, Sfx.WHOOSH), new Cue(1.24f, Sfx.THUD)),
    GUITAR("guitar", "Air Guitar", 0, Track.ROCK),
    LEVITATE("levitate", "Levitate", 0, Track.PAD, new Cue(0, Sfx.RISE)),
    WAVE("wave", "Wave", 2.4f, null),
    TPOSE("tpose", "T-Pose", 0, null),
    CHILL("chill", "Chill", 0, Track.CHILL),
    // Apex Pass (2.18): only from the Apex track of the Battle Pass, never for sale
    // Apex Pass: played back from the preview page's recording (cosmetic/ApexFx), as long as the page runs them
    BLOSSOM_SWING("blossomswing", "Blossom Swing", 13.1f, Track.PAD),
    ARM_REPAIR("armrepair", "Arm Maintenance", 10.2f, null, new Cue(0.9f, Sfx.ZIP), new Cue(7.1f, Sfx.ZIP)),
    ACID_DRINK("aciddrink", "Acid Gulp", 7.6f, null, new Cue(0.6f, Sfx.POP), new Cue(5.7f, Sfx.WHOOSH)),
    DEMON_FORM("demonform", "Demon Form", 9.2f, null, new Cue(1.2f, Sfx.RISE), new Cue(2.6f, Sfx.WHOOSH)),
    // 2.18.2: funny emotes (FunFx draws their props); sold in the shop like the others since 2.19
    BIG_HEAD("bighead", "Big Head", 6.2f, null, new Cue(0.25f, Sfx.RISE), new Cue(4.8f, Sfx.POP)),
    CHAIR("chair", "Chair", 0, null, new Cue(0.12f, Sfx.POP)),
    PANCAKE("pancake", "Pancake", 3.7f, null, new Cue(0.05f, Sfx.WHOOSH), new Cue(2.4f, Sfx.POP)),
    NOODLE("noodle", "Noodle Arms", 0, Track.FUNK),
    HEAD_POP("headpop", "Head Pop", 3.4f, null, new Cue(0.15f, Sfx.POP), new Cue(1.6f, Sfx.POP)),
    HELICOPTER("helicopter", "Helicopter", 5.6f, null, new Cue(0.3f, Sfx.WHOOSH), new Cue(1.3f, Sfx.RISE), new Cue(4.4f, Sfx.WHOOSH)),
    // Shinigami bundle (Mythic, Item Shop): played back from the page's recording like the Apex emotes
    NOTEBOOK("shinigaminote", "Write a Name", 8.2f, null),
    // Time Control / Miku Bakano bundles (Mythic, Item Shop): the anime page's recordings
    // Time Queen: the weapons come out of the shadow (0.3 s), the pistol shot (3.0 s), the musket twirl and its shot (5.2 s)
    KURUMI_QUEEN("kurumiqueen", "Time Queen", 8.2f, null, new Cue(0.3f, Sfx.WHOOSH), new Cue(3.0f, Sfx.GUNSHOT), new Cue(3.6f, Sfx.WHOOSH), new Cue(5.2f, Sfx.MUSKET)),
    // the throne rises once, then she stays seated on it, hovering, until you move (0 = endless, ApexFx.loopT)
    KURUMI_THRONE("kurumithrone", "Throne of the Frost Queen", 0, null, new Cue(0.4f, Sfx.RISE)),
    KURUMI_PISTOL("kurumipistol", "Pistol Duel", 4.6f, null, new Cue(0.2f, Sfx.WHOOSH)),
    KURUMI_BLADE("kurumiblade", "Blade Duel", 4.6f, null, new Cue(0.2f, Sfx.WHOOSH)),
    BAKANO_LOVE("bakanolove", "I love you", 6.4f, null, new Cue(0.3f, Sfx.POP)),
    // Holiday bundles (Limited, only in the shop while their holiday runs): the holiday page's recordings
    // Prost!: the mug pops up (0.4 s), raise and clink, drink, wipe, cheer
    OKTO_PROST("oktoprost", "Prost!", 6.8f, null, new Cue(0.4f, Sfx.POP), new Cue(0.95f, Sfx.CLINK), new Cue(2.3f, Sfx.GULP), new Cue(4.45f, Sfx.OOMPAH)),
    // Light the Fireworks: the sparkler (0.9 s), the fuse (1.4 s), the rocket takes off (2.85 s), bursts with "2027"
    // (4.0 s) and two more (4.6 s, 5.1 s), the cheer (4.35 s)
    NY_FIREWORK("nyfirework", "Light the Fireworks", 7.4f, null, new Cue(0.9f, Sfx.SPARKLER), new Cue(1.4f, Sfx.FUSE), new Cue(2.85f, Sfx.LAUNCH),
            new Cue(4.0f, Sfx.FIREWORK), new Cue(4.35f, Sfx.PARTY_HORN), new Cue(4.6f, Sfx.FIREWORK_SMALL), new Cue(5.1f, Sfx.FIREWORK_SMALL)),
    // the second anime page: Elemental Realm (abyss, tide, gale) and Sword Realm (the five blades)
    ABYSS_STRIKE("abyssstrike", "Abyss Strike", 6.4f, null, new Cue(0.4f, Sfx.RISE), new Cue(3.2f, Sfx.WHOOSH)),
    TIDE_RISE("tiderise", "Rising Tide", 6.6f, null, new Cue(0.4f, Sfx.RISE), new Cue(3.0f, Sfx.WHOOSH)),
    GALE_WHIRL("galewhirl", "Storm Whirl", 6.2f, null, new Cue(0.3f, Sfx.WHOOSH), new Cue(2.4f, Sfx.WHOOSH)),
    TWILIGHT_STORM("twilightstorm", "Twin Blade Storm", 6.6f, null, new Cue(0.5f, Sfx.WHOOSH), new Cue(2.0f, Sfx.WHOOSH), new Cue(3.4f, Sfx.WHOOSH)),
    RAPIER_FLASH("rapierflash", "Star Flash", 6.2f, null, new Cue(0.6f, Sfx.WHOOSH), new Cue(2.6f, Sfx.ZIP)),
    FALCON_SHOT("falconshot", "Precision Shot", 6.6f, null, new Cue(0.5f, Sfx.ZIP), new Cue(3.0f, Sfx.GUNSHOT)),
    FALCON_ARROW("falconarrow", "Sky Arrow", 6.6f, null, new Cue(0.5f, Sfx.ZIP), new Cue(3.0f, Sfx.THWIP)),
    GOLDKNIGHT_STORM("goldknightstorm", "Blossom Storm", 6.4f, null, new Cue(0.5f, Sfx.WHOOSH), new Cue(2.8f, Sfx.RISE)),
    ICEROSE_BLOOM("icerosebloom", "Ice Rose Bloom", 6.6f, null, new Cue(0.5f, Sfx.WHOOSH), new Cue(3.0f, Sfx.SPARKLER));

    /** What an emote costs in Slimepoints. The server has the same price in its catalog and decides. */
    public static final int PRICE = 750, MYTHIC_PRICE = 2500;

    /** Played back from a preview page's recording (cosmetic/ApexFx): the Apex Pass emotes and the Shinigami one. */
    public boolean apex() {
        return ordinal() >= BLOSSOM_SWING.ordinal() && ordinal() <= DEMON_FORM.ordinal() || ordinal() >= NOTEBOOK.ordinal();
    }

    /** Only from the Apex Pass, never for sale. */
    public boolean pass() {
        return ordinal() >= BLOSSOM_SWING.ordinal() && ordinal() <= DEMON_FORM.ordinal();
    }

    /** One of the funny emotes (2.18.2), sold in the shop since 2.19. */
    public boolean fun() {
        return ordinal() >= BIG_HEAD.ordinal() && ordinal() <= HELICOPTER.ordinal();
    }

    /** Its price in the shop (Slimepoints). */
    public int price() {
        return ordinal() >= NOTEBOOK.ordinal() ? MYTHIC_PRICE : PRICE;
    }

    public boolean owned() {
        if (pass()) return net.slimeclient.net.SlimeNet.owns("emote", key, "mythic", null);
        if (ordinal() >= NOTEBOOK.ordinal()) return net.slimeclient.net.SlimeNet.owns("emote", key, "mythic", MYTHIC_PRICE);
        return net.slimeclient.net.SlimeNet.owns("emote", key, "common", PRICE);
    }

    /** A sound at a moment of the emote. */
    public record Cue(float at, Sfx sfx) {}

    private static final float PI = (float) Math.PI, HALF = PI / 2;
    /** Hips and the middle of the body above the feet, in blocks. */
    private static final float HIP = 0.7f, MIDDLE = 0.9f;
    /** One swing there and back takes two beats of the music. */
    private static final float FLOSS_HZ = 128 / 60f / 2;

    public final String key, title;
    /** Seconds it lasts; 0 goes on until you move. */
    public final float seconds;
    public final Track track;
    public final Cue[] cues;

    Emote(String key, String title, float seconds, Track track, Cue... cues) {
        this.key = key;
        this.title = title;
        this.seconds = seconds;
        this.track = track;
        this.cues = cues;
    }

    public static Emote byKey(String key) {
        for (Emote e : values()) if (e.key.equals(key)) return e;
        return null;
    }

    private static float wave(float hz, float t) {
        return (float) Math.sin(2 * Math.PI * hz * t);
    }

    private static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    private static void set(ModelPart p, float x, float y, float z, float k) {
        p.xRot += (x - p.xRot) * k;
        p.yRot += (y - p.yRot) * k;
        p.zRot += (z - p.zRot) * k;
    }

    /** Turns the whole player around a height above the feet. */
    private static void around(PoseStack m, float height, Axis axis, float radians) {
        m.translate(0f, height, 0f);
        m.mulPose(axis.rotation(radians));
        m.translate(0f, -height, 0f);
    }

    /** How far the spider has flipped over and gone up: 0 standing, 1 hanging. */
    public static float hang(float t) {
        return ease((t - 0.5f) / 0.6f);
    }

    /** Player model pixels in blocks. */
    private static final float PX = 0.9375f / 16, LEG = 12 * PX, ARM = 10 * PX;

    private static float[] forward(float[] v, float yaw, float roll, float lean) {
        float c = (float) Math.cos(lean), s = (float) Math.sin(lean), y = v[1] * c - v[2] * s, z = v[1] * s + v[2] * c;
        c = (float) Math.cos(roll);
        s = (float) Math.sin(roll);
        float x = v[0] * c - y * s;
        y = v[0] * s + y * c;
        c = (float) Math.cos(yaw);
        s = (float) Math.sin(yaw);
        return new float[]{x * c + z * s, y, z * c - x * s};
    }

    private static float[] backward(float[] v, float yaw, float roll, float lean) {
        float c = (float) Math.cos(-yaw), s = (float) Math.sin(-yaw), x = v[0] * c + v[2] * s, z = v[2] * c - v[0] * s;
        c = (float) Math.cos(-roll);
        s = (float) Math.sin(-roll);
        float y = x * s + v[1] * c;
        x = x * c - v[1] * s;
        c = (float) Math.cos(-lean);
        s = (float) Math.sin(-lean);
        return new float[]{x, y * c - z * s, y * s + z * c};
    }

    /** Where the hips go, in blocks, and how the body turns around them. Legs and arms are then fitted to it. */
    private record Hips(float x, float y, float yaw, float roll, float lean) {
        void apply(PoseStack m, float k) {
            m.translate(x * k, y * k, 0f);
            around(m, HIP, Axis.YP, yaw * k);
            around(m, HIP, Axis.ZP, roll * k);
            around(m, HIP, Axis.XP, lean * k);
        }

        /** A point of the upright body, {@code side} to the right and {@code up} above the feet, as it is now. */
        float[] at(float side, float up) {
            float[] p = forward(new float[]{side, up - HIP, 0}, yaw, roll, lean);
            return new float[]{p[0] + x, p[1] + HIP + y, p[2]};
        }
    }

    /** Points a limb along model axes: x to the left, y down, z back. */
    private static float reach(ModelPart p, float x, float y, float z, float k) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        set(p, (float) Math.asin(z / length), 0, (float) Math.atan2(-x, y), k);
        return length;
    }

    /** A limb from one point of the world to another; it is drawn longer or shorter to get there. */
    private static void aim(ModelPart p, float[] from, float[] to, Hips h, float limb, float k) {
        float[] d = backward(new float[]{to[0] - from[0], to[1] - from[1], to[2] - from[2]}, h.yaw, h.roll, h.lean);
        p.yScale = 1 + (reach(p, -d[0], -d[1], d[2], k) / limb - 1) * k;
    }

    /** A leg down to a foot that stays where it stands; {@code side} is 1 for the right one. Gives the knee. */
    private static float[] plant(ModelPart leg, float side, Hips h, float foot, float ahead, float k) {
        float[] hip = h.at(side * 1.9f * PX, HIP), sole = {side * foot, 0.02f, -ahead};
        aim(leg, hip, sole, h, LEG, k);
        return new float[]{(hip[0] + sole[0]) / 2, (hip[1] + sole[1]) / 2, (hip[2] + sole[2]) / 2};
    }

    /** Low on bent legs and leaning forward, the hips rolling from side to side and dropping at each end. */
    private static Hips twerk(float t) {
        float side = wave(1.5f, t), bounce = wave(3f, t + 1 / 12f);
        return new Hips(side * 0.075f, -0.3f + bounce * 0.05f, side * 0.15f, -side * 0.1f, -0.84f - bounce * 0.13f);
    }

    /** Arms and hips of the floss: 1 is arms to the right, a little longer at the ends than in the middle. */
    private static float flossSwing(float t) {
        return (float) (Math.tanh(1.7f * wave(FLOSS_HZ, t)) / Math.tanh(1.7f));
    }

    /** The hips go the other way than the arms, and dip on every beat. */
    private static Hips floss(float t) {
        float s = flossSwing(t), dip = wave(FLOSS_HZ * 2, t + 0.25f / (FLOSS_HZ * 2));
        return new Hips(-s * 0.09f, -0.045f - dip * 0.018f, s * 0.11f, -s * 0.075f, -0.05f);
    }

    /** The page's recorded rig: every part's pivot and rotation, blended in by {@code k}. */
    private boolean apexPose(HumanoidModel<?> m, float t, float k) {
        float[] b = net.slimeclient.cosmetic.ApexFx.emoteBones(key, t);
        if (b == null) return false;
        ModelPart[] parts = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        for (int i = 0; i < 6; i++) {
            ModelPart p = parts[i];
            int o = i * 6;
            p.x += (b[o] - p.x) * k;
            p.y += (b[o + 1] - p.y) * k;
            p.z += (b[o + 2] - p.z) * k;
            set(p, b[o + 3], b[o + 4], b[o + 5], k);
        }
        return true;
    }

    /** The page's recorded root (where the player goes, how they turn and grow), blended in by {@code k}. */
    private boolean apexBody(PoseStack m, float t, float k) {
        float[] r = net.slimeclient.cosmetic.ApexFx.emoteRoot(key, t, k);
        if (r == null) return false;
        m.translate(r[0], r[1], r[2]);
        m.mulPose(new org.joml.Quaternionf(r[3], r[4], r[5], r[6]));
        m.scale(r[7], r[8], r[9]);
        return true;
    }

    /** {@code k} blends in and out of the emote. */
    public void pose(HumanoidModel<?> m, float t, float k) {
        if (apex() && apexPose(m, t, k)) return;
        switch (this) {
            case TWERK -> {
                Hips h = twerk(t);
                float[] right = plant(m.rightLeg, 1, h, 0.31f, 0.05f, k), left = plant(m.leftLeg, -1, h, 0.31f, 0.05f, k);
                // hands on the knees, the head up and looking ahead
                aim(m.rightArm, h.at(5 * PX, 22 * PX), new float[]{right[0] + 0.1f, right[1] + 0.1f, right[2] - 0.22f}, h, ARM, k);
                aim(m.leftArm, h.at(-5 * PX, 22 * PX), new float[]{left[0] - 0.1f, left[1] + 0.1f, left[2] - 0.22f}, h, ARM, k);
                set(m.head, h.lean * 0.9f, h.yaw * 0.7f, -h.roll * 0.4f, k);
            }
            case SPIDER -> {
                float h = hang(t), reach = ease(t / 0.2f) * (1 - h);
                float sway = wave(0.21f, t) * 0.08f;
                set(m.rightArm, -PI * reach - PI * h + sway, 0, 0.12f * (reach + h), k);
                set(m.leftArm, -PI * h - sway, 0, -0.16f * h, k);
                set(m.rightLeg, 0, 0, 0.03f * h, k);
                set(m.leftLeg, 0.42f * h, 0, -0.03f * h, k);
                set(m.head, -0.5f * reach + 0.35f * h, 0, 0, k);
            }
            case FLOSS -> {
                Hips h = floss(t);
                float s = flossSwing(t);
                plant(m.rightLeg, 1, h, 0.17f, 0, k);
                plant(m.leftLeg, -1, h, 0.17f, 0, k);
                // straight arms, side by side: the one crossing the body passes in front, the other behind the back
                reach(m.rightArm, -s * 0.8f, 0.6f, 0.44f * (float) Math.tanh(6 * (s - 0.45f)), k);
                reach(m.leftArm, -s * 0.8f, 0.6f, 0.44f * (float) Math.tanh(6 * (-s - 0.45f)), k);
                set(m.head, 0.05f + h.lean, h.yaw, -h.roll, k);
            }
            case DAB -> {
                float d = ease(t / 0.14f);
                set(m.rightArm, -0.55f, 0, 2.15f, d * k);
                set(m.leftArm, -1.75f, 0.2f, 1.0f, d * k);
                set(m.head, 0.55f, 0.72f, 0, d * k);
            }
            case ROBOT -> {
                // a stiff new pose every beat, with a tiny overshoot as it stops
                int beat = (int) (t / 0.469f) % 6;
                float[][] arms = {{-HALF, 0}, {0, -HALF}, {-HALF, -HALF}, {-PI + 0.2f, 0}, {0, -PI + 0.2f}, {-HALF, -1}};
                float settle = ease((t % 0.469f) / 0.08f);
                float jolt = (1 - ease((t % 0.469f) / 0.2f)) * 0.08f;
                set(m.rightArm, arms[beat][0] - jolt, 0, 0, settle * k);
                set(m.leftArm, arms[beat][1] + jolt, 0, 0, settle * k);
                set(m.head, 0, (beat % 3 - 1) * 0.7f, 0, settle * k);
                set(m.rightLeg, 0, 0, 0.05f, k);
                set(m.leftLeg, 0, 0, -0.05f, k);
            }
            case DISCO -> {
                // the classic: finger to the sky, then down across the hip
                float bar = (float) Math.abs(((t / 0.984f) % 2) - 1), point = ease(bar * 1.4f - 0.2f);
                set(m.rightArm, -0.5f, 0, 0.4f + point * 2.3f, k);
                set(m.leftArm, -0.4f - wave(2.03f, t) * 0.2f, 0, -0.5f, k);
                set(m.rightLeg, 0, 0, 0.14f + wave(1.02f, t) * 0.08f, k);
                set(m.leftLeg, 0, 0, -0.14f + wave(1.02f, t) * 0.08f, k);
                set(m.head, wave(2.03f, t) * 0.12f, 0, 0.14f - point * 0.28f, k);
            }
            case HEADSPIN -> {
                float in = ease(t / 0.6f);
                set(m.rightArm, 0, 0, 1.3f * in, k);
                set(m.leftArm, 0, 0, -1.3f * in, k);
                set(m.rightLeg, 0, 0, 0.62f * in, k);
                set(m.leftLeg, 0, 0, -0.62f * in, k);
                set(m.head, 0, 0, 0, k);
            }
            case BACKFLIP -> {
                float air = ease((t - 0.2f) / 0.2f) * (1 - ease((t - 1.15f) / 0.2f));
                set(m.rightArm, -PI * 0.9f * air, 0, 0.2f * air, k);
                set(m.leftArm, -PI * 0.9f * air, 0, -0.2f * air, k);
                set(m.rightLeg, -0.75f * air, 0, 0, k);
                set(m.leftLeg, -0.75f * air, 0, 0, k);
            }
            case GUITAR -> {
                float strum = wave(5.0f, t);
                set(m.rightArm, -0.72f + strum * 0.34f, 0.2f, -0.34f, k);
                set(m.leftArm, -1.25f, 0.25f, -0.32f, k);
                set(m.head, 0.25f + wave(2.5f, t) * 0.38f, 0, 0, k);
                set(m.rightLeg, 0, 0, 0.26f, k);
                set(m.leftLeg, 0, 0, -0.26f, k);
            }
            case LEVITATE -> {
                float in = ease(t / 0.9f);
                set(m.rightLeg, -1.4f * in, 0.55f * in, 0.05f * in, k);
                set(m.leftLeg, -1.4f * in, -0.55f * in, -0.05f * in, k);
                set(m.rightArm, -0.82f * in, 0, 0.32f * in, k);
                set(m.leftArm, -0.82f * in, 0, -0.32f * in, k);
                set(m.head, 0.12f * in, 0, 0, k);
            }
            case WAVE -> {
                float up = ease(t / 0.2f);
                set(m.rightArm, 0, 0, up * (2.55f + wave(2.4f, t) * 0.34f), k);
                set(m.head, 0, 0, up * 0.08f, k);
            }
            case CHILL -> {
                // sits on the floor, legs out, leaning back on the arms, nodding to the beat
                float sit = ease(t / 0.8f), beat = t * 80 / 60;
                set(m.rightLeg, -1.29f * sit, 0.08f * sit, 0, k);
                set(m.leftLeg, -1.12f * sit, -0.1f * sit, 0, k);
                set(m.rightArm, 0.75f * sit, 0, 0.25f * sit, k);
                set(m.leftArm, 0.75f * sit, 0, -0.25f * sit, k);
                set(m.head, (0.14f * Math.abs((float) Math.sin(beat * PI)) - 0.1f) * sit, 0.15f * (float) Math.sin(beat * HALF) * sit, 0, k);
            }
            case TPOSE -> {
                set(m.rightArm, 0, 0, HALF, k);
                set(m.leftArm, 0, 0, -HALF, k);
                set(m.rightLeg, 0, 0, 0, k);
                set(m.leftLeg, 0, 0, 0, k);
                set(m.head, 0, 0, 0, k);
            }
            case BLOSSOM_SWING -> {
                // sitting on a swing: hands up on the ropes, legs pumping with the swing
                float sit = ease(t / 0.8f), sw = swing(t);
                set(m.rightArm, (-2.75f - sw * 0.15f) * sit, 0, 0.12f * sit, k);
                set(m.leftArm, (-2.75f - sw * 0.15f) * sit, 0, -0.12f * sit, k);
                set(m.rightLeg, (-1.45f - sw * 0.55f) * sit, 0, 0.04f * sit, k);
                set(m.leftLeg, (-1.45f - sw * 0.55f) * sit, 0, -0.04f * sit, k);
                set(m.head, (-0.15f * sw + 0.05f) * sit, 0, 0, k);
            }
            case ARM_REPAIR -> {
                // a screwdriver to the right shoulder, the arm comes off and is looked at from every side, then back on
                float reach = ease(t / 0.9f) * (1 - ease((t - 2.8f) / 0.4f)) + ease((t - 6.9f) / 0.4f) * (1 - ease((t - 8.7f) / 0.3f));
                float twist = (t > 0.9f && t < 2.7f) || (t > 7.1f && t < 8.6f) ? wave(3.2f, t) * 0.25f : 0;
                set(m.leftArm, (-1.9f + twist) * reach, -0.9f * reach, (-0.7f) * reach, k);
                float off = ease((t - 2.9f) / 0.8f) * (1 - ease((t - 6.0f) / 0.8f));
                float look = t > 3.7f && t < 6.0f ? (t - 3.7f) * 2.7f : 0;
                // the "detached" arm held out in front with the other hand, turned around
                set(m.rightArm, -1.4f * off, look * off, 0.6f * off, k);
                if (off > 0.5f) set(m.leftArm, -1.4f, 0.5f, -0.3f, k);
                float test = ease((t - 9.0f) / 0.3f) * (1 - ease((t - 9.9f) / 0.3f));
                if (test > 0) set(m.rightArm, -PI * test, 0, 0.1f, k);
                set(m.head, 0.35f * reach + 0.25f * off, -0.55f * reach + 0.3f * (float) Math.sin(look) * off, 0, k);
            }
            case ACID_DRINK -> {
                // drink it all, glow and shake all over, then a huge burp
                float drink = ease(t / 0.5f) * (1 - ease((t - 2.0f) / 0.3f));
                set(m.rightArm, -2.5f * drink, -0.5f * drink, 0.2f * drink, k);
                float shake = t > 2.2f && t < 4.0f ? 1 : 0;
                float jit = wave(13f, t) * 0.25f * shake;
                set(m.leftArm, jit, 0, -0.25f - jit, k);
                if (drink < 0.2f) set(m.rightArm, -jit, 0, 0.25f + jit, k);
                set(m.rightLeg, jit * 0.6f, 0, 0.08f, k);
                set(m.leftLeg, -jit * 0.6f, 0, -0.08f, k);
                float burp = ease((t - 4.0f) / 0.15f) * (1 - ease((t - 4.9f) / 0.3f));
                set(m.head, -0.75f * drink + 0.55f * burp + jit, jit * 0.5f, 0, k);
            }
            case DEMON_FORM -> {
                // crouch, rise up big with the arms wide and claws out, roar, then shrink back
                float crouch = ease(t / 0.8f) * (1 - ease((t - 1.0f) / 0.3f));
                float big = ease((t - 1.1f) / 0.5f) * (1 - ease((t - 5.4f) / 0.6f));
                float roar = ease((t - 2.8f) / 0.2f) * (1 - ease((t - 4.4f) / 0.3f));
                set(m.rightArm, -0.6f * crouch - 0.4f * big, 0, 0.3f * crouch + (1.9f + roar * 0.4f) * big, k);
                set(m.leftArm, -0.6f * crouch - 0.4f * big, 0, -0.3f * crouch - (1.9f + roar * 0.4f) * big, k);
                set(m.rightLeg, -0.9f * crouch, 0, 0.18f * big, k);
                set(m.leftLeg, -0.9f * crouch, 0, -0.18f * big, k);
                set(m.head, 0.6f * crouch - 0.7f * roar + wave(9f, t) * 0.05f * roar, 0, 0, k);
            }
            case BIG_HEAD -> {
                // both hands pump the head up like a balloon, it wobbles, then pops back
                float s = bigHead(t), pump = t < 2.2f ? 0.5f + 0.5f * (float) Math.sin(t * 9) : 0;
                float hold = ease(t / 0.25f) * (1 - ease((t - 2.2f) / 0.3f));
                set(m.rightArm, (-2.3f - 0.35f * pump) * hold, -0.4f * hold, 0.5f * hold, k);
                set(m.leftArm, (-2.3f - 0.35f * pump) * hold, 0.4f * hold, -0.5f * hold, k);
                if (t > 2.2f && t < 4.8f) {
                    float wob = wave(1.6f, t);
                    set(m.rightArm, 0, 0, 0.5f + wob * 0.3f, k);
                    set(m.leftArm, 0, 0, -0.5f + wob * 0.3f, k);
                    set(m.head, 0, 0, wob * 0.35f, k);
                }
                float g = 1 + (s - 1) * k;
                m.head.xScale = g;
                m.head.yScale = g;
                m.head.zScale = g;
            }
            case CHAIR -> {
                // tucked in while turning into the chair (and shrunk away, see FunFx.scale)
                float c = FunFx.chair(t);
                set(m.rightLeg, -1.5f * c, 0, 0, k);
                set(m.leftLeg, -1.5f * c, 0, 0, k);
                set(m.rightArm, -1.5f * c, 0, 0, k);
                set(m.leftArm, -1.5f * c, 0, 0, k);
            }
            case PANCAKE -> {
                if (t < FunFx.HIT) {
                    // looking up at what is coming
                    float up = ease(t / 0.3f);
                    set(m.head, -0.7f * up, 0, 0, k);
                    set(m.rightArm, -2.6f * up, 0, 0.3f * up, k);
                    set(m.leftArm, -2.6f * up, 0, -0.3f * up, k);
                } else if (t < FunFx.LIFT) {
                    // flat, limbs out, twitching
                    float tw = wave(7f, t) * 0.12f;
                    set(m.rightArm, 0, 0, 1.45f + tw, k);
                    set(m.leftArm, 0, 0, -1.45f - tw, k);
                    set(m.rightLeg, 0, 0, 0.5f - tw, k);
                    set(m.leftLeg, 0, 0, -0.5f + tw, k);
                } else {
                    // pop! shaking it off
                    float sh = (1 - ease((t - FunFx.LIFT) / 1.1f)) * wave(4.5f, t);
                    set(m.head, 0, sh * 0.6f, 0, k);
                    set(m.rightArm, 0, 0, 0.3f + sh * 0.3f, k);
                    set(m.leftArm, 0, 0, -0.3f + sh * 0.3f, k);
                }
            }
            case NOODLE -> {
                // arms like a wacky inflatable tube man: long, floppy, never still
                float in = ease(t / 0.6f);
                float a1 = (float) Math.sin(t * 5.1f), a2 = (float) Math.sin(t * 3.7f + 1.3f), a3 = (float) Math.sin(t * 4.3f + 2.1f), a4 = (float) Math.sin(t * 6.2f + 0.4f);
                set(m.rightArm, (a1 * 1.1f - 0.8f) * in, a3 * 0.4f * in, (1.4f + a2 * 1.0f) * in, k);
                set(m.leftArm, (a3 * 1.1f - 0.8f) * in, a1 * 0.4f * in, (-1.4f + a4 * 1.0f) * in, k);
                float len = 1 + (1.9f + 0.35f * (float) Math.sin(t * 2.3f)) * in * k;
                m.rightArm.yScale = len;
                m.leftArm.yScale = len;
                set(m.head, a2 * 0.25f * in, a1 * 0.3f * in, a4 * 0.2f * in, k);
                set(m.rightLeg, 0, 0, 0.12f + wave(2.5f, t) * 0.06f, k);
                set(m.leftLeg, 0, 0, -0.12f + wave(2.5f, t) * 0.06f, k);
            }
            case HEAD_POP -> {
                // the head shoots up spinning, the body gropes around for it, it lands back on
                float u = headUp(t);
                m.head.y -= u * 16 * k;
                if (u > 0) set(m.head, (t - 0.15f) * 9, (t - 0.15f) * 13, 0, k);
                float grope = t > 0.2f && t < 1.6f ? 1 : 0;
                float g1 = wave(3.1f, t), g2 = wave(2.7f, t + 0.4f);
                set(m.rightArm, (-2.6f + g1 * 0.5f) * grope, 0, (0.3f + g2 * 0.3f) * grope, k);
                set(m.leftArm, (-2.6f + g2 * 0.5f) * grope, 0, (-0.3f + g1 * 0.3f) * grope, k);
                if (t > 1.6f && t < 2.4f) set(m.head, 0, wave(5f, t) * 0.5f * (1 - ease((t - 1.6f) / 0.8f)), 0, k);
            }
            case HELICOPTER -> {
                // arms out as rotor blades, legs dangling once up
                set(m.rightArm, 0, 0, HALF * ease(t / 0.4f), k);
                set(m.leftArm, 0, 0, -HALF * ease(t / 0.4f), k);
                float air = heliLift(t);
                set(m.rightLeg, -0.25f * air + wave(3f, t) * 0.15f * air, 0, 0.1f * air, k);
                set(m.leftLeg, -0.25f * air - wave(3f, t) * 0.15f * air, 0, -0.1f * air, k);
                set(m.head, 0.15f * air, 0, 0, k);
            }
        }
    }

    /** Big Head's size: three pumps, a wobble, the pop back. */
    private static float bigHead(float t) {
        float s = 1;
        for (int i = 0; i < 3; i++) s += 0.55f * FunFx.back((t - 0.3f - i * 0.65f) / 0.35f);
        if (t > 2.2f) s += 0.12f * (float) Math.sin((t - 2.2f) * 7);
        if (t > 4.8f) s = FunFx.spring(t - 4.8f, 0.55f);
        return s;
    }

    /** Head Pop: how far up the head is, in blocks. */
    private static float headUp(float t) {
        float x = (t - 0.15f) / 1.45f;
        if (x <= 0 || x >= 1) return 0;
        return 4 * x * (1 - x) * 2.6f;
    }

    /** Helicopter: 0 on the ground, 1 up in the air. */
    private static float heliLift(float t) {
        return ease((t - 1.3f) / 1.3f) * (1 - ease((t - 4.5f) / 0.45f));
    }

    /** Helicopter: the turn so far (radians), spinning up, then stalling. */
    private static float heliSpin(float t) {
        float up = Math.min(t, 2.0f);
        float a = up * up * 2.6f;
        if (t > 2.0f) a += (Math.min(t, 4.4f) - 2.0f) * 10.4f;
        if (t > 4.4f) {
            float d = Math.min(t, 5.4f) - 4.4f;
            a += 10.4f * d - 5.2f * d * d;
        }
        return a;
    }


    /** The swing's angle, -1..1, starting gently. */
    private static float swing(float t) {
        return wave(0.42f, t) * ease(t / 2.5f);
    }

    /** Runs right after the player is turned to face their way: up is +y, the front is -z, the feet are at 0. */
    public void body(PoseStack m, float t, float rise, float k) {
        if (apex() && apexBody(m, t, k)) return;
        switch (this) {
            case TWERK -> twerk(t).apply(m, k);
            case SPIDER -> {
                float h = hang(t) * k;
                m.translate(0f, rise * h, 0f);
                around(m, MIDDLE, Axis.XP, PI * h);
                around(m, MIDDLE, Axis.ZP, wave(0.21f, t) * 0.09f * h);
            }
            case FLOSS -> floss(t).apply(m, k);
            case DISCO -> around(m, HIP, Axis.ZP, wave(1.02f, t) * 0.09f * k);
            case HEADSPIN -> {
                float in = ease(t / 0.6f) * k;
                // ever faster, up to two turns a second
                float spin = t < 0.6f ? 0 : (t - 0.6f) * (t - 0.6f) * 2.2f;
                if (t > 3.45f) spin = 17.9f + (t - 3.45f) * 12.57f;
                m.mulPose(Axis.YP.rotation(spin));
                around(m, MIDDLE, Axis.XP, PI * in);
            }
            case BACKFLIP -> {
                float x = Math.max(0, Math.min(1, (t - 0.24f) / 1.02f));
                float squat = (1 - ease(t / 0.2f) > 0 ? ease(t / 0.2f) : 1) * (1 - ease((t - 0.2f) / 0.06f));
                m.translate(0f, (4 * x * (1 - x) * 1.5f - squat * 0.12f) * k, 0f);
                around(m, MIDDLE, Axis.XP, 2 * PI * ease(x) * k);
            }
            case CHILL -> {
                float sit = ease(t / 0.8f) * k;
                m.translate(0f, -10.6f * PX * sit, 0f);
                around(m, HIP, Axis.XP, 0.28f * sit);
            }
            case GUITAR -> around(m, HIP, Axis.XP, (0.16f + wave(2.5f, t) * 0.04f) * k);
            case LEVITATE -> m.translate(0f, (ease(t / 0.9f) * 0.75f + wave(0.4f, t) * 0.07f) * k, 0f);
            case BLOSSOM_SWING -> {
                // seated in the air (on the swing), swinging around a point high above
                float sit = ease(t / 0.8f) * k;
                m.translate(0f, 0.15f * sit, 0f);
                around(m, 3.2f, Axis.XP, swing(t) * 0.55f * sit);
                around(m, HIP, Axis.XP, 0.12f * sit);
            }
            case ACID_DRINK -> {
                float shake = t > 2.2f && t < 4.0f ? 1 : 0;
                m.translate(wave(17f, t) * 0.025f * shake * k, 0f, wave(15f, t + 0.3f) * 0.025f * shake * k);
                around(m, HIP, Axis.XP, -0.12f * ease((t - 4.0f) / 0.15f) * (1 - ease((t - 4.9f) / 0.3f)) * k);
            }
            case DEMON_FORM -> {
                // the player grows a quarter bigger for the roar
                float big = ease((t - 1.1f) / 0.5f) * (1 - ease((t - 5.4f) / 0.6f)) * k;
                float crouch = ease(t / 0.8f) * (1 - ease((t - 1.0f) / 0.3f)) * k;
                m.translate(0f, -0.25f * crouch, 0f);
                float s = 1 + 0.25f * big;
                m.scale(s, s, s);
                around(m, HIP, Axis.XP, 0.35f * crouch);
            }
            case CHAIR, PANCAKE -> {
                float[] s = FunFx.scale(this, t, k);
                m.scale(s[0], s[1], s[2]);
            }
            case NOODLE -> {
                around(m, HIP, Axis.ZP, wave(1.3f, t) * 0.12f * k);
                m.translate(0f, Math.abs(wave(1.25f, t)) * 0.06f * k, 0f);
            }
            case HELICOPTER -> {
                float air = heliLift(t);
                m.translate(0f, (air * 1.6f + wave(0.9f, t) * 0.08f * air) * k, 0f);
                m.mulPose(Axis.YP.rotation(heliSpin(t) * k));
                around(m, MIDDLE, Axis.ZP, wave(1.1f, t) * 0.08f * air * k);
            }
            default -> {}
        }
    }
}

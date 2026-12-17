package net.slimeclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Capri (ULTRA pet): a digital construct drawn from her artwork as a sprite that always turns to the camera. She hovers
 * beside her owner's head, bobs and sways, glitches now and then (the picture tears into strips with red / green ghosts),
 * sometimes blinks over to the other shoulder, now and then sits down or falls asleep for a while (animated frames), and
 * talks trash in a speech bubble with her recorded English voice (CapriVoice). On a kill she rises, turns to the victim
 * and calls the red laser down from the sky that pulverizes them (PackDeath "capri").
 *
 * <p>Simulated per player in world blocks; the quads are relative to the owner's feet (+y up) like RavenPet's.
 * Independent of Minecraft's render API (identical in every mod project).
 */
public final class CapriPet {
    private CapriPet() {}

    // texture: 2048 × 1024. Top left 256 × 512: the artwork at (28, 46) 201 × 420, a white block at (0, 0), a soft round
    // glow at (224, 480) 32 × 32. The rest is 256 × 256 cells: her sitting (15 frames) and sleeping (15 frames), see cell().
    // Made by tools/capri-assets/CapriAtlas.java.
    private static final float TW = 2048, TH = 1024, SX = 28, SY = 46, SW = 201, SH = 420;
    private static final float HAND_U = 38, HAND_V = 258, EYE_U = 152, EYE_V = 176;
    /** Her size in blocks. */
    public static final float H = 1.3f, W = H * SW / SH;
    private static final int STRIPS = 14;
    /** The sit / sleep animations: frames per pose, seconds per frame, and a 256 px cell in blocks (her usual scale). */
    private static final int POSE_FRAMES = 15;
    private static final float SIT_FRAME = 0.13f, SLEEP_FRAME = 0.17f, CELL = 256 * H / SH * 1.15f;
    static final int STAND = 0, SIT = 1, SLEEP = 2;

    private static final String[] KILL = {
            "Deleted. Don't bother respawning.", "Pixels. That's all you were.", "Error 404: skill not found.",
            "Ctrl + Alt + Defeat.", "You got formatted, sweetie.", "Uninstalled. Permanently.",
            "Was that supposed to be a fight?", "Dust. Cute dust, though.", "I've seen toasters with better aim.",
            "Garbage collected.", "Next time, bring a firewall.", "Downgraded to spectator.",
            "Too slow. Too soft. Too bad.", "Laser go brrr.",
            "Nice kill, choom. I did the hard part.", "Flatlined. Next.", "That one's on me, choom. You're welcome.",
            "Rest in pixels.", "Signal lost. Forever.", "Choom, they never stood a chance.",
            "Respawn screen looks good on you.", "Target deleted. Mood: improved.", "Easy. Too easy, choom.",
            "Their whole save file, gone.", "Should've logged off.", "Another one for the recycle bin."};
    private static final String[] IDLE = {
            "Bored. Delete something already.", "A hundred minds in one. You? Adorable.", "Your aim is a rounding error.",
            "Is that your best build? Yikes.", "Like an A.I., only cuter.", "I could hack your inventory. Maybe I did.",
            "Walk faster, meatbag.", "Who taught you to fight? A sheep?", "Scanning... threat level: zero.",
            "My cooling fans are faster than you.", "Find me someone worth deleting.", "That armor is giving 'tutorial'.",
            "Tick tock. Who's next?", "I don't miss. Ever.",
            "Hey choom. Find me a target.", "Choom, you're walking like a default skin.", "I'm not clingy. I just follow you everywhere.",
            "Your inventory is a crime scene, choom.", "I ran the numbers. You still lose.", "Stay close, choom. I bite. Them, not you.",
            "Nice view. Shame about the company.", "Are we fighting, or just sightseeing?", "My ping is lower than your standards, choom.",
            "Somebody out there needs deleting. I can feel it.", "Don't make me carry you again, choom.", "Fun fact: I never sleep. I just pretend.",
            "Choom, blink twice if you need backup.", "Running diagnostics... you: still mid.", "I'm the main character. You're my sidekick, choom.",
            "A hundred tabs open, and they're all about you. Kidding."};
    /** When she sits down, falls asleep and wakes up again. */
    private static final String[] SITS = {"Taking a seat. Wake me when you do something cool.", "Sitting down. You're not worth standing for.",
            "Break time. Try not to die.", "Sit with me, choom. Just for a second.", "My legs are virtual and they're still tired."};
    private static final String[] SLEEPS = {"Sleep mode. Don't touch anything.", "Powering down. You're boring me.",
            "Going idle. Call me when there's a target.", "Night, choom. Don't die without me.", "Low power mode. Shh."};
    private static final String[] WAKES = {"Rebooted. Miss me?", "I'm back. Who do we delete?", "System online. Still bored.",
            "Morning, choom. Did I miss any kills?", "Back online. You still alive? Good."};
    /**
     * Rare lines (a few times an hour at most): each one comes with an effect of its own, by index –
     * orbit, giant, storm, clones, scan, sky loop.
     */
    private static final String[] RARE = {"Overclock mode. Don't blink, choom.", "Behold. My final form.",
            "System overload! Everybody down!", "I am everywhere, choom.", "Hold still. Firmware update.",
            "Did you know I can fly? Watch this, choom."};
    static final int FX_NONE = 0, FX_ORBIT = 1, FX_GIANT = 2, FX_STORM = 3, FX_CLONES = 4, FX_SCAN = 5, FX_LOOP = 6;
    /** How long each effect lasts (seconds), by FX_ number. */
    private static final float[] FX_LEN = {0, 3.6f, 4.5f, 3.2f, 4.2f, 3.4f, 5.0f};
    /** At most one rare moment per this many ms, and the chance an idle line is a rare one. */
    private static final long RARE_GAP = 12 * 60_000L;
    private static final float RARE_CHANCE = 0.12f;

    /** Minecraft's master × players volume, kept up to date by the client every tick. */
    public static volatile float volume = 1;
    /** Where the camera was on the last frame (world blocks): voices of other players' Capri fade with distance. */
    private static double camX, camY, camZ;
    /** Sends a line to the chat (set per Minecraft version). Only the owner's own Capri writes there. */
    public static java.util.function.Consumer<String> chat;

    /** One player's Capri. */
    public static final class State {
        double x, y, z;
        boolean placed;
        float side = 1, flip = 1, roll, glitch, glitchPow = 1;
        long nextGlitch, nextBlink, nextIdle, killAt, lastThink;
        double tx, ty, tz;
        // the copy left behind when she blinks over to the other shoulder
        double gx, gy, gz;
        long ghostAt;
        /** Her hand (world blocks), where the laser starts; updated every frame she is drawn. */
        public final double[] hand = new double[3];
        public long handAt;
        /** How long the current line takes to say (seconds). */
        float lineSec = 1;
        /** STAND, SIT or SLEEP, until when, and when she next feels like sitting or sleeping. */
        int pose;
        long poseUntil, nextPose;
        /** A rare effect (FX_…), when it starts, where its strike lands, her size, and when the last rare one was. */
        int fx;
        long fxAt, lastRare;
        double fxX, fxY, fxZ;
        float scale = 1;
        // the speech bubble
        String line, pending;
        long lineAt, pendingAt;
        float lineDur;
        Object tex;
        int bw, bh;
        float textX, textW;
        boolean local;
        final Random rnd = new Random();
        float last = -1;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    public static State state(int seed) {
        if (STATES.size() > 64) {
            for (State s : STATES.values()) release(s);
            STATES.clear();
        }
        return STATES.computeIfAbsent(seed, k -> {
            State s = new State();
            s.rnd.setSeed(k * 31L + System.nanoTime());
            long now = System.currentTimeMillis();
            s.nextGlitch = now + 3000 + s.rnd.nextInt(5000);
            s.nextBlink = now + 25000 + s.rnd.nextInt(20000);
            s.nextIdle = now + 45000 + s.rnd.nextInt(45000);
            s.lastRare = now - RARE_GAP + 4 * 60_000L;
            s.nextPose = now + 30000 + s.rnd.nextInt(40000);
            return s;
        });
    }

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    private static float vsm(float x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    // ------------------------------------------------------------------ behaviour
    /**
     * Advances her: {@code fx/fy/fz} the owner's feet (world blocks), {@code bodyYaw} in degrees, {@code t} seconds.
     */
    public static void update(State s, float t, double fx, double fy, double fz, float bodyYaw) {
        float dt = s.last < 0 ? 0 : clamp(t - s.last, 0, 0.1f);
        s.last = t;
        long now = System.currentTimeMillis();
        double yaw = Math.toRadians(bodyYaw);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw), bx = Math.sin(yaw), bz = -Math.cos(yaw);
        float kill = s.killAt == 0 ? 99 : (now - s.killAt) / 1000f;
        boolean killing = kill < 2.6f;
        float bob = (float) Math.sin(t * 1.7) * 0.06f + (float) Math.sin(t * 0.63) * 0.03f;
        double ox = fx + rx * s.side * 0.85 + bx * 0.3, oz = fz + rz * s.side * 0.85 + bz * 0.3, oy = fy + 0.55 + bob;
        // sitting at shoulder height beside the head; asleep floating there, barely bobbing
        if (s.pose == SIT) oy = fy + 1.05 + bob * 0.5;
        else if (s.pose == SLEEP) oy = fy + 0.95 + bob * 0.3;
        if (killing) {
            // up, and a little toward the one she is about to delete
            float up = vsm(kill / 0.35f) * (1 - vsm((kill - 2.1f) / 0.5f));
            double dx = s.tx - ox, dz = s.tz - oz, d = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
            ox += dx / d * 0.35 * up;
            oz += dz / d * 0.35 * up;
            oy += 0.55 * up;
        }
        // the blink: a burst of glitch, then she is on the other shoulder
        if (!killing && s.pose == STAND && s.fx == FX_NONE && now >= s.nextBlink) {
            s.nextBlink = now + 25000 + s.rnd.nextInt(25000);
            s.glitch = 0.32f;
            s.glitchPow = 1.4f;
            s.gx = s.x;
            s.gy = s.y;
            s.gz = s.z;
            s.ghostAt = now;
            s.side = -s.side;
            ox = fx + rx * s.side * 0.85 + bx * 0.3;
            oz = fz + rz * s.side * 0.85 + bz * 0.3;
            s.placed = false;
        }
        // a rare effect moves her around (see RARE)
        float fxT = s.fx == FX_NONE ? -1 : (now - s.fxAt) / 1000f;
        if (s.fx != FX_NONE && fxT > FX_LEN[s.fx]) {
            s.fx = FX_NONE;
            s.glitch = 0.3f;
            s.glitchPow = 1.2f;
            fxT = -1;
        }
        float fxIn = fxT < 0 ? 0 : vsm(fxT / 0.4f) * (1 - vsm((fxT - (FX_LEN[s.fx] - 0.5f)) / 0.5f));
        boolean fast = false;
        float scaleGoal = 1;
        if (fxT >= 0 && !killing) {
            switch (s.fx) {
                case FX_ORBIT -> {
                    // around her owner, fast, at chest height
                    double a = fxT * 6.2 + s.side, rad = 1.7;
                    ox += (fx + Math.cos(a) * rad - ox) * fxIn;
                    oz += (fz + Math.sin(a) * rad - oz) * fxIn;
                    oy += (fy + 0.9 + Math.sin(fxT * 9) * 0.25 - oy) * fxIn;
                    fast = true;
                    if (s.rnd.nextFloat() < 0.08f) { s.glitch = 0.1f; s.glitchPow = 0.8f; }
                }
                case FX_GIANT -> {
                    // behind her owner, huge
                    ox += (fx + bx * 2.6 - ox) * fxIn;
                    oz += (fz + bz * 2.6 - oz) * fxIn;
                    oy += (fy - 0.2 - oy) * fxIn;
                    scaleGoal = 1 + 2.2f * fxIn;
                }
                case FX_STORM -> {
                    // up into the air, crackling, while the bolt comes down
                    oy += 1.2 * fxIn;
                    if (s.rnd.nextFloat() < 0.25f) { s.glitch = 0.15f; s.glitchPow = 1.5f; }
                }
                case FX_LOOP -> {
                    // a spiral high into the sky and back down
                    float k = fxT / FX_LEN[FX_LOOP];
                    double hgt = 14 * Math.sin(Math.PI * k), a = fxT * 3.4, rad = 1.2 + 2.5 * Math.sin(Math.PI * k);
                    ox += (fx + Math.cos(a) * rad - ox) * fxIn;
                    oz += (fz + Math.sin(a) * rad - oz) * fxIn;
                    oy += hgt * fxIn;
                    fast = true;
                }
                default -> {
                }
            }
        }
        s.scale += (scaleGoal - s.scale) * Math.min(1, dt * 3.5f);
        double dx = ox - s.x, dy = oy - s.y, dz = oz - s.z;
        if (fast && s.placed) {
            float k = 1 - (float) Math.exp(-dt * 16);
            s.x += dx * k;
            s.y += dy * k;
            s.z += dz * k;
        } else if (!s.placed || dx * dx + dy * dy + dz * dz > 64) {
            s.x = ox;
            s.y = oy;
            s.z = oz;
            s.placed = true;
        } else {
            float k = 1 - (float) Math.exp(-dt * (killing ? 7 : 4.5));
            s.x += dx * k;
            s.y += dy * k;
            s.z += dz * k;
        }
        // she leans into the way she drifts (sideways speed against the camera, approximated by the owner's right)
        float lateral = (float) ((dx * rx + dz * rz) * s.side);
        s.roll += (clamp(lateral * 0.5f, -0.3f, 0.3f) + (float) Math.sin(t * 0.9) * 0.04f - s.roll) * Math.min(1, dt * 4);
        if (now >= s.nextGlitch) {
            s.nextGlitch = now + 5000 + s.rnd.nextInt(7000);
            s.glitch = 0.22f + s.rnd.nextFloat() * 0.2f;
            s.glitchPow = 0.7f + s.rnd.nextFloat() * 0.5f;
        }
        if (killing && kill > 0.55f && kill - dt < 0.6f) {
            s.glitch = 0.18f;
            s.glitchPow = 1.2f;
        }
        s.glitch = Math.max(0, s.glitch - dt);
        think(s, now);
    }

    /** Timers that run even when she is not drawn (the owner in first person): pending kill lines, idle trash talk. */
    public static void think(State s, long now) {
        if (now - s.lastThink < 40) return;
        s.lastThink = now;
        if (s.pending != null && now >= s.pendingAt) {
            say(s, s.pending);
            s.pending = null;
        }
        boolean busy = s.line != null && now - s.lineAt < s.lineDur * 1000;
        boolean calm = s.killAt == 0 || now - s.killAt > 6000;
        // now and then she sits down or falls asleep for a while (and only sometimes says so)
        if (s.pose != STAND && now >= s.poseUntil) {
            s.pose = STAND;
            s.nextPose = now + 35000 + s.rnd.nextInt(50000);
            s.glitch = 0.3f;
            s.glitchPow = 1.3f;
            if (!busy && s.rnd.nextFloat() < 0.4f) say(s, pick(s, WAKES));
        } else if (s.pose == STAND && s.fx == FX_NONE && now >= s.nextPose && calm && !busy && s.pending == null) {
            s.pose = s.rnd.nextBoolean() ? SIT : SLEEP;
            s.poseUntil = now + (s.pose == SIT ? 12000 + s.rnd.nextInt(14000) : 18000 + s.rnd.nextInt(18000));
            s.glitch = 0.3f;
            s.glitchPow = 1.3f;
            if (s.rnd.nextFloat() < 0.5f) say(s, s.pose == SIT ? pick(s, SITS) : pick(s, SLEEPS));
            s.nextIdle = Math.max(s.nextIdle, s.poseUntil + 8000);
        }
        if (now >= s.nextIdle) {
            // she talks less: a line every two to four minutes
            s.nextIdle = now + 120000 + s.rnd.nextInt(120000);
            if (!busy && calm && s.pose == STAND && s.fx == FX_NONE && now - s.lastRare > RARE_GAP && s.rnd.nextFloat() < RARE_CHANCE) rare(s, now);
            else if (!busy && calm && s.pose != SLEEP) say(s, pick(s, IDLE));
        }
    }

    /** A line from {@code lines}, never the one she said last. */
    private static String pick(State s, String[] lines) {
        String l = lines[s.rnd.nextInt(lines.length)];
        if (l.equals(s.line) && lines.length > 1) l = lines[(java.util.Arrays.asList(lines).indexOf(l) + 1 + s.rnd.nextInt(lines.length - 1)) % lines.length];
        return l;
    }

    /** A rare moment: a special line and its effect (with a sound of its own). */
    public static void rare(State s, long now) {
        int i = s.rnd.nextInt(RARE.length);
        s.lastRare = now;
        s.fx = i + 1;
        s.fxAt = now + 700;
        // the storm's bolt lands a few blocks beside her owner
        double a = s.rnd.nextDouble() * Math.PI * 2;
        s.fxX = Math.cos(a) * 3.5;
        s.fxZ = Math.sin(a) * 3.5;
        s.glitch = 0.4f;
        s.glitchPow = 1.6f;
        say(s, RARE[i]);
        CapriVoice.effect(s.fx, audible(s, s.x, s.y, s.z));
    }

    /** A kill: she rises, turns to the victim at {@code vx/vy/vz} and, once they are dust, has something to say. */
    public static void strike(State s, double vx, double vy, double vz, boolean local) {
        long now = System.currentTimeMillis();
        s.killAt = now;
        // a kill wakes her up / gets her off her seat
        if (s.pose != STAND) {
            s.pose = STAND;
            s.nextPose = now + 35000 + s.rnd.nextInt(50000);
        }
        s.tx = vx;
        s.ty = vy;
        s.tz = vz;
        s.local = local;
        s.fx = FX_NONE;
        // not every kill gets a comment
        s.pending = s.rnd.nextFloat() < 0.55f ? pick(s, KILL) : null;
        s.pendingAt = now + 2500;
        s.nextIdle = Math.max(s.nextIdle, now + 45000);
        CapriVoice.laser(audible(s, vx, vy, vz));
    }

    /**
     * Where the laser starts when she was not drawn lately (first person): beside and above the owner's head.
     */
    public static void anchor(State s, double fx, double fy, double fz, float bodyYaw) {
        if (System.currentTimeMillis() - s.handAt < 300) return;
        double yaw = Math.toRadians(bodyYaw);
        s.hand[0] = fx - Math.cos(yaw) * s.side * 0.7;
        s.hand[1] = fy + 1.9;
        s.hand[2] = fz - Math.sin(yaw) * s.side * 0.7;
    }

    public static void setLocal(State s, boolean local) {
        s.local = local;
    }

    private static float audible(State s, double x, double y, double z) {
        if (s.local) return volume;
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        float k = (float) Math.max(0, 1 - Math.sqrt(dx * dx + dy * dy + dz * dz) / 28);
        return volume * k * k;
    }

    /** Shows a line in her bubble, plays her voice and (for your own Capri) writes it to the chat. */
    public static void say(State s, String text) {
        // the "Capri Talks" module: off = a quiet Capri (rare effects still happen, just without words)
        if (!net.slimeclient.cosmetic.Cosmetics.capriTalks) return;
        release(s);
        s.line = text;
        s.lineAt = System.currentTimeMillis();
        String key = key(text);
        s.lineSec = CapriVoice.seconds(key, text);
        s.lineDur = 1.4f + s.lineSec + 2.2f;
        if (net.slimeclient.cosmetic.Cosmetics.capriTalks) {
            try {
                raster(s, text);
            } catch (Throwable e) {
                s.tex = null;
            }
        }
        if (net.slimeclient.cosmetic.Cosmetics.capriTalks) CapriVoice.say(key, text, audible(s, s.x, s.y + H, s.z));
        if (s.local && chat != null && net.slimeclient.cosmetic.Cosmetics.capriTalks) chat.accept("§c§lCAPRI §8» §f" + text);
    }

    /** The recording of a line: k0.. for kill lines, i0.. for idle lines. */
    private static String key(String text) {
        for (int i = 0; i < KILL.length; i++) if (KILL[i].equals(text)) return "k" + i;
        for (int i = 0; i < IDLE.length; i++) if (IDLE[i].equals(text)) return "i" + i;
        for (int i = 0; i < SITS.length; i++) if (SITS[i].equals(text)) return "s" + i;
        for (int i = 0; i < SLEEPS.length; i++) if (SLEEPS[i].equals(text)) return "z" + i;
        for (int i = 0; i < WAKES.length; i++) if (WAKES[i].equals(text)) return "w" + i;
        for (int i = 0; i < RARE.length; i++) if (RARE[i].equals(text)) return "r" + i;
        return null;
    }

    private static void release(State s) {
        if (s.tex != null && NametagFx.release != null) {
            try {
                NametagFx.release.accept(s.tex);
            } catch (Throwable ignored) {
            }
        }
        s.tex = null;
    }

    // ------------------------------------------------------------------ the speech bubble
    private static Font font;

    private static synchronized Font font() {
        if (font == null) {
            try (java.io.InputStream in = CapriPet.class.getResourceAsStream("/assets/slimeclient/fonts/lyrics/kanit.ttf")) {
                font = Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                font = new Font(Font.SANS_SERIF, Font.BOLD, 12);
            }
        }
        return font;
    }

    /** Pixels per block of the bubble. */
    private static final float BPX = 165;

    /**
     * Draws the bubble into one texture of two rows: the bubble with its "CAPRI //" label on top, the line on its own
     * (transparent) below, so the line can be typed out by showing more of it.
     */
    private static void raster(State s, String text) {
        if (NametagFx.upload == null) return;
        Font f = font().deriveFont(Font.PLAIN, 30f), label = font().deriveFont(Font.PLAIN, 15f);
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        float tw = (float) f.getStringBounds(text, pg.getFontRenderContext()).getWidth();
        pg.dispose();
        int pad = 18, w = (int) Math.ceil(tw + pad * 2), h = 86, bubbleH = 70;
        BufferedImage img = new BufferedImage(w, h * 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        // the bubble: dark glass, a red rim with a cut corner, a tail at the bottom toward her
        Path2D body = new Path2D.Float();
        float r = 12, x0 = 2, y0 = 2, x1 = w - 2, y1 = bubbleH;
        body.moveTo(x0 + r, y0);
        body.lineTo(x1 - 16, y0);
        body.lineTo(x1, y0 + 16);
        body.lineTo(x1, y1 - r);
        body.quadTo(x1, y1, x1 - r, y1);
        body.lineTo(w / 2f + 12, y1);
        body.lineTo(w / 2f - 2, h - 3);
        body.lineTo(w / 2f - 6, y1);
        body.lineTo(x0 + r, y1);
        body.quadTo(x0, y1, x0, y1 - r);
        body.lineTo(x0, y0 + r);
        body.quadTo(x0, y0, x0 + r, y0);
        body.closePath();
        g.setColor(new Color(10, 6, 12, 222));
        g.fill(body);
        g.setColor(new Color(255, 40, 90, 60));
        g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(body);
        g.setColor(new Color(255, 45, 95));
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(body);
        // scan lines on the glass
        g.setColor(new Color(255, 255, 255, 10));
        for (int y = 6; y < bubbleH - 2; y += 4) g.fillRect(6, y, w - 12, 1);
        // label: CAPRI // with a green dot
        g.setFont(label);
        g.setColor(new Color(255, 60, 110));
        g.drawString("CAPRI //", pad, 22);
        float lw = (float) label.getStringBounds("CAPRI //", g.getFontRenderContext()).getWidth();
        g.setColor(new Color(60, 230, 140));
        g.fill(new RoundRectangle2D.Float(pad + lw + 6, 13, 6, 6, 6, 6));
        // the line, in the second row: white with a red / green split behind it
        g.setFont(f);
        int base = h + 56;
        g.setColor(new Color(255, 30, 80, 150));
        g.drawString(text, pad - 1.5f, base);
        g.setColor(new Color(40, 255, 150, 110));
        g.drawString(text, pad + 1.5f, base);
        g.setColor(Color.WHITE);
        g.drawString(text, pad, base);
        g.dispose();
        int[] px = img.getRGB(0, 0, w, h * 2, null, 0, w);
        s.tex = NametagFx.upload.apply(new NametagFx.Sheet(px, w, h * 2, w, h * 2, 1, 1, 1, tw));
        s.bw = w;
        s.bh = h;
        s.textX = pad;
        s.textW = tw;
    }

    /** The bubble's texture (the renderer's texture id), or null when she has nothing to say right now. */
    public static Object bubbleTexture(State s) {
        if (s.line == null || s.tex == null) return null;
        if (System.currentTimeMillis() - s.lineAt > s.lineDur * 1000) {
            release(s);
            s.line = null;
            return null;
        }
        return s.tex;
    }

    // ------------------------------------------------------------------ drawing
    private static void quad(List<CompanionModel.Quad> out, double[] c, float[] uv, int color, float nx, float nz) {
        CompanionModel.Quad q = new CompanionModel.Quad();
        for (int i = 0; i < 12; i++) q.pos[i] = (float) c[i];
        System.arraycopy(uv, 0, q.uv, 0, 8);
        q.color = color;
        q.bright = true;
        q.nx = nx;
        q.ny = 0;
        q.nz = nz;
        out.add(q);
    }

    /** A camera-facing square of the white block / glow, tinted. */
    private static void dot(List<CompanionModel.Quad> out, double x, double y, double z, double rxx, double rzz, float size, int color, boolean glow, float nx, float nz) {
        float u0 = glow ? 224 / TW : 0.5f / TW, u1 = glow ? 256 / TW : 3.5f / TW, v0 = glow ? 480 / TH : 0.5f / TH, v1 = glow ? 512 / TH : 3.5f / TH;
        double hx = rxx * size, hz = rzz * size;
        quad(out, new double[]{x - hx, y + size, z - hz, x + hx, y + size, z + hz, x + hx, y - size, z + hz, x - hx, y - size, z - hz},
                new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, color, nx, nz);
    }

    /**
     * Her quads for this frame, relative to the feet {@code fx/fy/fz}; {@code cx/cy/cz} the camera (world blocks).
     * {@code bubble} gets the speech bubble's quads (drawn with {@link #bubbleTexture}).
     */
    public static void quads(State s, float t, double fx, double fy, double fz, double cx, double cy, double cz,
                             List<CompanionModel.Quad> out, List<CompanionModel.Quad> bubble) {
        camX = cx;
        camY = cy;
        camZ = cz;
        long now = System.currentTimeMillis();
        double px = s.x - fx, py = s.y - fy, pz = s.z - fz;
        double fxv = cx - s.x, fzv = cz - s.z, fl = Math.max(1e-4, Math.sqrt(fxv * fxv + fzv * fzv));
        fxv /= fl;
        fzv /= fl;
        // right of the picture as the camera sees it
        double rx = fzv, rz = -fxv;
        float nx = (float) fxv, nz = (float) fzv;
        // which way she faces: the hand out toward the victim during a kill, away from her owner otherwise
        float kill = s.killAt == 0 ? 99 : (now - s.killAt) / 1000f;
        double toX, toZ;
        boolean awayFromOwner;
        if (kill < 2.6f) {
            toX = s.tx - s.x;
            toZ = s.tz - s.z;
            awayFromOwner = false;
        } else {
            toX = -(s.x - (fx));
            toZ = -(s.z - (fz));
            awayFromOwner = true;
        }
        double side = toX * rx + toZ * rz;
        // the hand is drawn pointing to the picture's left: mirror her when the target is on the right
        float goal = (awayFromOwner ? side > 0 : side < 0) ? 1 : -1;
        if (Math.abs(side) < 0.05) goal = s.flip >= 0 ? 1 : -1;
        s.flip += (goal - s.flip) * Math.min(1, 0.12f + (kill < 2.6f ? 0.3f : 0));
        if (Math.abs(s.flip) < 0.08f) s.flip = s.flip < 0 ? -0.08f : 0.08f;
        float roll = s.roll, cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        // rolled axes: right (rx, 0, rz)·cr + up·sr, up·cr − right·sr
        double ax = rx * cr, ay = sr, az = rz * cr, ux = -rx * sr, uy = cr, uz = -rz * sr;
        float gk = s.glitch > 0 ? s.glitchPow * Math.min(1, s.glitch * 6) : 0;
        boolean firing = kill > 0.6f && kill < 2.3f;
        // a soft red glow behind her, stronger while she fires
        float glowA = (0.16f + 0.08f * (float) Math.sin(t * 2.3) + (firing ? 0.35f : 0) + gk * 0.15f) * (s.pose == SLEEP ? 0.6f : 1);
        // the picture this frame: standing, or a frame of sitting / sleeping
        float[] r = rect(s, t);
        float sc = s.scale;
        if (Math.abs(sc - 1) > 0.01f) r = new float[]{r[0], r[1], r[2], r[3], r[4] * sc, r[5] * sc};
        float ph = r[5];
        effects(s, t, now, fx, fy, fz, px, py, pz, rx, rz, ax, ay, az, ux, uy, uz, nx, nz, out);
        double cxp = px + ux * ph * 0.5, cyp = py + uy * ph * 0.5, czp = pz + uz * ph * 0.5;
        dot(out, cxp - fxv * 0.04, cyp, czp - fzv * 0.04, rx, rz, ph * 0.62f, ((int) (clamp(glowA, 0, 1) * 255) << 24) | 0xFF1E46, true, nx, nz);
        // the copy left behind by a blink, fading
        float ghost = (now - s.ghostAt) / 450f;
        if (s.ghostAt != 0 && ghost < 1) {
            int a = (int) ((1 - ghost) * 150);
            strip(out, s.gx - fx, s.gy - fy, s.gz - fz, ax, ay, az, ux, uy, uz, s.flip * (1 + ghost * 0.4f), 0, 1, 0, (a << 24) | 0xFF2050, nx, nz, STAND_RECT);
        }
        // the picture in strips, torn sideways while she glitches, with a red and a green ghost
        for (int i = 0; i < STRIPS; i++) {
            float v0 = i / (float) STRIPS, v1 = (i + 1) / (float) STRIPS;
            float off = 0;
            if (gk > 0) {
                float n = (float) Math.sin(i * 12.9898 + Math.floor(t * 24) * 78.233) * 43758.5453f;
                n = n - (float) Math.floor(n);
                off = n > 0.55f ? (n - 0.55f) * 0.5f * gk * (i % 2 == 0 ? 1 : -1) : 0;
            }
            double ox = rx * off, oz = rz * off;
            if (gk > 0) {
                float split = 0.035f * gk;
                strip(out, px + ox - rx * split, py, pz + oz - rz * split, ax, ay, az, ux, uy, uz, s.flip, v0, v1, 0, 0x90FF1E50, nx, nz, r);
                strip(out, px + ox + rx * split, py, pz + oz + rz * split, ax, ay, az, ux, uy, uz, s.flip, v0, v1, 0, 0x7030FF9A, nx, nz, r);
            }
            strip(out, px + ox, py, pz + oz, ax, ay, az, ux, uy, uz, s.flip, v0, v1, 0.002f, 0xFEFFFFFF, nx, nz, r);
        }
        // her eye lights up (the sit / sleep frames have their own)
        if (s.pose == STAND) {
        double ex = ((EYE_U - SX) / SW - 0.5) * W * s.flip * sc, ey = (1 - (EYE_V - SY) / SH) * H * sc;
        float eyeA = 0.35f + 0.25f * (float) Math.sin(t * 5.1) + (firing ? 0.6f : 0) + (kill < 0.4f ? kill * 1.5f : 0);
        dot(out, px + ax * ex + ux * ey + fxv * 0.01, py + ay * ex + uy * ey, pz + az * ex + uz * ey + fzv * 0.01, rx, rz, 0.06f + (firing ? 0.05f : 0),
                ((int) (clamp(eyeA, 0, 1) * 255) << 24) | 0x5BFFA0, true, nx, nz);
        }
        // the hand: where the laser leaves, charged while she fires
        double hx = ((HAND_U - SX) / SW - 0.5) * W * s.flip * sc, hy = (1 - (HAND_V - SY) / SH) * H * sc;
        double hwx = px + ax * hx + ux * hy, hwy = py + ay * hx + uy * hy, hwz = pz + az * hx + uz * hy;
        s.hand[0] = fx + hwx;
        s.hand[1] = fy + hwy;
        s.hand[2] = fz + hwz;
        s.handAt = now;
        if (kill < 0.8f) {
            // she calls it down: the hand charges, then the laser comes from the sky
            float ch = kill < 0.6f ? kill / 0.6f : 1 - (kill - 0.6f) / 0.2f;
            dot(out, hwx + fxv * 0.02, hwy, hwz + fzv * 0.02, rx, rz, 0.1f + 0.14f * ch + 0.03f * (float) Math.sin(t * 40), ((int) (clamp(ch, 0, 1) * 230) << 24) | 0xFF2244, true, nx, nz);
        }
        // data motes drifting around her
        for (int i = 0; i < 10; i++) {
            float a = t * (0.5f + i * 0.07f) + i * 2.4f, rr = 0.32f + (i % 3) * 0.1f;
            float yy = (float) ((i * 0.37 + t * 0.12 * (1 + i % 2)) % 1.0);
            double mx = Math.cos(a) * rr, mz = Math.sin(a) * rr;
            int col = i % 3 == 0 ? 0x3CFF9A : i % 3 == 1 ? 0xFF2D5A : 0xFFFFFF;
            float ma = (float) Math.sin(yy * Math.PI) * 0.85f;
            dot(out, px + mx, py + 0.15 + yy * ph * 0.9, pz + mz, rx, rz, 0.022f, ((int) (ma * 255) << 24) | col, false, nx, nz);
        }
        // the speech bubble above her head
        if (bubbleTexture(s) != null) {
            float age = (now - s.lineAt) / 1000f, end = s.lineDur - age;
            float pop = age < 0.18f ? 1.1f * vsm(age / 0.18f) : age < 0.3f ? 1.1f - 0.1f * vsm((age - 0.18f) / 0.12f) : 1;
            float fade = clamp(end / 0.35f, 0, 1);
            float bw = s.bw / BPX * pop, bh = s.bh / BPX * pop;
            double bx = px, by = py + (s.pose == STAND ? H * sc : ph * 0.85f) + 0.06, bz = pz;
            int col = ((int) (fade * 255) << 24) | 0xFFFFFF;
            // the bubble (top row of the texture)
            double hxw = bw / 2;
            quad(bubble, new double[]{bx - rx * hxw, by + bh, bz - rz * hxw, bx + rx * hxw, by + bh, bz + rz * hxw,
                    bx + rx * hxw, by, bz + rz * hxw, bx - rx * hxw, by, bz - rz * hxw}, new float[]{0, 0, 1, 0, 1, 0.5f, 0, 0.5f}, col == 0xFFFFFFFF ? 0xFEFFFFFF : col, nx, nz);
            // the line, typed out: show the second row up to the letters said so far
            float typed = clamp(age / Math.max(0.3f, s.lineSec), 0, 1);
            float shownPx = s.textX + s.textW * typed + 4, k = Math.min(1, shownPx / s.bw);
            double l = -hxw, rgt = -hxw + bw * k;
            double ox = fxv * 0.004, oz = fzv * 0.004;
            quad(bubble, new double[]{bx + rx * l + ox, by + bh, bz + rz * l + oz, bx + rx * rgt + ox, by + bh, bz + rz * rgt + oz,
                    bx + rx * rgt + ox, by, bz + rz * rgt + oz, bx + rx * l + ox, by, bz + rz * l + oz}, new float[]{0, 0.5f, k, 0.5f, k, 1, 0, 1}, col == 0xFFFFFFFF ? 0xFEFFFFFF : col, nx, nz);
        }
    }

    /** The rare effects' own pieces: afterimages, clones, the scan ring, the storm's bolt. */
    private static void effects(State s, float t, long now, double fx, double fy, double fz, double px, double py, double pz,
                                double rx, double rz, double ax, double ay, double az, double ux, double uy, double uz,
                                float nx, float nz, List<CompanionModel.Quad> out) {
        if (s.fx == FX_NONE) return;
        float ft = (now - s.fxAt) / 1000f, len = FX_LEN[s.fx];
        if (ft < 0 || ft > len) return;
        float in = vsm(ft / 0.4f) * (1 - vsm((ft - (len - 0.5f)) / 0.5f));
        switch (s.fx) {
            case FX_ORBIT, FX_LOOP -> {
                // red / green afterimages along her path
                for (int k = 1; k <= 4; k++) {
                    float back = k * 0.06f;
                    double a = (s.fx == FX_ORBIT ? (ft - back) * 6.2 + s.side : (ft - back) * 3.4);
                    double gx, gy, gz;
                    if (s.fx == FX_ORBIT) {
                        gx = Math.cos(a) * 1.7;
                        gz = Math.sin(a) * 1.7;
                        gy = 0.9 + Math.sin((ft - back) * 9) * 0.25;
                    } else {
                        float q = (ft - back) / len;
                        double rad = 1.2 + 2.5 * Math.sin(Math.PI * q);
                        gx = Math.cos(a) * rad;
                        gz = Math.sin(a) * rad;
                        gy = 0.55 + 14 * Math.sin(Math.PI * q);
                    }
                    int alpha = (int) (in * (150 - k * 30));
                    strip(out, gx, gy, gz, ax, ay, az, ux, uy, uz, s.flip, 0, 1, 0, (alpha << 24) | (k % 2 == 0 ? 0x30FF9A : 0xFF2050), nx, nz, STAND_RECT);
                }
            }
            case FX_CLONES -> {
                // six copies of her circling her owner, flickering in and out
                for (int k = 0; k < 6; k++) {
                    double a = k * Math.PI / 3 + ft * 1.6;
                    double cx = Math.cos(a) * 2.4, cz = Math.sin(a) * 2.4, cy = 0.5 + Math.sin(ft * 3 + k) * 0.2;
                    float flick = ((int) (ft * 14 + k * 3)) % 7 == 0 ? 0.35f : 1;
                    int alpha = (int) (in * 200 * flick);
                    strip(out, cx + 0.02, cy, cz, ax, ay, az, ux, uy, uz, s.flip, 0, 1, 0, ((alpha / 2) << 24) | 0xFF1E50, nx, nz, STAND_RECT);
                    strip(out, cx, cy, cz, ax, ay, az, ux, uy, uz, s.flip, 0, 1, 0.002f, (alpha << 24) | 0xFFFFFF, nx, nz, STAND_RECT);
                }
            }
            case FX_SCAN -> {
                // a red ring sweeping up and down her owner, a green one just behind it
                float y = (float) (1 - Math.cos(ft * 2.2)) * 1.05f;
                for (int ring = 0; ring < 2; ring++) {
                    float yy = Math.max(0, y - ring * 0.12f);
                    int col = ring == 0 ? 0xFF2A55 : 0x3CFF9A;
                    for (int k = 0; k < 28; k++) {
                        double a = k * Math.PI * 2 / 28 + ft * 2;
                        dot(out, Math.cos(a) * 0.62, yy + 0.05, Math.sin(a) * 0.62, rx, rz, 0.045f, ((int) (in * (ring == 0 ? 230 : 140)) << 24) | col, true, nx, nz);
                    }
                }
            }
            case FX_STORM -> {
                // the bolt from the sky (0.9–1.6 s): a jagged column of glowing dots, a flash on the ground
                float bt = ft - 0.9f;
                if (bt > 0 && bt < 0.7f) {
                    float a = 1 - bt / 0.7f;
                    java.util.Random jr = new java.util.Random((long) (ft * 30));
                    double x = s.fxX, z = s.fxZ;
                    for (int k = 0; k < 60; k++) {
                        double y = 30 - k * 0.5;
                        x += (jr.nextDouble() - 0.5) * 0.35;
                        z += (jr.nextDouble() - 0.5) * 0.35;
                        dot(out, x, y, z, rx, rz, 0.22f, ((int) (a * 200) << 24) | 0xFF1E46, true, nx, nz);
                        dot(out, x, y, z, rx, rz, 0.08f, ((int) (a * 255) << 24) | 0xFFFFFF, false, nx, nz);
                    }
                    dot(out, s.fxX, 0.2, s.fxZ, rx, rz, 1.6f * a + 0.4f, ((int) (a * 220) << 24) | 0xFF2A55, true, nx, nz);
                }
            }
            default -> {
            }
        }
    }

    /** The standing picture: texture x, y, w, h (pixels) and its size in blocks. */
    private static final float[] STAND_RECT = {SX, SY, SW, SH, W, H};

    /** Cell of frame {@code i} of the pose animations (0–14 sitting, 15–29 sleeping): texture x, y (pixels). */
    static int[] cell(int i) {
        if (i < 28) return new int[]{(1 + i % 7) * 256, (i / 7) * 256};
        return new int[]{0, (i - 26) * 256};
    }

    /** What to draw this frame: the standing picture, or the current frame of sitting / sleeping. */
    private static float[] rect(State s, float t) {
        if (s.pose == STAND) return STAND_RECT;
        int f = (int) (t / (s.pose == SIT ? SIT_FRAME : SLEEP_FRAME)) % POSE_FRAMES;
        if (f < 0) f += POSE_FRAMES;
        int[] c = cell(f + (s.pose == SLEEP ? POSE_FRAMES : 0));
        return new float[]{c[0], c[1], 256, 256, CELL, CELL};
    }

    /** One horizontal strip of the picture {@code r} (v0..v1 from the top), {@code flip} -1..1 mirrors it. */
    private static void strip(List<CompanionModel.Quad> out, double px, double py, double pz, double ax, double ay, double az,
                              double ux, double uy, double uz, float flip, float v0, float v1, float lift, int color, float nx, float nz, float[] r) {
        double hw = r[4] / 2 * flip;
        double yTop = (1 - v0) * r[5], yBot = (1 - v1) * r[5];
        float u0 = r[0] / TW, u1 = (r[0] + r[2]) / TW, tv0 = (r[1] + v0 * r[3]) / TH, tv1 = (r[1] + v1 * r[3]) / TH;
        double lx = nx * lift, lz = nz * lift;
        quad(out, new double[]{
                px - ax * hw + ux * yTop + lx, py - ay * hw + uy * yTop, pz - az * hw + uz * yTop + lz,
                px + ax * hw + ux * yTop + lx, py + ay * hw + uy * yTop, pz + az * hw + uz * yTop + lz,
                px + ax * hw + ux * yBot + lx, py + ay * hw + uy * yBot, pz + az * hw + uz * yBot + lz,
                px - ax * hw + ux * yBot + lx, py - ay * hw + uy * yBot, pz - az * hw + uz * yBot + lz},
                new float[]{u0, tv0, u1, tv0, u1, tv1, u0, tv1}, color, nx, nz);
    }

    /**
     * The wardrobe model on the spot (CompanionModel's preview): the picture facing -z, bobbing, in the companion's
     * pixel space mapped by {@code m}.
     */
    public static void preview(float t, Matrix4f m, List<CompanionModel.Quad> out) {
        float h = 20, w = h * SW / SH, bob = (float) Math.sin(t * 1.7) * 0.8f;
        float[] c = {-w / 2, h + bob, 0, w / 2, h + bob, 0, w / 2, bob, 0, -w / 2, bob, 0};
        CompanionModel.Quad q = new CompanionModel.Quad();
        Vector3f p = new Vector3f();
        for (int k = 0; k < 4; k++) {
            m.transformPosition(p.set(c[k * 3], c[k * 3 + 1], c[k * 3 + 2]));
            q.pos[k * 3] = p.x;
            q.pos[k * 3 + 1] = p.y;
            q.pos[k * 3 + 2] = p.z;
        }
        float u0 = SX / TW, u1 = (SX + SW) / TW, v0 = SY / TH, v1 = (SY + SH) / TH;
        System.arraycopy(new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, 0, q.uv, 0, 8);
        q.color = 0xFEFFFFFF;
        q.bright = true;
        q.nz = -1;
        q.ny = 0;
        out.add(q);
    }
}

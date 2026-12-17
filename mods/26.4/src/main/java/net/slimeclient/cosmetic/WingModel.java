package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * Geometry of one hinged wing part, independent of Minecraft's render API (identical in every mod
 * project). Instead of a flat card the part is a curved membrane: anchored at the top bone and both
 * hinges, it billows backwards toward its free lower edge. Solid wings have real thickness (a dense stack of sheets,
 * see {@link #LAYERS}); normals follow the curve so the light rolls across it.
 */
public final class WingModel {
    private WingModel() {}

    public static final class Quad {
        public final float[] pos = new float[12];
        public final float[] uv = new float[8];
        public final float[] nrm = new float[12];
        public int color = 0xFFFFFFFF;
    }

    // ------------------------------------------------------------------ feathered (Nightshade)
    /** Sprite columns of the feather sheet (u0, u1, v1): primaries, secondaries, coverts, small coverts. */
    private static final float[][] SPRITES = {{0, 0.25f, 1}, {0.25f, 0.5f, 104 / 128f}, {0.5f, 0.75f, 56 / 128f}, {0.75f, 1, 40 / 128f}};

    /**
     * A wing part built from single feathers, layered in rows that stand off each other (real depth):
     * long feathers hang from the top bone, shorter coverts lie over them, and on the outer part the
     * primaries fan out toward the tip. Same frame as {@link #part}: x from 0 to side*len, y from top to bottom.
     */
    public static List<Quad> feathered(int side, float len, float top, float bottom, boolean outer, float time) {
        List<Quad> out = new ArrayList<>(40);
        float h = bottom - top, unit = h / 20f; // one model pixel of this wing (mini wings are smaller)
        // everything stands off the closed base layer (the painted wing) by at least half a pixel
        float lift = unit * 0.5f;
        if (outer) {
            // primaries: from just past the hinge, fanning from hanging down to pointing out along the tip
            for (int i = 0; i < 11; i++) {
                float k = i / 10f;
                feather(out, side, len * (0.04f + 0.55f * k), top + unit * (1.2f - k), 6 + k * 64, h * (0.98f + 0.16f * k), unit * 3.4f, 0, lift + unit * (0.08f * i), time, i);
            }
            for (int i = 0; i < 8; i++) {
                float k = i / 7f;
                feather(out, side, len * (0.03f + 0.6f * k), top + unit * 0.5f, 12 + k * 52, h * 0.44f, unit * 3.2f, 2, lift + unit * (1 + 0.08f * i), time, i + 20);
            }
        } else {
            // secondaries hanging from the arm, then two rows of coverts over them
            for (int i = 0; i < 10; i++) {
                float k = i / 9f;
                feather(out, side, len * (0.04f + 0.94f * k), top + unit * (1.6f - k), -4 + k * 10, h * (0.86f + 0.08f * k), unit * 3.6f, 1, lift, time, i + 40);
            }
            for (int i = 0; i < 9; i++) {
                float k = i / 8f;
                feather(out, side, len * (0.03f + 0.95f * k), top + unit * 0.8f, -2 + k * 8, h * 0.47f, unit * 3.3f, 2, lift + unit, time, i + 60);
            }
            for (int i = 0; i < 7; i++) {
                float k = i / 6f;
                feather(out, side, len * (0.05f + 0.92f * k), top, k * 6, h * 0.27f, unit * 3f, 3, lift + unit * 1.9f, time, i + 80);
            }
        }
        return out;
    }

    /**
     * One feather hanging from (x, y): {@code deg} turns it from straight down toward the wing tip; z lifts it
     * off the layer below, and the tip curls back a little more, so the rows really stack in 3D.
     */
    private static void feather(List<Quad> out, int side, float x, float y, float deg, float len, float w, int sprite, float z,
                                float time, int seed) {
        double a = Math.toRadians(deg + Math.sin(time * 2.6f + seed * 1.7f) * 1.6f); // a light ruffle in the air
        float dx = side * (float) Math.sin(a), dy = (float) Math.cos(a), px = dy * w / 2 * side, py = -dx * w / 2 * side;
        float curl = len * 0.12f;
        float[] s = SPRITES[sprite];
        Quad q = new Quad();
        put(q, 0, side * x - px, y - py, z, s[0], 0);
        put(q, 1, side * x + px, y + py, z, s[1], 0);
        put(q, 2, side * x + px + dx * len, y + py + dy * len, z + curl, s[1], s[2]);
        put(q, 3, side * x - px + dx * len, y - py + dy * len, z + curl, s[0], s[2]);
        float n = (float) Math.sqrt(curl * curl + len * len);
        for (int k = 0; k < 4; k++) {
            q.nrm[k * 3] = 0;
            q.nrm[k * 3 + 1] = -curl / n;
            q.nrm[k * 3 + 2] = len / n;
        }
        // deeper rows a little darker, so the layers read apart
        int shade = 255 - (3 - sprite) * 14;
        q.color = 0xFF000000 | (shade << 16) | (shade << 8) | shade;
        out.add(q);
    }

    private static void put(Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x;
        q.pos[k * 3 + 1] = y;
        q.pos[k * 3 + 2] = z;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }

    private static final int NX = 5, NY = 6;
    /**
     * Sheets of a solid wing. The wing's shape comes from the texture's alpha, so its thickness is built as a dense
     * stack: front and back sheets in full colour, the ones between in one even darker tone, so close together that
     * the edge reads as one solid rim (a few sheets with gaps and different shades showed up as grooves).
     */
    private static final int LAYERS = 22;
    /** Dark enough that the texture's veins inside the rim fade into one even edge colour. */
    private static final int RIM = 0xFF3C3C3C;

    /**
     * @param side   -1 right wing, +1 left wing (x runs from 0 to {@code side * len})
     * @param top    y of the top edge, {@code bottom} of the bottom edge (model space, +y is down)
     * @param u0     texture u at x = 0, {@code u1} at the far end
     * @param billow how far the membrane bulges backwards (+z) at its deepest point
     * @param thick  nominal thickness of a solid wing (the sheets sit SHEET_GAP of it apart); sheer wings are a single sheet
     */
    public static List<Quad> part(int side, float len, float top, float bottom, float u0, float u1,
                                  float billow, float thick, boolean sheer) {
        float[] z = new float[(NX + 1) * (NY + 1)], nx = new float[z.length], ny = new float[z.length];
        float h = bottom - top;
        for (int j = 0; j <= NY; j++) {
            for (int i = 0; i <= NX; i++) {
                float a = (float) i / NX, b = (float) j / NY;
                // zero at the root, the hinge and along the top bone, so neighbouring parts meet without a gap
                float sa = (float) Math.sin(Math.PI * a), sb = (float) Math.sin(Math.PI * 0.5 * b);
                z[j * (NX + 1) + i] = billow * sa * sb;
                // surface slope for the normal
                float dzx = billow * (float) (Math.PI * Math.cos(Math.PI * a)) * sb / (side * len);
                float dzy = billow * sa * (float) (Math.PI * 0.5 * Math.cos(Math.PI * 0.5 * b)) / h;
                nx[j * (NX + 1) + i] = -dzx;
                ny[j * (NX + 1) + i] = -dzy;
            }
        }
        List<Quad> out = new ArrayList<>(NX * NY * (sheer ? 1 : LAYERS));
        int layers = sheer ? 1 : LAYERS;
        for (int l = 0; l < layers; l++) {
            float off = layers == 1 ? 0 : (l / (layers - 1f) - 0.5f) * thick;
            // the front sheet faces the player's back (-z), every other sheet faces outward (+z)
            float facing = l == 0 && layers > 1 ? -1 : 1;
            int color = l == 0 || l == layers - 1 ? 0xFFFFFFFF : RIM;
            for (int j = 0; j < NY; j++) {
                for (int i = 0; i < NX; i++) {
                    Quad q = new Quad();
                    q.color = color;
                    int[][] corner = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                    for (int c = 0; c < 4; c++) {
                        int ci = corner[c][0], cj = corner[c][1], k = cj * (NX + 1) + ci;
                        float a = (float) ci / NX, b = (float) cj / NY;
                        q.pos[c * 3] = side * len * a;
                        q.pos[c * 3 + 1] = top + h * b;
                        q.pos[c * 3 + 2] = z[k] + off;
                        q.uv[c * 2] = u0 + (u1 - u0) * a;
                        q.uv[c * 2 + 1] = b;
                        float x = nx[k], y = ny[k], n = (float) Math.sqrt(x * x + y * y + 1);
                        q.nrm[c * 3] = facing * x / n;
                        q.nrm[c * 3 + 1] = facing * y / n;
                        q.nrm[c * 3 + 2] = facing / n;
                    }
                    out.add(q);
                }
            }
        }
        return out;
    }
}

package net.slimeclient.cosmetic;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects Apex meshes for one draw: transformed corners grouped by how they are drawn (solid lit / glowing / see-through /
 * additive) and by texture. The version's renderer submits each batch with the fitting render type. Independent of
 * Minecraft's render API (identical in every mod project).
 */
public final class ApexOut {
    /** Texture index of the player's own skin (the death's ghost body). */
    public static final int SKIN = -2;

    public static final class Batch {
        public final int kind, tex;
        public float[] f = new float[64 * 8];
        public int[] col = new int[64];
        /** Corners (a multiple of 4). */
        public int n;

        Batch(int kind, int tex) {
            this.kind = kind;
            this.tex = tex;
        }

        void add(float x, float y, float z, float u, float v, int c, float nx, float ny, float nz) {
            if (n == col.length) {
                f = java.util.Arrays.copyOf(f, f.length * 2);
                col = java.util.Arrays.copyOf(col, col.length * 2);
            }
            int o = n * 8;
            f[o] = x;
            f[o + 1] = y;
            f[o + 2] = z;
            f[o + 3] = u;
            f[o + 4] = v;
            f[o + 5] = nx;
            f[o + 6] = ny;
            f[o + 7] = nz;
            col[n++] = c;
        }
    }

    public final List<Batch> batches = new ArrayList<>();
    /** Swaps a mesh's texture while it is added (animated textures: a frame for the exported one), null for none. */
    public java.util.function.IntUnaryOperator texMap;

    public Batch batch(int kind, int tex) {
        for (Batch b : batches) if (b.kind == kind && b.tex == tex) return b;
        Batch b = new Batch(kind, tex);
        batches.add(b);
        return b;
    }

    public boolean isEmpty() {
        for (Batch b : batches) if (b.n > 0) return false;
        return true;
    }

    private final Vector3f p = new Vector3f(), nn = new Vector3f();
    private final Matrix3f nm = new Matrix3f();

    /**
     * One mesh through {@code m}. {@code opacity} replaces the mesh's own (see-through and additive meshes fade with it),
     * {@code tint} multiplies every colour (ARGB, -1 for none).
     */
    public void mesh(ApexData.Mesh me, Matrix4f m, float opacity, int tint) {
        if (me.quads == 0 || opacity <= 0.003f) return;
        int kind = me.kind;
        Batch b = batch(kind, texMap == null ? me.tex : texMap.applyAsInt(me.tex));
        m.normal(nm);
        boolean flip = m.determinant3x3() < 0;
        float fade = me.opacity > 0 ? opacity / me.opacity : opacity;
        for (int q = 0; q < me.quads; q++) {
            nm.transform(nn.set(me.n[q * 3], me.n[q * 3 + 1], me.n[q * 3 + 2]));
            if (nn.lengthSquared() > 1e-12f) nn.normalize();
            // only the additive render type culls back faces; the others draw both sides of one winding anyway
            for (int pass = 0; pass < (me.twoSided && kind == ApexData.ADD ? 2 : 1); pass++) {
                for (int i = 0; i < 4; i++) {
                    // mirrored matrices (a scale of -1) and the back side run the corners the other way round
                    int k = (pass == 1) != flip ? 3 - i : i;
                    int o = q * 20 + k * 5;
                    m.transformPosition(p.set(me.v[o], me.v[o + 1], me.v[o + 2]));
                    int c = color(me.c[q * 4 + k], kind, opacity, fade, tint);
                    float s = pass == 1 ? -1 : 1;
                    b.add(p.x, p.y, p.z, me.v[o + 3], me.v[o + 4], c, nn.x * s, nn.y * s, nn.z * s);
                }
            }
        }
    }

    private static int color(int c, int kind, float opacity, float fade, int tint) {
        int a = c >>> 24, r = (c >> 16) & 255, g = (c >> 8) & 255, bl = c & 255;
        if (tint != -1) {
            r = r * ((tint >> 16) & 255) / 255;
            g = g * ((tint >> 8) & 255) / 255;
            bl = bl * (tint & 255) / 255;
            a = a * (tint >>> 24) / 255;
        }
        if (kind == ApexData.ADD) {
            // additive light: the opacity scales the colour itself
            float k = Math.min(1, opacity);
            r = Math.round(r * k);
            g = Math.round(g * k);
            bl = Math.round(bl * k);
            a = 255;
        } else if (kind == ApexData.CLEAR) {
            a = Math.min(255, Math.round(a * fade));
        }
        return (a << 24) | (r << 16) | (g << 8) | bl;
    }

    /** A plain quad (already transformed), e.g. a particle side. */
    public void quad(int kind, int tex, float[] xyz, float[] uv, int c, float nx, float ny, float nz) {
        Batch b = batch(kind, tex);
        for (int i = 0; i < 4; i++) b.add(xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2], uv[i * 2], uv[i * 2 + 1], c, nx, ny, nz);
    }
}

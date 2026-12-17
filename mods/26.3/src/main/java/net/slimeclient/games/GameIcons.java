package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The little animated picture of each game on its card in the Minigames menu. */
public final class GameIcons {
    private GameIcons() {}

    private static final String[] KNIGHT = {"............", ".....##.#...", "....######..", "...#######..", "..####.###..", "..###..###..",
            "......####..", ".....####...", "....#####...", "...######...", "..########..", "............"};
    private static final String[] SLIME = {".############.", "##############", "#l############", "#ll##ww##ww###", "#l###wk##wk###",
            "#####kk##kk###", "##############", "#####dddd#####", "##############", "d############d", ".dddddddddddd."};

    public static void draw(GuiGraphicsExtractor ctx, String id, float x, float y, float w, float h, float t, int color) {
        Gfx.round(ctx, x, y, w, h, 6, Gfx.alpha(color, 0.07f));
        float cx = x + w / 2, cy = y + h / 2, s = Math.min(w, h);
        switch (id) {
            case "tetris" -> {
                float c = s / 6;
                int[] cols = {0xFFC77DFF, 0xFFFF9F43, 0xFF5EF2C8};
                float drop = (t * 0.8f) % 1;
                Gfx.block(ctx, cx - c * 1.5f, cy - c * 2 + drop * c * 1.5f, c, cols[0], 1);
                Gfx.block(ctx, cx - c * 0.5f, cy - c * 2 + drop * c * 1.5f, c, cols[0], 1);
                Gfx.block(ctx, cx + c * 0.5f, cy - c * 2 + drop * c * 1.5f, c, cols[0], 1);
                Gfx.block(ctx, cx - c * 0.5f, cy - c + drop * c * 1.5f, c, cols[0], 1);
                for (int i = 0; i < 4; i++) Gfx.block(ctx, cx - c * 2 + i * c, cy + c * 1.2f, c, i == 3 ? cols[1] : cols[2], 1);
                Gfx.block(ctx, cx + c, cy + c * 0.2f, c, cols[1], 1);
            }
            case "pong", "pongvs" -> {
                float bx = cx + (float) Math.sin(t * 2.2f) * w * 0.32f, by = cy + (float) Math.sin(t * 3.1f) * h * 0.28f;
                Gfx.round(ctx, x + 6, cy - h * 0.18f + (by - cy) * 0.7f, 3, h * 0.36f, 1.5f, 0xFF7CFF6B);
                Gfx.round(ctx, x + w - 9, cy - h * 0.18f + (by - cy) * 0.5f, 3, h * 0.36f, 1.5f, 0xFFFF5D7A);
                for (float d = 3; d < h - 3; d += 6) Gfx.rect(ctx, cx - 0.5f, y + d, 1, 3, 0x334DB8FF);
                Gfx.circle(ctx, bx, by, 2.5f, 0xFFFFFFFF);
            }
            case "flappy" -> {
                Gfx.rect(ctx, x + w * 0.62f, y, w * 0.16f, h * 0.3f, 0xFF6A3FB5);
                Gfx.rect(ctx, x + w * 0.62f, y + h * 0.7f, w * 0.16f, h * 0.3f, 0xFF6A3FB5);
                float py = cy - 6 + (float) Math.sin(t * 5) * 5;
                Gfx.sprite(ctx, SLIME, x + w * 0.22f, py, Math.max(1, s / 30), 0xFF5EDB57, 0xFF1F5C22, 1);
            }
            case "snake" -> {
                float c = s / 7;
                int len = 6;
                for (int i = len - 1; i >= 0; i--) {
                    float ph = t * 3 - i * 0.6f;
                    float sx = cx - c * 2.5f + i * c * 0.9f, sy = cy + (float) Math.sin(ph) * c * 0.8f;
                    Gfx.round(ctx, sx, sy - c / 2, c, c, c * 0.35f, Gfx.mix(0xFF7CFF6B, 0xFF1FA8A0, i / (float) len));
                }
                Gfx.circle(ctx, cx + c * 3, cy - c, c * 0.4f, 0xFF7CFF6B);
            }
            case "stack" -> {
                float lw = w * 0.5f, lh = s / 9;
                for (int i = 0; i < 5; i++) {
                    float off = i == 4 ? (float) Math.sin(t * 2.5f) * w * 0.2f : (i % 2 == 0 ? -1 : 1) * 1.5f;
                    int col = Gfx.hsv((0.05f + i * 0.04f) % 1, 0.55f, 0.95f);
                    float ly = y + h - 6 - (i + 1) * lh;
                    Gfx.rect(ctx, cx - lw / 2 + off + 2, ly - 2, lw, 2, Gfx.shade(col, 1.25f));
                    Gfx.rect(ctx, cx - lw / 2 + off, ly, lw, lh, col);
                }
            }
            case "minesweeper" -> {
                float c = s / 6;
                float ox = cx - c * 2, oy = cy - c * 2;
                int[] nums = {1, 2, 1, 0, 1, 0, 0, 3, 2, 0, 1, 1, 0, 0, 0, 0};
                for (int i = 0; i < 16; i++) {
                    float gx = ox + (i % 4) * c, gy = oy + (i / 4) * c;
                    boolean closed = i == 5 || i == 6 || i == 12 || i == 13;
                    Gfx.round(ctx, gx + 0.5f, gy + 0.5f, c - 1, c - 1, 1.5f, closed ? 0xFF3A4A40 : 0xFF161B18);
                    if (!closed && nums[i] > 0) Gfx.center(ctx, String.valueOf(nums[i]), gx + c / 2, gy + c / 2 - 3, nums[i] == 1 ? 0xFF4DB8FF : nums[i] == 2 ? 0xFF7CFF6B : 0xFFFF5D7A, 0.75f);
                }
                float wave = (float) Math.sin(t * 6) * 0.15f;
                Gfx.rect(ctx, ox + c * 1.3f, oy + c * 1.2f, 1, c * 0.6f, 0xFFE0E0E0);
                Gfx.rect(ctx, ox + c * 1.3f, oy + c * 1.2f, c * (0.36f + wave * 0.2f), c * 0.25f, 0xFFFF5D7A);
            }
            case "tictactoe" -> {
                float c = s / 4.2f, ox = cx - c * 1.5f, oy = cy - c * 1.5f;
                for (int i = 1; i < 3; i++) {
                    Gfx.rect(ctx, ox + i * c - 0.5f, oy + 2, 1, c * 3 - 4, 0xFF4A3C66);
                    Gfx.rect(ctx, ox + 2, oy + i * c - 0.5f, c * 3 - 4, 1, 0xFF4A3C66);
                }
                int step = (int) (t * 1.5f) % 6;
                int[] seq = {4, 0, 8, 2, 6};
                for (int k = 0; k < Math.min(step, 5); k++) {
                    int i = seq[k];
                    float mx = ox + (i % 3) * c + c / 2, my = oy + (i / 3) * c + c / 2;
                    if (k % 2 == 0) {
                        for (int j = -3; j <= 3; j++) {
                            Gfx.rect(ctx, mx + j * c * 0.09f - 1, my + j * c * 0.09f - 1, 2, 2, 0xFF7CFF6B);
                            Gfx.rect(ctx, mx + j * c * 0.09f - 1, my - j * c * 0.09f - 1, 2, 2, 0xFF7CFF6B);
                        }
                    } else Gfx.ring(ctx, mx, my, c * 0.28f, 1.2f, 0xFFFF4DD8);
                }
            }
            case "connect4" -> {
                float c = s / 5.5f, ox = cx - c * 2, oy = cy - c * 1.6f;
                int[][] g = {{-1, -1, -1, -1}, {-1, 1, -1, -1}, {0, 0, 1, -1}, {1, 0, 0, 1}};
                for (int r = 0; r < 4; r++) for (int col = 0; col < 4; col++) {
                    float dx = ox + col * c + c / 2, dy = oy + r * c + c / 2;
                    int v = g[r][col];
                    if (r == 0 && col == 2) {
                        float fall = (t * 1.2f) % 1;
                        Gfx.circle(ctx, dx, oy - c + fall * c * 1.5f, c * 0.38f, 0xFF7CFF6B);
                    }
                    Gfx.ring(ctx, dx, dy, c * 0.45f, 1, 0xFF4458D8);
                    if (v >= 0) Gfx.circle(ctx, dx, dy, c * 0.38f, v == 0 ? 0xFF7CFF6B : 0xFFFF4DD8);
                }
            }
            case "battleship" -> {
                for (int i = 0; i < 4; i++) {
                    float wy = y + h * (0.55f + i * 0.11f);
                    float off = (float) Math.sin(t * 2 + i) * 3;
                    Gfx.round(ctx, x + 4 + off, wy, w - 8, 3, 1.5f, Gfx.alpha(0xFF3FA2FF, 0.25f + i * 0.1f));
                }
                float bob = (float) Math.sin(t * 2) * 1.5f;
                Gfx.round(ctx, cx - w * 0.28f, cy + bob, w * 0.56f, h * 0.16f, h * 0.08f, 0xFF8A99A6);
                Gfx.rect(ctx, cx - w * 0.08f, cy - h * 0.12f + bob, w * 0.16f, h * 0.13f, 0xFFB7C4CE);
                Gfx.rect(ctx, cx + w * 0.02f, cy - h * 0.24f + bob, 2, h * 0.13f, 0xFF6A7682);
                float splash = (t * 0.9f) % 1;
                Gfx.ring(ctx, cx + w * 0.32f, cy + h * 0.22f, 2 + splash * 8, 1, Gfx.alpha(0xFFBFE6FF, 1 - splash));
            }
            case "chess" -> {
                float c = s / 6, ox = cx - c * 2, oy = cy - c * 2;
                for (int i = 0; i < 16; i++) Gfx.rect(ctx, ox + (i % 4) * c, oy + (i / 4) * c, c, c, ((i % 4 + i / 4) & 1) == 0 ? 0xFFD6E4C8 : 0xFF5F8A5B);
                float hop = Math.abs((float) Math.sin(t * 2.5f)) * c * 0.5f;
                Gfx.sprite(ctx, KNIGHT, ox + c * 0.9f, oy + c * 0.8f - hop, c * 2 / 13f, 0xFFF7F1E1, 0xFF2A2620, 1);
            }
            case "reversi" -> {
                float c = s / 6, ox = cx - c * 2, oy = cy - c * 2;
                Gfx.round(ctx, ox - 1, oy - 1, c * 4 + 2, c * 4 + 2, 3, 0xFF1C4A2C);
                int[] g = {-1, 1, 0, -1, 1, 0, 0, 1, 0, 0, 1, -1, -1, 1, -1, -1};
                float flip = (t * 0.9f) % 2, sx = flip < 1 ? Math.abs(1 - 2 * flip) : 1;
                for (int i = 0; i < 16; i++) {
                    if (g[i] < 0) continue;
                    float dx = ox + (i % 4 + 0.5f) * c, dy = oy + (i / 4 + 0.5f) * c, r = c * 0.4f;
                    boolean anim = i == 5;
                    int col = anim && flip < 1 ? (flip < 0.5f ? 0xFFFF4DD8 : 0xFF7CFF6B) : g[i] == 0 ? 0xFF7CFF6B : 0xFFFF4DD8;
                    float k = anim ? sx : 1;
                    Gfx.round(ctx, dx - r * k, dy - r, 2 * r * k, 2 * r, r * k, col);
                }
            }
            case "dots" -> {
                float c = s / 5, ox = cx - c * 1.5f, oy = cy - c * 1.5f;
                Gfx.round(ctx, ox + c * 0.12f, oy + c * 0.12f, c * 0.76f, c * 0.76f, 2, 0x557CFF6B);
                Gfx.round(ctx, ox + c * 1.12f, oy + c * 1.12f, c * 0.76f, c * 0.76f, 2, 0x55FF4DD8);
                int[][] lines = {{0, 0, 1, 0}, {0, 0, 0, 1}, {1, 0, 1, 1}, {0, 1, 1, 1}, {1, 1, 2, 1}, {1, 1, 1, 2}, {2, 1, 2, 2}, {1, 2, 2, 2}, {2, 0, 3, 0}, {0, 2, 0, 3}};
                int shown = (int) (t * 2.5f) % (lines.length + 3);
                for (int k = 0; k < Math.min(shown, lines.length); k++) {
                    int[] l = lines[k];
                    int col = k < 4 ? 0xFF7CFF6B : 0xFFFF4DD8;
                    float x0 = ox + Math.min(l[0], l[2]) * c, y0 = oy + Math.min(l[1], l[3]) * c;
                    if (l[1] == l[3]) Gfx.round(ctx, x0, y0 - 1, c, 2, 1, col);
                    else Gfx.round(ctx, x0 - 1, y0, 2, c, 1, col);
                }
                for (int r = 0; r < 4; r++) for (int q = 0; q < 4; q++) Gfx.circle(ctx, ox + q * c, oy + r * c, 1.6f, 0xFFE6EEE8);
            }
            case "gomoku" -> {
                float c = s / 7, ox = cx - c * 3, oy = cy - c * 3;
                Gfx.round(ctx, ox - 2, oy - 2, c * 6 + 4, c * 6 + 4, 3, 0xFF5C4526);
                for (int k = 0; k <= 6; k++) {
                    Gfx.rect(ctx, ox, oy + k * c - 0.5f, c * 6, 1, 0x70241A0C);
                    Gfx.rect(ctx, ox + k * c - 0.5f, oy, 1, c * 6, 0x70241A0C);
                }
                int[][] st = {{1, 5, 0}, {2, 4, 0}, {3, 3, 0}, {4, 2, 0}, {2, 2, 1}, {3, 2, 1}, {4, 4, 1}, {1, 3, 1}};
                int shown = (int) (t * 2) % 11;
                for (int k = 0; k < Math.min(shown, st.length); k++) Gfx.circle(ctx, ox + st[k][0] * c, oy + st[k][1] * c, c * 0.42f, st[k][2] == 0 ? 0xFF7CFF6B : 0xFFFF4DD8);
                if (shown > st.length) Gfx.circle(ctx, ox + 5 * c, oy + c, c * 0.42f * (1 + 0.15f * (float) Math.sin(t * 9)), 0xFF7CFF6B);
            }
            case "rps" -> {
                String[][] icons = {{"..####..", ".######.", "########", "########", "########", "########", ".######.", "..####.."},
                        {"######..", "#....##.", "#.....##", "#.####.#", "#......#", "#.####.#", "#......#", "########"},
                        {"##....##", "##...##.", ".##.##..", "..###...", "..###...", ".##.##..", "#..#..#.", "##...##."}};
                int k = (int) (t * 1.6f) % 3;
                float px = Math.max(1, s / 22), size = px * 8;
                float bob = (float) Math.sin(t * 8) * 2;
                Gfx.sprite(ctx, icons[k], cx - size - 4, cy - size / 2 + bob, px, 0xFF7CFF6B, 0xFF0B0F0D, 1);
                Gfx.sprite(ctx, icons[(k + 1) % 3], cx + 4, cy - size / 2 - bob, px, 0xFFFF4DD8, 0xFF0B0F0D, 1);
            }
            default -> {}
        }
    }
}

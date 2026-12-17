package net.slimeclient.replay;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.slimeclient.util.UiSound;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/** Your replays (key J): a picture of each, watch, rename, delete, open the folder. */
public final class ReplayListScreen extends Screen {
    private final Screen parent;
    private final List<Entry> entries = new ArrayList<>();
    private float scroll;
    private int confirmDelete = -1, renaming = -1;
    private String renameText = "";
    private final List<float[]> boxes = new ArrayList<>();

    private record Entry(File file, ReplayFile.Meta meta, byte[] thumb, String error) {}

    public ReplayListScreen(Screen parent) {
        super(Component.literal("Replays"));
        this.parent = parent;
    }

    public static File dir() {
        return new File(Minecraft.getInstance().gameDirectory, "replays");
    }

    @Override
    protected void init() {
        entries.clear();
        if (!ReplayRecorder.recording()) {
            int n = ReplayFile.recover(dir());
            if (n > 0) net.slimeclient.util.McCompat.toast(2, "Replay", n + " unfinished recording" + (n == 1 ? "" : "s") + " saved");
        }
        File[] files = dir().listFiles((d, n) -> n.endsWith(ReplayFile.EXT) || n.endsWith(".slreplay"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (File f : files) {
            if (f.getName().endsWith(".slreplay")) {
                ReplayFile.Meta m = new ReplayFile.Meta();
                m.name = f.getName().replace(".slreplay", "");
                m.date = f.lastModified();
                entries.add(new Entry(f, m, null, "Made before 2.32 – can't be watched anymore"));
                continue;
            }
            try {
                ReplayFile.Header h = ReplayFile.header(f);
                String err = h.meta.protocol != 0 && h.meta.protocol != net.minecraft.SharedConstants.getProtocolVersion() ? "Recorded on Minecraft " + h.meta.mc : null;
                entries.add(new Entry(f, h.meta, h.thumb, err));
            } catch (Exception e) {
                ReplayFile.Meta m = new ReplayFile.Meta();
                m.name = f.getName();
                m.date = f.lastModified();
                entries.add(new Entry(f, m, null, "Can't be read"));
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        roundRect(ctx, 0, 0, width, height, 0, 0xC00B100D);
    }

    private float pw() {
        return Math.min(520, width - 40);
    }

    private static final float ROW = 58;

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        super.extractRenderState(ctx);
        boxes.clear();
        float w = pw(), x = (width - w) / 2, y = 20, h = height - 40;
        glass(ctx, x, y, w, h, 12, 1, true);
        text(ctx, "REPLAYS", x + 16, y + 14, ACCENT, 1.3f, true);
        long total = 0;
        for (Entry e : entries) total += e.file.length();
        String sub = Minecraft.getInstance().level != null ? "Watching leaves this world – the replay opens on its own"
                : entries.size() + " replay" + (entries.size() == 1 ? "" : "s") + " · " + size(total) + " · F7 records in game";
        text(ctx, sub, x + 16, y + 30, SUBTEXT, 0.8f, false);
        float listTop = y + 48, listBottom = y + h - 36;
        if (entries.isEmpty()) {
            centeredText(ctx, "No replays yet", x + w / 2, listTop + 40, TEXT, 1.1f, true);
            centeredText(ctx, "Turn on the Replay module and press F7 in game to record one.", x + w / 2, listTop + 58, SUBTEXT, 0.85f, false);
        }
        ctx.enableScissor((int) x, (int) listTop, (int) (x + w), (int) listBottom);
        float ry = listTop - scroll;
        SimpleDateFormat fmt = new SimpleDateFormat("d MMM yyyy, HH:mm");
        for (int i = 0; i < entries.size(); i++, ry += ROW) {
            if (ry + ROW < listTop || ry > listBottom) continue;
            Entry e = entries.get(i);
            ReplayFile.Meta m = e.meta;
            boolean hover = mouseX >= x + 10 && mouseX <= x + w - 10 && mouseY >= ry && mouseY <= ry + ROW - 4 && mouseY >= listTop && mouseY <= listBottom;
            roundRect(ctx, x + 10, ry, w - 20, ROW - 4, 8, hover ? 0x30FFFFFF : 0x16FFFFFF);
            // the picture (16:9)
            float tx = x + 16, ty = ry + 5, tw = 78, th = 44;
            Identifier tex = ReplayThumbs.texture(e.file, e.thumb);
            if (tex != null) texture(ctx, tex, tx, ty, tw, th, 0, 0, ReplayThumbs.W, ReplayThumbs.H, ReplayThumbs.W, ReplayThumbs.H, e.error == null ? 1 : 0.4f);
            else {
                roundRect(ctx, tx, ty, tw, th, 5, alpha(ACCENT, 0.12f));
                roundRect(ctx, tx + tw / 2 - 5, ty + th / 2 - 6, 10, 12, 1, alpha(ACCENT, e.error == null ? 0.8f : 0.3f));
            }
            if (e.error == null && m.duration > 0) {
                String d = ReplayFile.time(m.duration);
                float dw = width(d) * 0.7f + 6;
                roundRect(ctx, tx + tw - dw - 2, ty + th - 11, dw, 9, 3, 0xC0000000);
                text(ctx, d, tx + tw - dw + 1, ty + th - 9.5f, TEXT, 0.7f, false);
            }
            float lx = tx + tw + 10;
            if (renaming == i) {
                roundRect(ctx, lx - 3, ry + 4, w - 200, 14, 4, 0x40FFFFFF);
                String shown = renameText + ((System.currentTimeMillis() / 500) % 2 == 0 ? "_" : "");
                text(ctx, shown, lx, ry + 7, TEXT, 1, true);
            } else text(ctx, title(m), lx, ry + 7, e.error == null ? TEXT : SUBTEXT, 1, true);
            String line = fmt.format(new Date(m.date)) + (m.server.isEmpty() ? "" : " · " + m.server);
            text(ctx, line, lx, ry + 20, SUBTEXT, 0.8f, false);
            String info = e.error != null ? e.error
                    : size(e.file.length()) + (m.players.isEmpty() ? "" : " · " + m.players.size() + " player" + (m.players.size() == 1 ? "" : "s"))
                    + (m.markers.isEmpty() ? "" : " · " + m.markers.size() + " marker" + (m.markers.size() == 1 ? "" : "s")) + (m.mc.isEmpty() ? "" : " · " + m.mc);
            text(ctx, info, lx, ry + 31, e.error != null ? 0xFFFF8A8A : SUBTEXT, 0.75f, false);
            // buttons
            float by = ry + ROW - 4 - 21, bx = x + w - 16;
            bx -= 18;
            boolean sure = confirmDelete == i;
            boolean hd = in(mouseX, mouseY, bx, by, 18, 16);
            roundRect(ctx, bx, by, 18, 16, 5, sure ? 0xFFE0444F : hd ? 0x50FF5A64 : 0x22FFFFFF);
            centeredText(ctx, sure ? "?" : "✕", bx + 9, by + 4, 0xFFFFFFFF, 0.85f, false);
            boxes.add(new float[]{bx, by, 18, 16, i, 1});
            if (e.error == null) {
                bx -= 22;
                boolean hr = in(mouseX, mouseY, bx, by, 18, 16);
                roundRect(ctx, bx, by, 18, 16, 5, renaming == i ? ACCENT : hr ? 0x44FFFFFF : 0x22FFFFFF);
                centeredText(ctx, "✎", bx + 9, by + 4, renaming == i ? 0xFF06210A : TEXT, 0.85f, false);
                boxes.add(new float[]{bx, by, 18, 16, i, 4});
                bx -= 60;
                boolean hw = in(mouseX, mouseY, bx, by, 56, 16);
                roundRect(ctx, bx, by, 56, 16, 6, hw ? ACCENT : ACCENT_DARK);
                centeredText(ctx, "▶ Watch", bx + 28, by + 4, 0xFF06210A, 0.85f, false);
                boxes.add(new float[]{bx, by, 56, 16, i, 0});
            }
        }
        ctx.disableScissor();
        float by = y + h - 28;
        boolean hf = in(mouseX, mouseY, x + 16, by, 100, 18), hc = in(mouseX, mouseY, x + w - 76, by, 60, 18);
        roundRect(ctx, x + 16, by, 100, 18, 6, hf ? 0x44FFFFFF : 0x22FFFFFF);
        centeredText(ctx, "Open folder", x + 66, by + 5, TEXT, 0.85f, false);
        roundRect(ctx, x + w - 76, by, 60, 18, 6, hc ? 0x44FFFFFF : 0x22FFFFFF);
        centeredText(ctx, "Close", x + w - 46, by + 5, TEXT, 0.85f, false);
        boxes.add(new float[]{x + 16, by, 100, 18, -1, 2});
        boxes.add(new float[]{x + w - 76, by, 60, 18, -1, 3});
    }

    private static String title(ReplayFile.Meta m) {
        return m.name.isEmpty() ? "Replay" : m.name.replace('_', ' ');
    }

    private static String size(long bytes) {
        return bytes >= 1 << 20 ? String.format("%.1f MB", bytes / 1048576.0) : Math.max(1, bytes / 1024) + " KB";
    }

    /** The system's file browser (the same on every Minecraft version). */
    private static void openFolder(File dir) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            String[] cmd = os.contains("win") ? new String[]{"explorer", dir.toString()} : os.contains("mac") ? new String[]{"open", dir.toString()} : new String[]{"xdg-open", dir.toString()};
            new ProcessBuilder(cmd).start();
        } catch (Exception ignored) {
        }
    }

    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (float[] b : boxes) {
            if (!in(event.x(), event.y(), b[0], b[1], b[2], b[3])) continue;
            int i = (int) b[4];
            UiSound.play(UiSound.Kind.CLICK);
            switch ((int) b[5]) {
                case 0 -> {
                    finishRename();
                    ReplayPlayer.open(entries.get(i).file);
                }
                case 1 -> {
                    if (confirmDelete == i) {
                        File f = entries.get(i).file;
                        f.delete();
                        new File(f.getParentFile(), f.getName().replace(ReplayFile.EXT, "").replace(".slreplay", "") + ".cam.json").delete();
                        confirmDelete = -1;
                        init();
                    } else confirmDelete = i;
                }
                case 2 -> {
                    dir().mkdirs();
                    openFolder(dir());
                }
                case 4 -> {
                    if (renaming == i) finishRename();
                    else {
                        finishRename();
                        renaming = i;
                        renameText = title(entries.get(i).meta);
                    }
                }
                default -> onClose();
            }
            return true;
        }
        confirmDelete = -1;
        finishRename();
        return super.mouseClicked(event, doubleClick);
    }

    /** A new name: in the replay and as the file name. */
    private void finishRename() {
        if (renaming < 0 || renaming >= entries.size()) {
            renaming = -1;
            return;
        }
        Entry e = entries.get(renaming);
        renaming = -1;
        String name = renameText.trim().replaceAll("[\\\\/:*?\"<>|]", "");
        if (name.isEmpty() || name.equals(title(e.meta))) return;
        try {
            e.meta.name = name;
            ReplayFile.rewriteMeta(e.file, e.meta);
            File to = new File(e.file.getParentFile(), name + ReplayFile.EXT);
            if (!to.exists() && e.file.renameTo(to)) {
                File cam = new File(e.file.getParentFile(), e.file.getName().replace(ReplayFile.EXT, "") + ".cam.json");
                if (cam.exists()) cam.renameTo(new File(e.file.getParentFile(), name + ".cam.json"));
            }
        } catch (Exception ex) {
            net.slimeclient.util.McCompat.toast(2, "Replay", "Couldn't rename it");
        }
        init();
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (renaming < 0) return false;
        char c = (char) event.codepoint();
        if (c >= 32 && renameText.length() < 40) renameText += c;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (renaming >= 0) {
            switch (event.key()) {
                case InputConstants.KEY_BACKSPACE -> {
                    if (!renameText.isEmpty()) renameText = renameText.substring(0, renameText.length() - 1);
                }
                case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> finishRename();
                case InputConstants.KEY_ESCAPE -> renaming = -1;
                default -> {}
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        float max = Math.max(0, entries.size() * ROW - (height - 40 - 84));
        scroll = Math.max(0, Math.min(max, scroll - (float) vertical * 24));
        return true;
    }

    @Override
    public void onClose() {
        net.slimeclient.util.McCompat.setScreen(parent);
    }
}

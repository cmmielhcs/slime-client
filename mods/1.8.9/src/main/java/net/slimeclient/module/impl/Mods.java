package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.Setting;
import net.slimeclient.util.Draw;
import org.lwjgl.input.Keyboard;

/** Render and player modules for 1.8.9. */
public final class Mods {
    private Mods() {}

    public static final class ToggleSprint extends Module {
        public ToggleSprint() {
            super("Toggle Sprint", "Sprints for you whenever you walk forward.", Category.PLAYER, true);
        }

        @Override
        public void onTick() {
            if (mc.player == null || mc.currentScreen != null) return;
            if (mc.options.forwardKey.isPressed() && !mc.player.isSneaking() && !mc.player.horizontalCollision
                    && mc.player.getHungerManager().getFoodLevel() > 6) mc.player.setSprinting(true);
        }
    }

    public static final class Zoom extends Module {
        public final Setting.Num factor = add(new Setting.Num("Zoom", 4, 2, 10, 0.5, "x"));
        public final Setting.Bool scroll = add(new Setting.Bool("Scroll to Zoom", true));
        public final Setting.Bool smooth = add(new Setting.Bool("Smooth", true));
        public final Setting.Bool cinematic = add(new Setting.Bool("Smooth Camera", false));
        private float current = 1, extra = 1;
        private boolean wasCinematic, zooming;

        public Zoom() {
            super("Zoom", "Hold C to zoom in like OptiFine; scroll while zooming to change how far.", Category.RENDER, true);
        }

        public boolean held() {
            return isEnabled() && mc.currentScreen == null && Keyboard.isKeyDown(Keyboard.KEY_C);
        }

        @Override
        public void onFrame() {
            boolean h = held();
            if (h && !zooming) {
                extra = 1;
                wasCinematic = mc.options.smoothCameraEnabled;
                if (cinematic.on()) mc.options.smoothCameraEnabled = true;
            }
            if (!h && zooming) {
                mc.options.smoothCameraEnabled = wasCinematic;
            }
            zooming = h;
            if (h && scroll.on()) {
                int d = org.lwjgl.input.Mouse.getDWheel();
                if (d != 0) extra = Math.max(0.5f, Math.min(4, extra * (d > 0 ? 1.15f : 1 / 1.15f)));
            }
            float target = h ? factor.f() * extra : 1;
            current = smooth.on() ? current + (target - current) * 0.25f : target;
        }

        public float apply(float fov) {
            return fov / Math.max(1, current);
        }
    }

    public static final class Fullbright extends Module {
        private float old = 0.5f;

        public Fullbright() {
            super("Fullbright", "See in the dark: brightness all the way up.", Category.RENDER, false);
        }

        @Override
        public void onEnable() {
            old = mc.options.gamma;
            mc.options.gamma = 100;
        }

        @Override
        public void onDisable() {
            mc.options.gamma = old > 1 ? 1 : old;
        }

        @Override
        public void onTick() {
            mc.options.gamma = 100;
        }
    }

    public static final class TimeChanger extends Module {
        public final Setting.Num time = add(new Setting.Num("Time", 6000, 0, 24000, 250, ""));

        public TimeChanger() {
            super("Time Changer", "Sets the time of day you see (only for you).", Category.RENDER, false);
        }
    }

    public static final class ClearWeather extends Module {
        public ClearWeather() {
            super("Clear Weather", "No rain or thunder for you, ever.", Category.RENDER, false);
        }
    }

    public static final class NoHurtCam extends Module {
        public NoHurtCam() {
            super("No Hurt Cam", "The camera no longer shakes when you take damage.", Category.RENDER, false);
        }
    }

    public static final class HitColor extends Module {
        public final Setting.Bool off = add(new Setting.Bool("Turn Off Flash", false));
        public final Setting.Color color = add(new Setting.Color("Color", 0xFF7CFF6B));
        public final Setting.Num strength = add(new Setting.Num("Strength", 30, 5, 100, 5, "%"));
        public final Setting.Bool mobs = add(new Setting.Bool("Mobs Too", false));

        public HitColor() {
            super("Hit Color", "Changes the red flash on hit players to any colour, or turns it off.", Category.RENDER, false);
        }
    }

    public static final class LowFire extends Module {        public final Setting.Num lower = add(new Setting.Num("Lower By", 0.3, 0, 0.6, 0.05, ""));

        public LowFire() {
            super("Low Fire", "The fire on your screen sits lower so you can see.", Category.RENDER, false);
        }
    }

    public static final class Crosshair extends Module {
        public final Setting.Choice style = add(new Setting.Choice("Style", "Cross", "Cross", "Dot", "Circle", "Plus Dot"));
        public final Setting.Num size = add(new Setting.Num("Size", 5, 2, 12, 1, ""));
        public final Setting.Num gap = add(new Setting.Num("Gap", 2, 0, 6, 1, ""));
        public final Setting.Num thickness = add(new Setting.Num("Thickness", 1, 1, 3, 1, ""));
        public final Setting.Color color = add(new Setting.Color("Color", 0xFF7CFF6B));
        public final Setting.Bool outline = add(new Setting.Bool("Outline", true));

        public Crosshair() {
            super("Crosshair", "Your own crosshair: style, size, gap and colour.", Category.RENDER, false);
        }

        public void draw(int cx, int cy) {
            int c = color.argb(), s = (int) Math.round(size.get()), g = (int) Math.round(gap.get()), t = (int) Math.round(thickness.get());
            int o = 0xFF000000;
            String st = style.get();
            if (st.equals("Cross") || st.equals("Plus Dot")) {
                bar(cx - t / 2f, cy - g - s, t, s, c, o);
                bar(cx - t / 2f, cy + g + (t % 2 == 0 ? 0 : 1), t, s, c, o);
                bar(cx - g - s, cy - t / 2f, s, t, c, o);
                bar(cx + g + (t % 2 == 0 ? 0 : 1), cy - t / 2f, s, t, c, o);
            }
            if (st.equals("Dot") || st.equals("Plus Dot")) bar(cx - t / 2f, cy - t / 2f, t + 1, t + 1, c, o);
            if (st.equals("Circle")) {
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI * 2 / 24;
                    bar((float) (cx + Math.cos(a) * (s + g)) - 0.5f, (float) (cy + Math.sin(a) * (s + g)) - 0.5f, 1, 1, c, 0);
                }
            }
        }

        private void bar(float x, float y, float w, float h, int c, int o) {
            if (outline.on() && o != 0) Draw.rect(x - 1, y - 1, w + 2, h + 2, Draw.alpha(o, 0.6f));
            Draw.rect(x, y, w, h, c);
        }
    }

    public static final class Theme extends Module {
        public final Setting.Color accent = add(new Setting.Color("Accent", 0xFF7CFF6B));

        public Theme() {
            super("Client Theme", "The colour of the Slime menus.", Category.RENDER, true);
        }

        public void apply() {
            int acc = isEnabled() ? accent.argb() | 0xFF000000 : 0xFF7CFF6B;
            Draw.ACCENT = acc;
            Draw.ACCENT_DARK = Draw.lerp(acc, 0xFF000000, 0.38f);
        }

        @Override
        public void onTick() {
            apply();
        }

        @Override
        public void onDisable() {
            apply();
        }
    }
}

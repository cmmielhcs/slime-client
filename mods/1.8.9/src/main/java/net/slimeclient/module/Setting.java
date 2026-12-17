package net.slimeclient.module;

/** A module option shown in the click GUI and saved in the config. */
public abstract class Setting<T> {
    public final String name;
    protected T value;
    public final T def;

    protected Setting(String name, T def) {
        this.name = name;
        this.def = def;
        this.value = def;
    }

    public T get() {
        return value;
    }

    public void set(T v) {
        value = v;
    }

    public static final class Bool extends Setting<Boolean> {
        public float anim;

        public Bool(String name, boolean def) {
            super(name, def);
        }

        public boolean on() {
            return value;
        }
    }

    public static final class Num extends Setting<Double> {
        public final double min, max, step;
        public final String unit;

        public Num(String name, double def, double min, double max, double step, String unit) {
            super(name, def);
            this.min = min;
            this.max = max;
            this.step = step;
            this.unit = unit;
        }

        @Override
        public void set(Double v) {
            double s = Math.round((v - min) / step) * step + min;
            value = Math.max(min, Math.min(max, s));
        }

        public float f() {
            return value.floatValue();
        }

        public String text() {
            return (step >= 1 ? String.valueOf(Math.round(value)) : String.format(java.util.Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", value)) + unit;
        }
    }

    public static final class Choice extends Setting<String> {
        public final String[] options;

        public Choice(String name, String def, String... options) {
            super(name, def);
            this.options = options;
        }

        public boolean is(String s) {
            return value.equals(s);
        }

        public void next(int dir) {
            int i = 0;
            for (int k = 0; k < options.length; k++) if (options[k].equals(value)) i = k;
            value = options[((i + dir) % options.length + options.length) % options.length];
        }
    }

    /** A colour picked by hue (0..1); {@code rainbow} cycles through all colours. */
    public static final class Color extends Setting<Integer> {
        public boolean rainbow;

        public Color(String name, int def) {
            super(name, def);
        }

        public int argb() {
            return rainbow ? net.slimeclient.util.Draw.chroma(0) : value;
        }

        public float hue() {
            float[] hsb = java.awt.Color.RGBtoHSB((value >> 16) & 255, (value >> 8) & 255, value & 255, null);
            return hsb[0];
        }

        public void setHue(float h) {
            value = 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.7f, 1f);
        }
    }
}

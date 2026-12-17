package net.slimeclient.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.slimeclient.util.Anim;

public abstract class Setting<T> {
    public final String name;
    protected T value;
    public final Anim anim = new Anim(0, 16);

    protected Setting(String name, T value) {
        this.name = name;
        this.value = value;
    }

    public T get() {
        return value;
    }

    public void set(T value) {
        this.value = value;
    }

    public abstract JsonElement toJson();

    public abstract void fromJson(JsonElement e);

    public static final class Bool extends Setting<Boolean> {
        public Bool(String name, boolean value) {
            super(name, value);
            anim.snap(value ? 1 : 0);
        }

        public boolean on() {
            return value;
        }

        public void toggle() {
            value = !value;
        }

        @Override
        public JsonElement toJson() {
            return new JsonPrimitive(value);
        }

        @Override
        public void fromJson(JsonElement e) {
            value = e.getAsBoolean();
            anim.snap(value ? 1 : 0);
        }
    }

    /** Something the settings panel can drag along a bar (0..1). */
    public interface Slidable {
        void setFromPercent(double p);

        double percent();
    }

    /** A choice from a fixed list of options, shown as chips. */
    public static final class Choice extends Setting<String> {
        public final String[] options;
        /** Rows of chips in the settings panel. */
        public int rows = 1;
        /** The options are font names, each written in its own font. */
        public boolean fontNames;

        public Choice(String name, String value, String... options) {
            super(name, value);
            this.options = options;
        }

        public boolean is(String option) {
            return value.equals(option);
        }

        public int index() {
            for (int i = 0; i < options.length; i++) if (options[i].equals(value)) return i;
            return 0;
        }

        @Override
        public JsonElement toJson() {
            return new JsonPrimitive(value);
        }

        @Override
        public void fromJson(JsonElement e) {
            String v = e.getAsString();
            for (String o : options) if (o.equals(v)) value = v;
        }
    }

    /**
     * A colour with opacity, picked with hue / saturation / brightness / opacity bars, or cycling through the rainbow.
     * Stored as {"color": "#AARRGGBB", "rainbow": bool}.
     */
    public static final class Color extends Setting<Integer> {
        public final boolean hasAlpha;
        public boolean rainbow;
        /** The picker in the settings panel is open. */
        public boolean expanded;
        public final Anim open = new Anim(0, 14);
        private float h, s, v, a;
        private final Slidable[] channels = new Slidable[4];

        public Color(String name, int argb) {
            this(name, argb, false);
        }

        public Color(String name, int argb, boolean hasAlpha) {
            super(name, argb);
            this.hasAlpha = hasAlpha;
            fromArgb(argb);
            for (int i = 0; i < 4; i++) {
                int k = i;
                channels[i] = new Slidable() {
                    @Override
                    public void setFromPercent(double p) {
                        float f = (float) Math.max(0, Math.min(1, p));
                        switch (k) {
                            case 0 -> h = f;
                            case 1 -> s = f;
                            case 2 -> v = f;
                            default -> a = f;
                        }
                        rainbow = false;
                        update();
                    }

                    @Override
                    public double percent() {
                        return switch (k) {
                            case 0 -> h;
                            case 1 -> s;
                            case 2 -> v;
                            default -> a;
                        };
                    }
                };
            }
        }

        private void fromArgb(int argb) {
            float[] hsb = java.awt.Color.RGBtoHSB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, null);
            h = hsb[0];
            s = hsb[1];
            v = hsb[2];
            a = ((argb >>> 24) & 255) / 255f;
        }

        private void update() {
            value = ((Math.round(a * 255) & 255) << 24) | (java.awt.Color.HSBtoRGB(h, s, v) & 0xFFFFFF);
        }

        /** The colour now (cycling when rainbow is on); {@code offset} shifts the rainbow phase. */
        public int argb(float offset) {
            if (!rainbow) return value;
            float hue = ((System.currentTimeMillis() % 4000L) / 4000f + offset) % 1f;
            return (value & 0xFF000000) | (java.awt.Color.HSBtoRGB(hue, Math.max(0.45f, s), Math.max(0.8f, v)) & 0xFFFFFF);
        }

        public int argb() {
            return argb(0);
        }

        /** Red, green, blue, alpha as 0..1. */
        public float[] rgba() {
            int c = argb();
            return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, ((c >>> 24) & 255) / 255f};
        }

        public Slidable channel(int i) {
            return channels[i];
        }

        /** The hue bar's colour at {@code p}, and the other bars' ends, for drawing the picker. */
        public int hueAt(float p) {
            return 0xFF000000 | java.awt.Color.HSBtoRGB(p, 1, 1);
        }

        public int with(float hh, float ss, float vv) {
            return 0xFF000000 | java.awt.Color.HSBtoRGB(hh, ss, vv);
        }

        public float hue() {
            return h;
        }

        public float sat() {
            return s;
        }

        public float bri() {
            return v;
        }

        @Override
        public void set(Integer argb) {
            value = argb;
            rainbow = false;
            fromArgb(argb);
        }

        @Override
        public JsonElement toJson() {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("color", String.format("#%08X", value));
            o.addProperty("rainbow", rainbow);
            return o;
        }

        @Override
        public void fromJson(JsonElement e) {
            try {
                String c = e.isJsonObject() ? e.getAsJsonObject().get("color").getAsString() : e.getAsString();
                int argb = (int) Long.parseLong(c.substring(1), 16);
                if (c.length() == 7) argb |= 0xFF000000;
                value = argb;
                fromArgb(argb);
                rainbow = e.isJsonObject() && e.getAsJsonObject().has("rainbow") && e.getAsJsonObject().get("rainbow").getAsBoolean();
            } catch (Exception ignored) {
                // keep the default
            }
        }
    }

    /** A free choice of items (their ids, "minecraft:diamond"), picked one by one in the item picker. */
    public static final class Items extends Setting<java.util.LinkedHashSet<String>> {
        /** What the item picker says about this list, and its quick picks ({label, item ids without "minecraft:"…}). */
        public String pickerTitle = "Item Highlight", pickerHint = "click an item to highlight it, click again to remove it";
        public String[][] presets = {};

        public Items(String name, String... ids) {
            super(name, new java.util.LinkedHashSet<>(java.util.List.of(ids)));
        }

        public Items picker(String title, String hint, String[][] presets) {
            this.pickerTitle = title;
            this.pickerHint = hint;
            this.presets = presets;
            return this;
        }

        public boolean has(String id) {
            return value.contains(id);
        }

        public void toggle(String id) {
            if (!value.remove(id)) value.add(id);
        }

        @Override
        public JsonElement toJson() {
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            for (String id : value) a.add(id);
            return a;
        }

        @Override
        public void fromJson(JsonElement e) {
            if (!e.isJsonArray()) return;
            value.clear();
            for (JsonElement el : e.getAsJsonArray()) value.add(el.getAsString());
        }
    }

    /** A list of words or phrases you type in (chat filters), edited in the word list screen. */
    public static final class Words extends Setting<java.util.List<String>> {
        public final String hint;

        public Words(String name, String hint, String... words) {
            super(name, new java.util.ArrayList<>(java.util.List.of(words)));
            this.hint = hint;
        }

        @Override
        public JsonElement toJson() {
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            for (String w : value) a.add(w);
            return a;
        }

        @Override
        public void fromJson(JsonElement e) {
            if (!e.isJsonArray()) return;
            value.clear();
            for (JsonElement el : e.getAsJsonArray()) {
                String w = el.getAsString().trim();
                if (!w.isEmpty() && !value.contains(w)) value.add(w);
            }
        }
    }

    public static final class Number extends Setting<Double> implements Slidable {
        public final double min, max, step;
        public final String suffix;

        public Number(String name, double value, double min, double max, double step, String suffix) {
            super(name, value);
            this.min = min;
            this.max = max;
            this.step = step;
            this.suffix = suffix;
        }

        public float f() {
            return value.floatValue();
        }

        public void setFromPercent(double p) {
            double v = min + (max - min) * Math.max(0, Math.min(1, p));
            value = Math.round(v / step) * step;
        }

        public double percent() {
            return (value - min) / (max - min);
        }

        public String display() {
            String s = step >= 1 ? String.valueOf((int) Math.round(value)) : String.format(java.util.Locale.ROOT, "%.1f", value);
            return s + suffix;
        }

        @Override
        public JsonElement toJson() {
            return new JsonPrimitive(value);
        }

        @Override
        public void fromJson(JsonElement e) {
            value = Math.max(min, Math.min(max, e.getAsDouble()));
        }
    }
}

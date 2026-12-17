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

    public static final class Number extends Setting<Double> {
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

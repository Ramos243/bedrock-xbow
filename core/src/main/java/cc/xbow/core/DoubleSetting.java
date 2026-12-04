package cc.xbow.core;

public final class DoubleSetting extends Setting {
    public final double min, max, step;
    private double value;
    public DoubleSetting(String name, double min, double max, double def, double step) {
        super(name); this.min = min; this.max = max; this.step = step; this.value = def;
    }
    public double getValue() { return value; }
    public void set(double v) {
        v = Math.max(min, Math.min(max, v));
        if (step > 0) v = Math.round(v / step) * step;
        value = Math.max(min, Math.min(max, v));
    }
}

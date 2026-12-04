package cc.xbow.core;

public final class BooleanSetting extends Setting {
    private boolean on;
    public BooleanSetting(String name, boolean def) { super(name); this.on = def; }
    public boolean isOn() { return on; }
    public void set(boolean v) { on = v; }
    public void toggle() { on = !on; }
}

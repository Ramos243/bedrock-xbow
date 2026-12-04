package cc.xbow.core;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
    public final String name, description;
    protected final List<Setting> settings = new ArrayList<>();
    private boolean enabled;

    protected Module(String name, String description) { this.name = name; this.description = description; }
    public List<Setting> settings() { return settings; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean e) {
        if (e == enabled) return;
        enabled = e;
        if (e) onEnable(); else onDisable();
    }
    public void toggle() { setEnabled(!enabled); }
    protected void onEnable() {}
    protected void onDisable() {}
    public abstract void onTick(GameApi game);
    protected <T extends Setting> T add(T s) { settings.add(s); return s; }
}

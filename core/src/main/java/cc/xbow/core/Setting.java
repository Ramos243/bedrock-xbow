package cc.xbow.core;

import java.util.function.BooleanSupplier;

public abstract class Setting {
    public final String name;
    private BooleanSupplier visible = () -> true;
    protected Setting(String name) { this.name = name; }
    public boolean isVisible() { return visible.getAsBoolean(); }
    public Setting visibleWhen(BooleanSupplier v) { this.visible = v; return this; }
}

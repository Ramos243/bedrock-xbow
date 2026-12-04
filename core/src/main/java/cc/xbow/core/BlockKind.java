package cc.xbow.core;

public enum BlockKind {
    AIR, RAIL, SLAB, WOOD, FIRE, LAVA, SOLID, OTHER;

    public boolean replaceable() { return this == AIR || this == FIRE; }
    public boolean solid() { return this == SOLID || this == WOOD || this == SLAB; }
}

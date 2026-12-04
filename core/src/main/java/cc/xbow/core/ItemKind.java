package cc.xbow.core;

public enum ItemKind {
    NONE, RAIL, TNT_MINECART, WOODEN_SLAB, WOOD_BLOCK, FLINT_AND_STEEL, FIRE_CHARGE, LAVA_BUCKET,
    BUCKET, CROSSBOW_LOADED, CROSSBOW_EMPTY, OTHER;

    public boolean isRail() { return this == RAIL; }
    public boolean isIgnitor() { return this == FLINT_AND_STEEL || this == FIRE_CHARGE || this == LAVA_BUCKET; }
}

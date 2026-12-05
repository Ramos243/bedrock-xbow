package cc.xbow.client;

import cc.xbow.core.*;

final class NativeGameApi implements GameApi {
    private static final ItemKind[] ITEMS = ItemKind.values();
    private static final BlockKind[] BLOCKS = BlockKind.values();
    private static final Face[] FACES = Face.values();
    private final ItemKind[] hotbarCache = new ItemKind[9];

    @Override public boolean ready() { return NativeBridge.nReady(); }
    @Override public boolean alive() { return NativeBridge.nAlive(); }
    @Override public boolean screenOpen() { return NativeBridge.nScreenOpen(); }
    @Override public long tick() { return NativeBridge.nTick(); }

    @Override public Vec3 eye() { float[] v = NativeBridge.nEye(); return new Vec3(v[0], v[1], v[2]); }
    @Override public Vec3 feet() { float[] v = NativeBridge.nFeet(); return new Vec3(v[0], v[1], v[2]); }
    @Override public float yaw() { return NativeBridge.nYaw(); }
    @Override public float pitch() { return NativeBridge.nPitch(); }

    @Override public Hit crosshair() {
        int[] h = NativeBridge.nCrosshair();
        if (h == null || h.length < 4 || h[3] < 0 || h[3] >= FACES.length) return null;
        return new Hit(new BlockPos(h[0], h[1], h[2]), FACES[h[3]]);
    }

    @Override public ItemKind[] hotbar() {
        int[] k = NativeBridge.nHotbar();
        for (int i = 0; i < 9; i++) {
            int v = (k != null && i < k.length) ? k[i] : 0;
            hotbarCache[i] = (v >= 0 && v < ITEMS.length) ? ITEMS[v] : ItemKind.NONE;
        }
        return hotbarCache;
    }

    @Override public int selectedSlot() { return NativeBridge.nSelectedSlot(); }
    @Override public void selectSlot(int slot) { NativeBridge.nSelectSlot(slot); }

    @Override public BlockKind blockAt(BlockPos p) {
        int v = NativeBridge.nBlockAt(p.x(), p.y(), p.z());
        return (v >= 0 && v < BLOCKS.length) ? BLOCKS[v] : BlockKind.OTHER;
    }
    @Override public boolean tntCartAt(BlockPos p) { return NativeBridge.nTntCartAt(p.x(), p.y(), p.z()); }

    @Override public void setRotation(float yaw, float pitch, boolean silent) { NativeBridge.nSetRotation(yaw, pitch, silent); }
    @Override public boolean useOnBlock(BlockPos pos, Face face) { return NativeBridge.nUseOnBlock(pos.x(), pos.y(), pos.z(), face.ordinal()); }
    @Override public boolean useItem() { return NativeBridge.nUseItem(); }
    @Override public boolean isUsingItem() { return NativeBridge.nIsUsingItem(); }
}

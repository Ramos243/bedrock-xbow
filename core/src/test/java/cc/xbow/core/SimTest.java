package cc.xbow.core;

import java.util.HashMap;
import java.util.Map;

public class SimTest {
    static class FakeGame implements GameApi {
        long t = 0; Vec3 eye = new Vec3(0.5, 1.62, 0.5); float yaw, pitch;
        int sel = 0; boolean shot;
        ItemKind[] hb = {ItemKind.RAIL, ItemKind.TNT_MINECART, ItemKind.WOODEN_SLAB, ItemKind.WOOD_BLOCK,
                ItemKind.FLINT_AND_STEEL, ItemKind.CROSSBOW_LOADED, ItemKind.NONE, ItemKind.NONE, ItemKind.NONE};
        Map<BlockPos, BlockKind> w = new HashMap<>();
        BlockPos cart; Hit cross;
        FakeGame() { for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) w.put(new BlockPos(x, -1, z), BlockKind.SOLID); }
        public boolean ready() { return true; } public boolean alive() { return true; } public boolean screenOpen() { return false; }
        public long tick() { return t; } public Vec3 eye() { return eye; } public float yaw() { return yaw; } public float pitch() { return pitch; }
        public Vec3 feet() { return new Vec3(0.5, 0, 0.5); }
        public Hit crosshair() { return cross; } public ItemKind[] hotbar() { return hb; }
        public int selectedSlot() { return sel; } public void selectSlot(int s) { sel = s; }
        public BlockKind blockAt(BlockPos p) { return w.getOrDefault(p, BlockKind.AIR); }
        public boolean tntCartAt(BlockPos p) { return p.equals(cart); }
        public void setRotation(float y, float p, boolean silent) { yaw = y; pitch = p; }
        public boolean useOnBlock(BlockPos pos, Face face) {
            BlockPos tgt = pos.offset(face);
            switch (hb[sel]) {
                case RAIL -> w.put(tgt, BlockKind.RAIL);
                case TNT_MINECART -> cart = pos;
                case WOODEN_SLAB -> w.put(tgt, BlockKind.SLAB);
                case WOOD_BLOCK -> w.put(tgt, BlockKind.WOOD);
                case FLINT_AND_STEEL -> w.put(tgt, BlockKind.FIRE);
                default -> { return false; }
            }
            return true;
        }
        public boolean useItem() { if (hb[sel] == ItemKind.CROSSBOW_LOADED) { shot = true; hb[sel] = ItemKind.CROSSBOW_EMPTY; return true; } return false; }
        public boolean isUsingItem() { return false; }
    }

    static void check(boolean c, String m) { if (!c) { System.out.println("FAIL: " + m); System.exit(1); } System.out.println("ok: " + m); }

    public static void main(String[] a) {
        FakeGame g = new FakeGame();
        XbowCartModule m = new XbowCartModule();
        m.debug.set(true);
        m.log = System.out::println;
        m.setEnabled(true);
        m.trigger.get();

        // 1) rail in hand but crosshair not on floor -> nothing
        g.sel = 0; g.cross = new Hit(new BlockPos(3, 0, 0), Face.WEST);
        for (int i = 0; i < 5; i++) { m.onTick(g); g.t++; }
        check(m.state() == XbowCartState.IDLE, "face lateral nao ativa");

        // 2) wrong item (not rail) with floor aim -> nothing
        g.sel = 1; g.cross = new Hit(new BlockPos(4, -1, 1), Face.UP);
        for (int i = 0; i < 5; i++) { m.onTick(g); g.t++; }
        check(m.state() == XbowCartState.IDLE, "sem trilho na mao nao ativa");

        // 3) rail in hand + floor aim -> full run
        g.sel = 0; g.cross = new Hit(new BlockPos(4, -1, 1), Face.UP);
        boolean[] seen = new boolean[XbowCartState.values().length];
        for (int i = 0; i < 400 && !g.shot; i++) {
            m.onTick(g); g.t++;
            seen[m.state().ordinal()] = true;
        }
        check(g.shot, "crossbow disparou");
        for (XbowCartState s : new XbowCartState[]{XbowCartState.RAIL, XbowCartState.CART, XbowCartState.FIRE, XbowCartState.SHOOT})
            check(seen[s.ordinal()], "passou por " + s);
        BlockPos r = new BlockPos(4, 0, 1);
        check(g.blockAt(r) == BlockKind.RAIL, "trilho no lugar");
        check(r.equals(g.cart), "cart no trilho");
        boolean fire = g.w.containsValue(BlockKind.FIRE);
        check(fire, "fogo colocado");

        // 4) after finishing returns to IDLE and does not retrigger on the same rail
        for (int i = 0; i < 50; i++) { m.onTick(g); g.t++; }
        check(m.state() == XbowCartState.IDLE, "volta pra IDLE");

        // 5) Button trigger
        m.trigger.next();
        check(m.trigger.is("Button"), "trigger Button");
        System.out.println("ALL OK");
    }
}

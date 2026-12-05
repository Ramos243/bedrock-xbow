package cc.xbow.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Port of Arsenal's XbowCartModule: places a rail, a TNT minecart (optional slab + wood extender),
 * lights a fire cell and fires a loaded crossbow through the fire into the cart.
 * State machine and settings follow the Java original (IDLE > RAIL > CART > SLAB > EXTEND > FIRE > SHOOT > DONE).
 */
public final class XbowCartModule extends Module {
    private static final int RUN_TIMEOUT = 200;

    // ---- settings (names / ranges / defaults from the Java module) ----
    public final ChoiceSetting mode = add(new ChoiceSetting("Mode", "Silent", "Silent", "Legit"));
    public final ChoiceSetting trigger = add(new ChoiceSetting("Trigger", "Rail", "Rail", "Button"));
    public final DoubleSetting rotationSpeed = add(new DoubleSetting("Rotation Speed", 1.0, 10.0, 10.0, 1.0));
    public final BooleanSetting safeFallback = add(new BooleanSetting("Safe Fallback", true));
    public final BooleanSetting silentSwap = add(new BooleanSetting("Silent Swap", false));
    public final DoubleSetting railCooldown = add(new DoubleSetting("Rail Cooldown (ticks)", 0, 100, 20, 1));
    public final DoubleSetting flickSnap = add(new DoubleSetting("Flick Snap", 10, 100, 65, 1));
    public final ChoiceSetting variant = add(new ChoiceSetting("Variant", "Both", "Normal", "Safe", "Both"));
    public final BooleanSetting verticalCover = add(new BooleanSetting("Skip Slab On Vertical Cover", true));
    public final BooleanSetting requireLoaded = add(new BooleanSetting("Require Loaded Crossbow", true));
    public final DoubleSetting stepDelay = add(new DoubleSetting("Step Delay (ticks)", 0, 10, 0, 1));
    public final DoubleSetting delayJitter = add(new DoubleSetting("Delay Jitter (ticks)", 0, 6, 1, 1));
    public final ChoiceSetting ignitor = add(new ChoiceSetting("Ignitor", "Auto", "Auto", "Flint", "Fire Charge", "Lava"));
    public final DoubleSetting shotTolerance = add(new DoubleSetting("Shot Tolerance (%)", 20, 100, 70, 5));
    public final DoubleSetting shotMinMargin = add(new DoubleSetting("Shot Min Margin", 0, 0.2, 0.01, 0.005));
    public final DoubleSetting forceShotAfter = add(new DoubleSetting("Force Shot After (ticks)", 0, 30, 8, 1));
    public final BooleanSetting lavaPickup = add(new BooleanSetting("Lava Pickup", true));
    public final DoubleSetting lavaPickupDelay = add(new DoubleSetting("Lava Pickup Delay (ticks)", 0, 40, 6, 1));
    public final DoubleSetting fireRadius = add(new DoubleSetting("Fire Search Radius", 1, 4, 2, 1));
    public final DoubleSetting fireCandidates = add(new DoubleSetting("Fire Search Candidates", 10, 150, 60, 5));
    public final BooleanSetting extender = add(new BooleanSetting("Extender", true));
    public final BooleanSetting randomization = add(new BooleanSetting("Randomization", true));
    public final DoubleSetting aimNoise = add(new DoubleSetting("Aim Noise (deg)", 0, 1, 0.12, 0.01));
    public final DoubleSetting aimPointRandom = add(new DoubleSetting("Aim Point Random (%)", 0, 100, 60, 5));
    public final DoubleSetting shotJitter = add(new DoubleSetting("Shot Jitter (%)", 0, 80, 35, 5));
    public final DoubleSetting speedJitter = add(new DoubleSetting("Speed Jitter (%)", 0, 40, 12, 1));
    public final DoubleSetting flickJitter = add(new DoubleSetting("Flick Jitter (%)", 0, 40, 10, 1));
    public final BooleanSetting debug = add(new BooleanSetting("Debug", false));

    /** Mobile has no keybind: the HUD button calls this when Trigger = Button. */
    public volatile boolean buttonPressed;
    public Consumer<String> log = s -> {};

    // ---- run state ----
    private XbowCartState state = XbowCartState.IDLE;
    private final Random rng = new Random();
    private boolean prevTrigger;
    private BlockPos lastRailPos;
    private long lastRunEnd = Long.MIN_VALUE / 2;
    private long startTick, stateTick, nextActionTick, doneTick;
    private int stepDelayRolled;
    private BlockPos rail, fire, slab, extend;
    private int lavaSlotUsed = -1;
    private int originalSlot = -1;
    private Ballistics.Shot plan;
    private double marginFloor;
    private float curYaw, curPitch;
    private boolean placedLava;
    private boolean lavaPicked;

    public XbowCartModule() {
        super("Xbow Cart", "Places a rail, TNT minecart and fire where you look, then fires a loaded crossbow through the fire into the cart");
        flickSnap.visibleWhen(() -> mode.is("Legit"));
        rotationSpeed.visibleWhen(() -> mode.is("Legit"));
        safeFallback.visibleWhen(() -> variant.is("Safe"));
        verticalCover.visibleWhen(() -> !variant.is("Normal"));
        railCooldown.visibleWhen(() -> trigger.is("Rail"));
        lavaPickup.visibleWhen(() -> ignitor.is("Auto") || ignitor.is("Lava"));
        lavaPickupDelay.visibleWhen(() -> (ignitor.is("Auto") || ignitor.is("Lava")) && lavaPickup.isOn());
    }

    public XbowCartState state() { return state; }
    public BlockPos railPos() { return rail; }
    public BlockPos firePos() { return fire; }

    @Override protected void onEnable() { reset(Long.MIN_VALUE / 2); }
    @Override protected void onDisable() { reset(Long.MIN_VALUE / 2); }

    // ===================================================================================== tick
    @Override public void onTick(GameApi g) {
        if (!isEnabled()) return;
        boolean trig = triggerActive(g);
        boolean edge = trig && !prevTrigger;
        prevTrigger = trig;
        long now = g.tick();

        if (state == XbowCartState.IDLE) {
            if (!edge) return;
            if (!g.ready() || !g.alive() || g.screenOpen()) return;
            begin(g, now);
            if (state == XbowCartState.IDLE) return;
        }

        if (!g.ready() || !g.alive() || g.screenOpen()) { abort(g, now, "jogo indisponivel"); return; }
        if (now - startTick > RUN_TIMEOUT) { abort(g, now, "timeout"); return; }

        if (state == XbowCartState.DONE) { tickDone(g, now); return; }
        if (now < nextActionTick) return;

        advance(g);                       // world-driven transitions (Java updateState)
        if (state == XbowCartState.DONE) return;
        if (!act(g, now)) return;
        stepDelayRolled = rollStepDelay();
        nextActionTick = now + stepDelayRolled;
    }

    // ===================================================================================== trigger
    private boolean triggerActive(GameApi g) {
        if (trigger.is("Button")) {
            boolean b = buttonPressed;
            buttonPressed = false;
            return b;
        }
        if (!g.ready() || g.screenOpen()) return false;
        Hit h = g.crosshair();
        if (h == null) return false;
        ItemKind[] hb = g.hotbar();
        int sel = g.selectedSlot();
        if (sel < 0 || sel >= hb.length || !hb[sel].isRail()) return false;
        if (g.tick() - lastRunEnd < (long) railCooldown.getValue()) return false;
        BlockPos p = h.pos();
        if (p.equals(lastRailPos)) return false;
        lastRailPos = p;
        return true;
    }

    // ===================================================================================== begin / plan
    private void begin(GameApi g, long now) {
        Hit h = g.crosshair();
        if (h == null) { dbg("sem alvo"); return; }
        BlockPos r;
        if (g.blockAt(h.pos()) == BlockKind.RAIL) r = h.pos();
        else if (h.face() == Face.UP) r = h.pos().up();
        else { dbg("mire no chao (face de cima)"); return; }

        boolean railExists = g.blockAt(r) == BlockKind.RAIL;
        boolean cartExists = g.tntCartAt(r);
        if (!railExists && !g.blockAt(r).replaceable()) { dbg("nao da pra colocar o trilho ai"); return; }
        if (!railExists && !g.blockAt(r.down()).solid()) { dbg("sem suporte pro trilho"); return; }
        if (!cartExists && slot(g, ItemKind.TNT_MINECART) < 0) { dbg("sem TNT minecart na hotbar"); return; }
        if (requireLoaded.isOn() && slot(g, ItemKind.CROSSBOW_LOADED) < 0) { dbg("sem crossbow carregada na hotbar"); return; }
        ItemKind ign = chooseIgnitor(g);
        if (ign == null) { dbg("sem ignitor na hotbar (flint, fire charge ou lava)"); return; }

        // jogador previsto dentro do carrinho
        Vec3 f = g.feet();
        if (new BlockPos((int) Math.floor(f.x()), (int) Math.floor(f.y()), (int) Math.floor(f.z())).equals(r)) {
            dbg("jogador dentro do carrinho, cancelado"); return;
        }

        // ---- plan: fire cell + ballistic solution
        Vec3 eye = g.eye();
        List<BlockPos> cells = fireCells(g, r, eye);
        Ballistics.Shot best = null; BlockPos bestFire = null, bestExt = null;
        int used = 0;
        for (BlockPos c : cells) {
            if (used++ >= (int) fireCandidates.getValue()) break;
            BlockPos ext = null;
            if (!g.blockAt(c.down()).solid()) {
                if (!extender.isOn()) continue;
                ext = c.down();
                if (!g.blockAt(ext).replaceable() || supportFor(g, ext, r) == null) continue;
            }
            final BlockPos cc = c, ee = ext;
            Ballistics.Shot s = Ballistics.solve(eye, c, r,
                    p -> !p.equals(cc) && g.blockAt(p).solid() && !p.equals(ee),
                    randomization.isOn() ? aimPointRandom.getValue() / 100.0 : 0, rng);
            if (s != null && (best == null || s.margin() > best.margin())) { best = s; bestFire = c; bestExt = ext; }
        }
        if (best == null) { dbg("sem plano de fogo/tiro"); return; }

        // ---- slab
        boolean slabWanted = !variant.is("Normal") && !hasVerticalCover(g, r);
        BlockPos slabCell = null;
        if (slabWanted) {
            BlockPos up = r.up();
            if (g.blockAt(up).replaceable() && slot(g, ItemKind.WOODEN_SLAB) >= 0 && supportFor(g, up, r) != null) slabCell = up;
            else if (!(variant.is("Both") || safeFallback.isOn())) { dbg("slab impossivel e fallback desligado"); return; }
        }

        rail = r; fire = bestFire; extend = bestExt; slab = slabCell; plan = best;
        marginFloor = -1;
        startTick = now; stateTick = now; nextActionTick = now; originalSlot = g.selectedSlot();
        state = XbowCartState.RAIL;
        dbg("plano ok: " + (slab == null ? "normal (sem slab)" : "com slab") + ", pitch=" + best.pitch());
        advance(g);
    }

    private List<BlockPos> fireCells(GameApi g, BlockPos cart, Vec3 eye) {
        int r = (int) fireRadius.getValue();
        List<BlockPos> out = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (dx == 0 && dz == 0) continue;
            BlockPos c = new BlockPos(cart.x() + dx, cart.y(), cart.z() + dz);
            if (g.blockAt(c).replaceable() && c.containsPoint(eye) == false) out.add(c);
        }
        out.sort(Comparator.comparingDouble(c -> c.center().sub(eye).length()));
        return out;
    }

    private boolean hasVerticalCover(GameApi g, BlockPos railPos) {
        if (!verticalCover.isOn()) return false;
        Vec3 f = g.feet();
        int fy = (int) Math.floor(f.y());
        if (Math.abs(railPos.y() - fy) >= 1) return true;
        BlockPos above = new BlockPos((int) Math.floor(f.x()), fy + 2, (int) Math.floor(f.z()));
        return g.blockAt(above).solid();
    }

    private ItemKind chooseIgnitor(GameApi g) {
        ItemKind[] order;
        if (ignitor.is("Flint")) order = new ItemKind[]{ItemKind.FLINT_AND_STEEL};
        else if (ignitor.is("Fire Charge")) order = new ItemKind[]{ItemKind.FIRE_CHARGE};
        else if (ignitor.is("Lava")) order = new ItemKind[]{ItemKind.LAVA_BUCKET};
        else order = new ItemKind[]{ItemKind.FLINT_AND_STEEL, ItemKind.FIRE_CHARGE, ItemKind.LAVA_BUCKET};
        for (ItemKind k : order) if (slot(g, k) >= 0) return k;
        return null;
    }

    // ===================================================================================== transitions
    private void advance(GameApi g) {
        for (int guard = 0; guard < 8; guard++) {
            XbowCartState next = null;
            switch (state) {
                case RAIL -> { if (g.blockAt(rail) == BlockKind.RAIL) next = XbowCartState.CART; }
                case CART -> { if (g.tntCartAt(rail)) next = slab != null ? XbowCartState.SLAB : afterSlab(); }
                case SLAB -> { if (g.blockAt(slab) == BlockKind.SLAB) next = afterSlab(); }
                case EXTEND -> { if (g.blockAt(extend) == BlockKind.WOOD) next = XbowCartState.FIRE; }
                case FIRE -> { if (isIgnited(g)) next = XbowCartState.SHOOT; }
                default -> {}
            }
            if (next == null) return;
            state = next; stateTick = g.tick();
            dbg("etapa " + state);
        }
    }

    private XbowCartState afterSlab() { return extend != null ? XbowCartState.EXTEND : XbowCartState.FIRE; }

    private boolean isIgnited(GameApi g) {
        BlockKind k = g.blockAt(fire);
        return k == BlockKind.FIRE || k == BlockKind.LAVA;
    }

    // ===================================================================================== actions
    /** Returns true when an action was performed this tick (so the step delay applies). */
    private boolean act(GameApi g, long now) {
        switch (state) {
            case RAIL -> {
                if (!equip(g, ItemKind.RAIL)) { abort(g, now, "sem trilho"); return false; }
                BlockPos sup = rail.down();
                return aimAndUse(g, sup.center().add(0, 0.5, 0), sup, Face.UP);
            }
            case CART -> {
                if (!equip(g, ItemKind.TNT_MINECART)) { abort(g, now, "sem TNT minecart"); return false; }
                return aimAndUse(g, rail.center(), rail, Face.UP);
            }
            case SLAB -> {
                if (!equip(g, ItemKind.WOODEN_SLAB)) { abort(g, now, "sem slab"); return false; }
                Hit s = supportFor(g, slab, rail);
                if (s == null) { abort(g, now, "sem suporte pro slab"); return false; }
                return aimAndUse(g, s.pos().center(), s.pos(), s.face());
            }
            case EXTEND -> {
                if (!equip(g, ItemKind.WOOD_BLOCK)) {
                    if (!equip(g, ItemKind.WOODEN_SLAB)) { abort(g, now, "sem bloco de madeira"); return false; }
                }
                Hit s = supportFor(g, extend, rail);
                if (s == null) { abort(g, now, "sem suporte pro extender"); return false; }
                return aimAndUse(g, s.pos().center(), s.pos(), s.face());
            }
            case FIRE -> {
                ItemKind ign = chooseIgnitor(g);
                if (ign == null) { abort(g, now, "ignitor sumiu"); return false; }
                equip(g, ign);
                if (ign == ItemKind.LAVA_BUCKET) placedLava = true;
                BlockPos sup = fire.down();
                return aimAndUse(g, sup.center().add(0, 0.5, 0), sup, Face.UP);
            }
            case SHOOT -> { return shoot(g, now); }
            default -> { return false; }
        }
    }

    private boolean shoot(GameApi g, long now) {
        int s = slot(g, ItemKind.CROSSBOW_LOADED);
        if (s < 0) {
            if (requireLoaded.isOn()) { abort(g, now, "crossbow descarregou"); return false; }
            s = slot(g, ItemKind.CROSSBOW_EMPTY);
            if (s < 0) { abort(g, now, "sem crossbow"); return false; }
        }
        if (g.selectedSlot() != s) { g.selectSlot(s); return true; }

        if (marginFloor < 0) {
            double j = randomization.isOn() ? 1 - rng.nextDouble() * shotJitter.getValue() / 100.0 : 1;
            marginFloor = Math.max(shotMinMargin.getValue(), plan.margin() * (shotTolerance.getValue() / 100.0) * j);
        }
        float ty = plan.yaw(), tp = plan.pitch();
        if (randomization.isOn()) {
            ty += (float) ((rng.nextDouble() - 0.5) * 2 * aimNoise.getValue());
            tp += (float) ((rng.nextDouble() - 0.5) * 2 * aimNoise.getValue());
        }
        boolean aligned = rotateTo(g, ty, tp, true);
        double[] r = Ballistics.fly(g.eye(), curYaw, curPitch, fire, rail, p -> !p.equals(fire) && g.blockAt(p).solid());
        boolean good = r[0] >= 0 && r[1] >= marginFloor;
        boolean force = g.tick() - stateTick >= (long) forceShotAfter.getValue() && r[0] >= 0;
        if ((aligned && good) || force) {
            if (g.useItem()) { doneTick = g.tick(); state = XbowCartState.DONE; dbg("tiro"); return true; }
        }
        return false;
    }

    private void tickDone(GameApi g, long now) {
        boolean needPickup = lavaPickup.isOn() && placedLava && !lavaPicked && slot(g, ItemKind.BUCKET) >= 0;
        if (needPickup) {
            if (now - doneTick < (long) lavaPickupDelay.getValue()) return;
            if (g.blockAt(fire) == BlockKind.LAVA) {
                equip(g, ItemKind.BUCKET);
                aimAndUse(g, fire.center(), fire, Face.UP);
                lavaPicked = true;
                return;
            }
        }
        finish(g, now);
    }

    // ===================================================================================== helpers
    private boolean aimAndUse(GameApi g, Vec3 point, BlockPos pos, Face face) {
        Vec3 eye = g.eye();
        float ty = Ballistics.yawTo(eye, point);
        Vec3 d = point.sub(eye);
        float tp = (float) -Math.toDegrees(Math.atan2(d.y(), d.horizontal()));
        if (!rotateTo(g, ty, tp, false)) return false;
        return g.useOnBlock(pos, face);
    }

    /** Moves the view/packet rotation toward the target. Returns true when within tolerance. */
    private boolean rotateTo(GameApi g, float ty, float tp, boolean flick) {
        curYaw = g.yaw(); curPitch = g.pitch();
        boolean silent = mode.is("Silent");
        if (silent && !flick) { /* placement does not need a visual turn; still send the angle */ }
        double speed = silent ? 180 : rotationSpeed.getValue() * 9.0;
        if (flick) speed = Math.max(speed, flickSnap.getValue() * 0.9);
        if (randomization.isOn()) {
            double jit = flick ? flickJitter.getValue() : speedJitter.getValue();
            speed *= 1 + (rng.nextDouble() - 0.5) * 2 * jit / 100.0;
        }
        float dy = wrap(ty - curYaw), dp = tp - curPitch;
        double dist = Math.hypot(dy, dp);
        if (dist > speed && dist > 0) { double k = speed / dist; dy *= k; dp *= k; }
        curYaw += dy; curPitch = Math.max(-90f, Math.min(90f, curPitch + dp));
        g.setRotation(curYaw, curPitch, silent);
        return Math.hypot(wrap(ty - curYaw), tp - curPitch) < 0.6;
    }

    private static float wrap(float a) { a %= 360f; if (a > 180) a -= 360; if (a < -180) a += 360; return a; }

    private int slot(GameApi g, ItemKind k) {
        ItemKind[] hb = g.hotbar();
        for (int i = 0; i < hb.length; i++) if (hb[i] == k) return i;
        return -1;
    }

    private boolean equip(GameApi g, ItemKind k) {
        int s = slot(g, k);
        if (s < 0) return false;
        if (g.selectedSlot() != s) g.selectSlot(s);
        return true;
    }

    /** A solid neighbour of 'cell' (not the cart cell) plus the face to click, preferring the block below. */
    private Hit supportFor(GameApi g, BlockPos cell, BlockPos cartCell) {
        Face[] order = {Face.DOWN, Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST, Face.UP};
        for (Face f : order) {
            BlockPos n = cell.offset(f);
            if (n.equals(cartCell)) continue;
            if (g.blockAt(n).solid()) return new Hit(n, f.opposite());
        }
        return null;
    }

    private int rollStepDelay() {
        double base = stepDelay.getValue();
        if (randomization.isOn()) base += rng.nextDouble() * delayJitter.getValue();
        return (int) Math.round(base);
    }

    private void finish(GameApi g, long now) {
        if (silentSwap.isOn() && originalSlot >= 0 && g.selectedSlot() != originalSlot) g.selectSlot(originalSlot);
        reset(now);
    }

    private void abort(GameApi g, long now, String why) {
        dbg("abortado: " + why);
        if (g.ready() && silentSwap.isOn() && originalSlot >= 0 && g.selectedSlot() != originalSlot) g.selectSlot(originalSlot);
        reset(now);
    }

    private void reset(long endTick) {
        state = XbowCartState.IDLE;
        lastRunEnd = endTick;
        rail = fire = slab = extend = null;
        plan = null; marginFloor = -1; placedLava = false; lavaPicked = false;
        originalSlot = -1; stepDelayRolled = 0;
    }

    private void dbg(String s) { if (debug.isOn()) log.accept("[xbow] " + s); }
}

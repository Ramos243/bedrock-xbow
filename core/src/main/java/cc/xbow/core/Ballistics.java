package cc.xbow.core;

/**
 * Crossbow arrow flight: speed 3.15 b/tick, gravity 0.05, drag 0.99 (same constants as the Java client
 * port). Finds the pitch whose arc passes through the fire cell and ends inside the cart cell.
 */
public final class Ballistics {
    public static final double SPEED = 3.15, GRAVITY = 0.05, DRAG = 0.99;
    private Ballistics() {}

    public record Shot(float yaw, float pitch, double margin) {}

    public static float yawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x() - from.x()), to.z() - from.z()));
    }

    /** Returns ticks until the arc enters 'cart' having crossed 'fire' first; -1 if it does not. margin = closest fraction to cell edge. */
    static double[] fly(Vec3 eye, float yaw, float pitch, BlockPos fire, BlockPos cart, java.util.function.Predicate<BlockPos> solid) {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        double vx = -Math.sin(yr) * Math.cos(pr) * SPEED;
        double vy = -Math.sin(pr) * SPEED;
        double vz = Math.cos(yr) * Math.cos(pr) * SPEED;
        double x = eye.x(), y = eye.y() - 0.1, z = eye.z();
        boolean crossedFire = fire == null;
        double minEdge = 1.0;
        for (int t = 0; t < 120; t++) {
            for (int s = 0; s < 8; s++) { // sub-step to avoid tunnelling
                x += vx / 8; y += vy / 8; z += vz / 8;
                Vec3 p = new Vec3(x, y, z);
                if (fire != null && fire.containsPoint(p)) crossedFire = true;
                if (cart.containsPoint(p)) {
                    if (!crossedFire) return new double[]{-1, 0};
                    double ex = Math.min(x - cart.x(), cart.x() + 1 - x);
                    double ez = Math.min(z - cart.z(), cart.z() + 1 - z);
                    double ey = Math.min(y - cart.y(), cart.y() + 1 - y);
                    minEdge = Math.min(ex, Math.min(ez, ey));
                    return new double[]{t, minEdge};
                }
                BlockPos bp = new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
                if (!bp.equals(cart) && solid.test(bp)) return new double[]{-1, 0};
            }
            vx *= DRAG; vy *= DRAG; vz *= DRAG; vy -= GRAVITY;
        }
        return new double[]{-1, 0};
    }

    public static Shot solve(Vec3 eye, BlockPos fire, BlockPos cart, java.util.function.Predicate<BlockPos> solid,
                             double aimPointRandom, java.util.Random rng) {
        Vec3 target = cart.center();
        if (aimPointRandom > 0) {
            double r = 0.3 * aimPointRandom;
            target = target.add((rng.nextDouble() - 0.5) * r, (rng.nextDouble() - 0.5) * r, (rng.nextDouble() - 0.5) * r);
        }
        float yaw = yawTo(eye, target);
        Shot best = null;
        for (float pitch = -85f; pitch <= 85f; pitch += 0.05f) {
            double[] r = fly(eye, yaw, pitch, fire, cart, solid);
            if (r[0] < 0) continue;
            if (best == null || r[1] > best.margin()) best = new Shot(yaw, pitch, r[1]);
        }
        return best;
    }
}

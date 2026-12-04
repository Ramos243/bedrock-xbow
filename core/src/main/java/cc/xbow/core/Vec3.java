package cc.xbow.core;

public record Vec3(double x, double y, double z) {
    public Vec3 add(double dx, double dy, double dz) { return new Vec3(x + dx, y + dy, z + dz); }
    public Vec3 sub(Vec3 o) { return new Vec3(x - o.x, y - o.y, z - o.z); }
    public double length() { return Math.sqrt(x * x + y * y + z * z); }
    public double horizontal() { return Math.sqrt(x * x + z * z); }
}

package cc.xbow.core;

public record BlockPos(int x, int y, int z) {
    public BlockPos offset(Face f) { return new BlockPos(x + f.dx, y + f.dy, z + f.dz); }
    public BlockPos up() { return offset(Face.UP); }
    public BlockPos down() { return offset(Face.DOWN); }
    public Vec3 center() { return new Vec3(x + 0.5, y + 0.5, z + 0.5); }
    public boolean containsPoint(Vec3 p) {
        return p.x() >= x && p.x() < x + 1 && p.y() >= y && p.y() < y + 1 && p.z() >= z && p.z() < z + 1;
    }
}

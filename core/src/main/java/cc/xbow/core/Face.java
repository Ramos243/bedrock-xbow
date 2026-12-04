package cc.xbow.core;

public enum Face {
    DOWN(0, -1, 0), UP(0, 1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1), WEST(-1, 0, 0), EAST(1, 0, 0);
    public final int dx, dy, dz;
    Face(int dx, int dy, int dz) { this.dx = dx; this.dy = dy; this.dz = dz; }
    public boolean horizontal() { return dy == 0; }
    public Face opposite() {
        return switch (this) {
            case DOWN -> UP; case UP -> DOWN; case NORTH -> SOUTH;
            case SOUTH -> NORTH; case WEST -> EAST; case EAST -> WEST;
        };
    }
}

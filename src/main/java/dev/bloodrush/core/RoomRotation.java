package dev.bloodrush.core;

/**
 * Which way a room faces, found from the blue terracotta in one corner of its roof.
 * Values and turning rules are Odin's (BSD 3-Clause, see LICENSE-Odin.txt), so waypoint packs line up with Odin's.
 */
public enum RoomRotation {
    NORTH(15, 15), SOUTH(-15, -15), WEST(15, -15), EAST(-15, 15);

    /** Offset of the blue terracotta from the centre of a 1x1 room. */
    public final int dx, dz;

    RoomRotation(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    /** World offset from the room's corner to the stored, north-facing offset. */
    public double[] toNorth(double x, double z) {
        return switch (this) {
            case NORTH -> new double[]{-x, -z};
            case WEST -> new double[]{z, -x};
            case SOUTH -> new double[]{x, z};
            case EAST -> new double[]{-z, x};
        };
    }

    /** Stored, north-facing offset back to a world offset. */
    public double[] aroundNorth(double x, double z) {
        return switch (this) {
            case NORTH -> new double[]{-x, -z};
            case WEST -> new double[]{-z, x};
            case SOUTH -> new double[]{x, z};
            case EAST -> new double[]{z, -x};
        };
    }
}

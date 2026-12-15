package dev.bloodrush.core;

/** A doorway, at its world centre, between room cells {@code cellA} and {@code cellB}. */
public record Door(int x, int z, DoorType type, int cellA, int cellB) {
    public static final int FLOOR_Y = 69;
    public static final int HEIGHT = 4;

    /** True for the 3x4x3 blocks a closed Wither or Blood Door fills. */
    public boolean fills(int bx, int by, int bz) {
        return Math.abs(bx - x) <= 1 && Math.abs(bz - z) <= 1 && by >= FLOOR_Y && by < FLOOR_Y + HEIGHT;
    }

    /** Needs a key. */
    public boolean isLocked() {
        return type == DoorType.WITHER || type == DoorType.BLOOD;
    }
}

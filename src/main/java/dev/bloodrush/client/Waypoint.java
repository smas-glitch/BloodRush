package dev.bloodrush.client;

/**
 * One dungeon waypoint, stored relative to its room the same way Odin stores it, so packs can be shared with Odin.
 * Odin's code is BSD 3-Clause, see LICENSE-Odin.txt.
 */
public final class Waypoint {
    public enum Type {
        NONE("None"), NORMAL("Normal"), SECRET("Secret"), ETHERWARP("Etherwarp");

        public final String label;

        Type(String label) {
            this.label = label;
        }
    }

    public final int x, y, z;
    /** ARGB. */
    public final int color;
    public final boolean filled, depth;
    /** minX, minY, minZ, maxX, maxY, maxZ, relative to the block. */
    public final double[] box;
    public final String title;
    public final Type type;
    /** Hidden after the secret was taken or the etherwarp was used. Never saved. */
    public boolean clicked;

    public Waypoint(int x, int y, int z, int color, boolean filled, boolean depth, double[] box, String title, Type type) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.color = color;
        this.filled = filled;
        this.depth = depth;
        this.box = box;
        this.title = title == null || title.isBlank() ? null : title;
        this.type = type;
    }

    public Waypoint at(int nx, int ny, int nz, double[] nbox) {
        Waypoint copy = new Waypoint(nx, ny, nz, color, filled, depth, nbox, title, type);
        copy.clicked = clicked;
        return copy;
    }

    public Waypoint fresh() {
        return new Waypoint(x, y, z, color, filled, depth, box.clone(), title, type);
    }

    public boolean isAt(int bx, int by, int bz) {
        return x == bx && y == by && z == bz;
    }

    public boolean isSecret() {
        return type == Type.SECRET;
    }

    /** #RRGGBBAA, as Odin writes it. */
    public static String hex(int argb) {
        return String.format("%08X", (argb << 8) | (argb >>> 24));
    }

    /** RRGGBBAA to ARGB. */
    public static int parseHex(String hex) {
        int rgba = (int) Long.parseLong(hex.substring(0, 8), 16);
        return (rgba >>> 8) | (rgba << 24);
    }
}

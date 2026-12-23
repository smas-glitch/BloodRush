package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.List;

/**
 * One recognised room: its name from Odin's room list, the cells it covers, which way it faces and the corner
 * that waypoints are measured from. The layout rules are Odin's (BSD 3-Clause, see LICENSE-Odin.txt).
 */
public final class DungeonRoom {
    public enum Shape {
        L(3), ONE_BY_ONE(1), ONE_BY_TWO(2), ONE_BY_THREE(3), ONE_BY_FOUR(4), TWO_BY_TWO(4);

        public final int cells;

        Shape(int cells) {
            this.cells = cells;
        }

        public static Shape parse(String name) {
            return switch (name) {
                case "L" -> L;
                case "1x2" -> ONE_BY_TWO;
                case "1x3" -> ONE_BY_THREE;
                case "1x4" -> ONE_BY_FOUR;
                case "2x2" -> TWO_BY_TWO;
                default -> ONE_BY_ONE;
            };
        }
    }

    /** Whether the block at a world position is the blue terracotta that marks the rotation. */
    public interface BlueCheck {
        boolean isBlue(int x, int y, int z);
    }

    public final String name;
    public final String type;
    public final Shape shape;
    /** Cells as grid positions, x = cell % 6 and z = cell / 6. */
    private final List<int[]> tiles = new ArrayList<>(4);
    private int topX, topZ;
    private Integer highestBlock;
    private RoomRotation rotation;
    private int clayX, clayZ, clayY;
    private boolean placed;

    public DungeonRoom(String name, String type, Shape shape) {
        this.name = name;
        this.type = type;
        this.shape = shape;
    }

    public boolean placed() { return placed; }
    public RoomRotation rotation() { return rotation; }
    public Integer highestBlock() { return highestBlock; }
    public int clayX() { return clayX; }
    public int clayZ() { return clayZ; }
    public int clayY() { return clayY; }
    public int tileCount() { return tiles.size(); }

    public boolean hasCell(int cell) {
        for (int[] t : tiles) if (t[0] + t[1] * DungeonGrid.SIZE == cell) return true;
        return false;
    }

    /** Adds one scanned cell with the height of its roof. */
    public void addCell(int cell, int highest, BlueCheck blue) {
        if (hasCell(cell)) {
            if (highestBlock == null) {
                highestBlock = highest;
                if (tiles.size() == shape.cells) inferLayout(blue);
            }
            return;
        }
        highestBlock = highest;
        tiles.add(new int[]{cell % DungeonGrid.SIZE, cell / DungeonGrid.SIZE});
        topX = tiles.stream().mapToInt(t -> t[0]).min().orElse(0);
        topZ = tiles.stream().mapToInt(t -> t[1]).min().orElse(0);
        if (tiles.size() == shape.cells) inferLayout(blue);
    }

    /** A 1x1 room may load its roof corner later, so it is tried again until found. */
    public void retry(BlueCheck blue) {
        if (!placed && shape == Shape.ONE_BY_ONE && highestBlock != null) oneByOne(blue);
    }

    private void inferLayout(BlueCheck blue) {
        if (fairy()) return;
        if (shape == Shape.ONE_BY_ONE) {
            oneByOne(blue);
            return;
        }
        RoomRotation rot = geometryRotation();
        int[] clay = rot == null ? null : clayPos(rot);
        if (clay == null) return;
        place(rot, clay[0], clay[1]);
    }

    private boolean fairy() {
        if (!"Fairy".equals(name)) return false;
        place(RoomRotation.SOUTH, realX(topX) + RoomRotation.SOUTH.dx, realZ(topZ) + RoomRotation.SOUTH.dz);
        return true;
    }

    private void oneByOne(BlueCheck blue) {
        if (fairy()) return;
        for (RoomRotation rot : RoomRotation.values()) {
            int x = realX(topX) + rot.dx, z = realZ(topZ) + rot.dz;
            if (blue.isBlue(x, highestBlock, z)) {
                place(rot, x, z);
                return;
            }
        }
    }

    private void place(RoomRotation rot, int x, int z) {
        rotation = rot;
        clayX = x;
        clayZ = z;
        clayY = highestBlock;
        placed = true;
    }

    private static int sortKey(int[] t) { return t[0] * 1000 + t[1]; }

    private int[] bottomRight() {
        int[] best = null;
        for (int[] t : tiles) if (best == null || sortKey(t) > sortKey(best)) best = t;
        return best;
    }

    private int[] middleOfL(int[] bottomRight) {
        for (int[] t : tiles) if (!(t[0] == topX && t[1] == topZ) && t != bottomRight) return t;
        return null;
    }

    private RoomRotation geometryRotation() {
        int[] br = bottomRight();
        if (br == null) return null;
        if (shape == Shape.L) {
            int[] other = middleOfL(br);
            if (other == null) return null;
            if (topX == br[0]) return RoomRotation.EAST;
            if (topZ == br[1]) return RoomRotation.WEST;
            return other[0] == topX ? RoomRotation.SOUTH : RoomRotation.NORTH;
        }
        return topX == br[0] ? RoomRotation.WEST : RoomRotation.SOUTH;
    }

    private int[] clayPos(RoomRotation rot) {
        int[] br = bottomRight();
        int tlX = realX(topX), tlZ = realZ(topZ), brX = realX(br[0]), brZ = realZ(br[1]);
        if (shape == Shape.L) {
            int[] other = middleOfL(br);
            if (other == null) return null;
            int otX = realX(other[0]);
            return switch (rot) {
                case EAST -> new int[]{otX - 15, tlZ + 15};
                case WEST -> new int[]{brX + 15, brZ - 15};
                case SOUTH -> new int[]{tlX - 15, tlZ - 15};
                case NORTH -> new int[]{brX + 15, brZ + 15};
            };
        }
        return rot == RoomRotation.WEST ? new int[]{tlX + 15, tlZ - 15} : new int[]{tlX - 15, tlZ - 15};
    }

    private static int realX(int tileX) { return tileX * DungeonGrid.CELL + DungeonGrid.ORIGIN; }
    private static int realZ(int tileZ) { return tileZ * DungeonGrid.CELL + DungeonGrid.ORIGIN; }

    /** World block to the offset stored in a waypoint pack. */
    public int[] relative(int x, int y, int z) {
        double[] r = rotation.toNorth(x - clayX, z - clayZ);
        return new int[]{(int) r[0], y, (int) r[1]};
    }

    /** Offset stored in a waypoint pack to the world block. */
    public int[] real(int x, int y, int z) {
        double[] r = rotation.aroundNorth(x, z);
        return new int[]{(int) r[0] + clayX, y, (int) r[1] + clayZ};
    }

    /** A box around a block, relative to that block, turned the way packs store it. Same as Odin's getRelativeAABB. */
    public double[] relativeBox(double[] box) {
        return turn(box, true);
    }

    /** A stored box back to how it lies in this room. Same as Odin's getRealAABB. */
    public double[] realBox(double[] box) {
        return turn(box, false);
    }

    private double[] turn(double[] box, boolean toNorth) {
        double[] a = toNorth ? rotation.toNorth(box[0] - 0.5, box[2] - 0.5) : rotation.aroundNorth(box[0] - 0.5, box[2] - 0.5);
        double[] b = toNorth ? rotation.toNorth(box[3] - 0.5, box[5] - 0.5) : rotation.aroundNorth(box[3] - 0.5, box[5] - 0.5);
        return new double[]{Math.min(a[0], b[0]) + 0.5, Math.min(box[1], box[4]), Math.min(a[1], b[1]) + 0.5,
            Math.max(a[0], b[0]) + 0.5, Math.max(box[1], box[4]), Math.max(a[1], b[1]) + 0.5};
    }
}

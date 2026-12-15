package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.List;

/** Walking paths limited to one or more rooms and the doorways around them. */
final class RoomSearch {
    private static final int MIN_Y = 10;
    private static final int MAX_Y = 145;
    private static final int MAX_NODES = 60_000;
    /** Larger areas would cost too much memory for one search. */
    private static final int MAX_VOLUME = 3_000_000;

    private final DungeonGrid grid;
    private final BlockView view;

    RoomSearch(DungeonGrid grid, BlockView blocks) {
        this.grid = grid;
        this.view = (x, y, z) -> {
            // Closed doors open on the way, so plan straight through them.
            for (Door door : grid.doors()) {
                if (door.isLocked() && door.fills(x, y, z)) return BlockView.EMPTY;
            }
            return blocks.kindAt(x, y, z);
        };
    }

    /**
     * @param cells one cell of every room that may be used
     * @param toFloor move the goal down to the floor first, for targets that float or fly
     * @return null if there is no path
     */
    List<PathFinder.Node> find(List<Integer> cells, PathFinder.Node from, PathFinder.Node to, int tolerance, boolean toFloor) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int c = 0; c < DungeonGrid.CELLS; c++) {
            if (!inRooms(c, cells)) continue;
            minX = Math.min(minX, DungeonGrid.centerX(c));
            maxX = Math.max(maxX, DungeonGrid.centerX(c));
            minZ = Math.min(minZ, DungeonGrid.centerZ(c));
            maxZ = Math.max(maxZ, DungeonGrid.centerZ(c));
        }
        int margin = DungeonGrid.CELL / 2 + 3;
        if ((long) (maxX - minX + 2 * margin) * (maxZ - minZ + 2 * margin) * (MAX_Y - MIN_Y) > MAX_VOLUME) return null;

        List<Door> doors = new ArrayList<>();
        for (Door door : grid.doors()) if (inRooms(door.cellA(), cells) || inRooms(door.cellB(), cells)) doors.add(door);
        PathFinder.Area area = (x, z) -> {
            int c = DungeonGrid.cellAt(x, z);
            if (c >= 0 && inRooms(c, cells)) return true;
            for (Door door : doors) if (Math.abs(x - door.x()) <= 3 && Math.abs(z - door.z()) <= 3) return true;
            return false;
        };
        PathFinder finder = new PathFinder(view, area, minX - margin, MIN_Y, minZ - margin, maxX + margin, MAX_Y, maxZ + margin);
        PathFinder.Node goal = toFloor ? finder.snap(to) : to;
        return finder.find(from, goal == null ? to : goal, tolerance, MAX_NODES);
    }

    private boolean inRooms(int cell, List<Integer> cells) {
        for (int c : cells) if (grid.sameRoom(cell, c)) return true;
        return false;
    }
}

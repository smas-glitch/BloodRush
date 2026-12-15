package dev.bloodrush.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds the Blood Room and the doors that lead to it. */
public final class BloodRoute {
    private BloodRoute() {}

    public static Door bloodDoor(DungeonGrid grid) {
        for (Door door : grid.doors()) if (door.type() == DoorType.BLOOD) return door;
        return null;
    }

    /**
     * The cell behind the Blood Door: the side that cannot be reached from the entrance (or from
     * {@code fallbackCell} if no entrance door was found) without going through it.
     * Returns -1 while the map is not complete enough to tell.
     */
    public static int bloodCell(DungeonGrid grid, int fallbackCell) {
        Door blood = bloodDoor(grid);
        if (blood == null) return -1;
        int start = fallbackCell;
        for (Door door : grid.doors()) if (door.type() == DoorType.ENTRANCE) start = door.cellA();
        if (start < 0) return -1;
        Set<Integer> reachable = search(grid, start, blood).keySet();
        boolean a = reachable.contains(grid.root(blood.cellA()));
        boolean b = reachable.contains(grid.root(blood.cellB()));
        if (a == b) return -1;
        return a ? blood.cellB() : blood.cellA();
    }

    /** Doors to pass, in order, from one cell to another. Null if they are not connected (yet). */
    public static List<Door> doorsBetween(DungeonGrid grid, int from, int to) {
        Map<Integer, Door> via = search(grid, from, null);
        int room = grid.root(to);
        if (!via.containsKey(room)) return null;
        List<Door> path = new ArrayList<>();
        while (room != grid.root(from)) {
            Door door = via.get(room);
            path.add(door);
            room = grid.sameRoom(door.cellA(), room) ? grid.root(door.cellB()) : grid.root(door.cellA());
        }
        Collections.reverse(path);
        return path;
    }

    /** Breadth-first over rooms. Maps each reached room to the door it was entered through. */
    private static Map<Integer, Door> search(DungeonGrid grid, int from, Door closed) {
        Map<Integer, Door> via = new HashMap<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        via.put(grid.root(from), null);
        queue.add(grid.root(from));
        while (!queue.isEmpty()) {
            int room = queue.remove();
            for (Door door : grid.doors()) {
                if (door.equals(closed)) continue;
                int a = grid.root(door.cellA());
                int b = grid.root(door.cellB());
                int next = a == room ? b : b == room ? a : -1;
                if (next < 0 || via.containsKey(next)) continue;
                via.put(next, door);
                queue.add(next);
            }
        }
        return via;
    }
}

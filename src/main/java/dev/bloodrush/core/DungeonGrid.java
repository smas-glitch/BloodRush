package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The dungeon as a 6x6 grid of 32-block cells. Grid constants, roof heights and door blocks follow
 * NoammAddons' DungeonScanner (CC0). Rooms are not identified: the blood route only needs to know
 * which cells belong together and where the doors are.
 */
public final class DungeonGrid {
    public static final int ORIGIN = -185;
    public static final int CELL = 32;
    public static final int SIZE = 6;
    public static final int CELLS = SIZE * SIZE;

    private final boolean[] rooms = new boolean[CELLS];
    /** Union-find parent per cell: cells of one large room share a root. */
    private final int[] parent = new int[CELLS];
    private final List<Door> doors = new ArrayList<>();
    /** East and south link of each cell, set once scanned, so doors keep their type after they open. */
    private final boolean[] linkKnown = new boolean[CELLS * 2];
    private int version;

    public DungeonGrid() {
        clear();
    }

    public void clear() {
        for (int i = 0; i < CELLS; i++) {
            rooms[i] = false;
            parent[i] = i;
        }
        java.util.Arrays.fill(linkKnown, false);
        doors.clear();
        version++;
    }

    /** Reads every cell and link that is loaded and not known yet. Returns true if anything was added. */
    public boolean scan(DungeonWorld world) {
        int before = version;
        for (int cell = 0; cell < CELLS; cell++) {
            int x = centerX(cell);
            int z = centerZ(cell);
            if (!rooms[cell] && world.isLoaded(x, z) && world.highestY(x, z) > 0) {
                rooms[cell] = true;
                version++;
            }
            if (cell % SIZE < SIZE - 1) scanLink(world, cell * 2, cell, cell + 1, x + CELL / 2, z);
            if (cell / SIZE < SIZE - 1) scanLink(world, cell * 2 + 1, cell, cell + SIZE, x, z + CELL / 2);
        }
        return version != before;
    }

    private void scanLink(DungeonWorld world, int link, int a, int b, int x, int z) {
        if (linkKnown[link] || !world.isLoaded(x, z)) return;
        int roof = world.highestY(x, z);
        if (roof <= 0) return; // a real gap between rooms, or not generated yet: look again later
        DoorType type = world.doorTypeAt(x, Door.FLOOR_Y, z);
        boolean doorway = roof == 73 || roof == 74 || roof == 81 || roof == 82;
        if (doorway || type != DoorType.NORMAL) doors.add(new Door(x, z, type, a, b));
        else parent[root(a)] = root(b);
        linkKnown[link] = true;
        version++;
    }

    public int root(int cell) {
        while (parent[cell] != cell) cell = parent[cell];
        return cell;
    }

    public boolean sameRoom(int a, int b) {
        return root(a) == root(b);
    }

    public List<Door> doors() {
        return doors;
    }

    public int version() {
        return version;
    }

    public int roomCount() {
        int count = 0;
        for (int i = 0; i < CELLS; i++) if (rooms[i] && root(i) == i) count++;
        return count;
    }

    public static int centerX(int cell) {
        return ORIGIN + (cell % SIZE) * CELL;
    }

    public static int centerZ(int cell) {
        return ORIGIN + (cell / SIZE) * CELL;
    }

    /** The cell a block is in, or -1 outside the dungeon. */
    public static int cellAt(int x, int z) {
        int cx = Math.floorDiv(x - ORIGIN + CELL / 2, CELL);
        int cz = Math.floorDiv(z - ORIGIN + CELL / 2, CELL);
        return cx < 0 || cz < 0 || cx >= SIZE || cz >= SIZE ? -1 : cz * SIZE + cx;
    }
}

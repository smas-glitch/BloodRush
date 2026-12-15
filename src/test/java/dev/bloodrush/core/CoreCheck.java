package dev.bloodrush.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Checks the routing logic against a small made-up dungeon. Run with: gradlew coreCheck */
public final class CoreCheck {
    private static int passed;

    static final class FakeWorld implements BlockView, DungeonWorld {
        final Map<Long, Byte> blocks = new HashMap<>();
        final Map<Long, DoorType> doorBlocks = new HashMap<>();
        int loadedMaxX = Integer.MAX_VALUE;

        static long key(int x, int y, int z) { return ((long) (x + 2000) << 40) | ((long) (z + 2000) << 16) | y; }
        void set(int x, int y, int z, byte kind) { blocks.put(key(x, y, z), kind); }
        void fill(int x1, int y1, int z1, int x2, int y2, int z2, byte kind) {
            for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(x, y, z, kind);
        }
        @Override public byte kindAt(int x, int y, int z) { return blocks.getOrDefault(key(x, y, z), EMPTY); }
        @Override public boolean isLoaded(int x, int z) { return x <= loadedMaxX; }
        @Override public int highestY(int x, int z) {
            for (int y = 200; y > 0; y--) if (kindAt(x, y, z) != EMPTY) return y;
            return 0;
        }
        @Override public DoorType doorTypeAt(int x, int y, int z) { return doorBlocks.getOrDefault(key(x, y, z), DoorType.NORMAL); }

        /** 31x31 room with floor at 68, walls and a roof at 100. */
        void room(int cell) {
            int cx = DungeonGrid.centerX(cell), cz = DungeonGrid.centerZ(cell);
            fill(cx - 15, 68, cz - 15, cx + 15, 100, cz + 15, FULL);
            fill(cx - 14, 69, cz - 14, cx + 14, 99, cz + 14, EMPTY);
        }
        void door(int a, int b, DoorType type) {
            int x = (DungeonGrid.centerX(a) + DungeonGrid.centerX(b)) / 2, z = (DungeonGrid.centerZ(a) + DungeonGrid.centerZ(b)) / 2;
            boolean alongX = b == a + 1;
            int rx = alongX ? 2 : 1, rz = alongX ? 1 : 2;
            fill(x - rx, 68, z - rz, x + rx, 68, z + rz, FULL);
            boolean closed = type == DoorType.WITHER || type == DoorType.BLOOD;
            fill(x - rx, 69, z - rz, x + rx, 72, z + rz, EMPTY);
            if (closed) fill(x - 1, 69, z - 1, x + 1, 72, z + 1, FULL);
            fill(x - rx, 73, z - rz, x + rx, 73, z + rz, FULL);
            if (type != DoorType.NORMAL) doorBlocks.put(key(x, 69, z), type);
        }
        void join(int a, int b) {
            int x = (DungeonGrid.centerX(a) + DungeonGrid.centerX(b)) / 2, z = (DungeonGrid.centerZ(a) + DungeonGrid.centerZ(b)) / 2;
            boolean alongX = b == a + 1;
            int rx = alongX ? 1 : 14, rz = alongX ? 14 : 1;
            fill(x - rx, 68, z - rz, x + rx, 68, z + rz, FULL);
            fill(x - rx, 69, z - rz, x + rx, 99, z + rz, EMPTY);
            fill(x - rx, 100, z - rz, x + rx, 100, z + rz, FULL);
        }
    }

    /** Entrance 0 -> room 1+2 (1x2) -> wither -> 8 -> blood door -> 14, with side rooms 6 and 9. */
    private static FakeWorld dungeon() {
        FakeWorld w = new FakeWorld();
        for (int cell : new int[]{0, 1, 2, 6, 8, 9, 14}) w.room(cell);
        w.door(0, 1, DoorType.ENTRANCE);
        w.door(0, 6, DoorType.NORMAL);
        w.join(1, 2);
        w.door(2, 8, DoorType.WITHER);
        w.door(8, 9, DoorType.NORMAL);
        w.door(8, 14, DoorType.BLOOD);
        return w;
    }

    public static void main(String[] args) {
        FakeWorld w = dungeon();
        DungeonGrid grid = new DungeonGrid();
        grid.scan(w);
        check("rooms", grid.roomCount() == 6);
        check("doors", grid.doors().size() == 5);
        check("1x2 joined", grid.sameRoom(1, 2) && !grid.sameRoom(0, 1));
        check("blood cell from entrance", BloodRoute.bloodCell(grid, -1) == 14);
        check("blood cell does not flip when standing in blood", BloodRoute.bloodCell(grid, 14) == 14);
        List<Door> route = BloodRoute.doorsBetween(grid, 0, 14);
        check("route order", route != null && route.stream().map(Door::type).toList()
            .equals(List.of(DoorType.ENTRANCE, DoorType.WITHER, DoorType.BLOOD)));
        check("route from side room", BloodRoute.doorsBetween(grid, 9, 14).size() == 2);
        check("already there", BloodRoute.doorsBetween(grid, 14, 14).isEmpty());

        // Chunks arriving late: nothing is known at first, then the scan catches up.
        FakeWorld late = dungeon();
        late.loadedMaxX = DungeonGrid.centerX(1);
        DungeonGrid lateGrid = new DungeonGrid();
        lateGrid.scan(late);
        check("no blood before its chunks load", BloodRoute.bloodCell(lateGrid, 0) == -1);
        late.loadedMaxX = Integer.MAX_VALUE;
        lateGrid.scan(late);
        check("blood after chunks load", BloodRoute.bloodCell(lateGrid, 0) == 14);

        // An opened door keeps its type because links are only read once.
        w.doorBlocks.clear();
        grid.scan(w);
        check("door type remembered", BloodRoute.bloodDoor(grid) != null);

        check("cell edges", DungeonGrid.cellAt(-185, -185) == 0 && DungeonGrid.cellAt(-201, -185) == 0
            && DungeonGrid.cellAt(-202, -185) == -1 && DungeonGrid.cellAt(-169, -185) == 1 && DungeonGrid.cellAt(7, -185) == -1);

        plannerChecks();
        keyChecks();
        pathChecks();
        gateChecks();

        List<Line.Point> corner = Line.fromNodes(List.of(node(0, 0, 0), node(4, 0, 0), node(4, 0, 4)), 0);
        List<Line.Point> smooth = Line.smooth(corner);
        check("smoothing keeps ends", smooth.get(0).equals(corner.get(0)) && smooth.get(smooth.size() - 1).equals(corner.get(2)));
        check("smoothing cuts the corner", !smooth.contains(corner.get(1)));
        System.out.println("All " + passed + " checks passed");
    }

    private static void plannerChecks() {
        FakeWorld w = dungeon();
        // A wall with one opening inside the 1x2 room, so a straight line would be wrong.
        int cx = DungeonGrid.centerX(2), cz = DungeonGrid.centerZ(2);
        w.fill(cx - 14, 69, cz + 5, cx + 12, 99, cz + 5, BlockView.FULL);
        DungeonGrid grid = new DungeonGrid();
        grid.scan(w);
        RoutePlanner planner = new RoutePlanner(grid, w);
        double x = DungeonGrid.centerX(0) + 0.5, z = DungeonGrid.centerZ(0) + 0.5;
        long started = System.nanoTime();
        for (int tick = 0; tick < 10; tick++) planner.update(tick, x, 69, z);
        System.out.println("     10 planner ticks: " + (System.nanoTime() - started) / 1_000_000 + " ms");
        check("planner routes", planner.status() == RoutePlanner.Status.ROUTING && planner.segments().size() == 4);
        check("every piece is walkable, closed doors included", planner.segments().stream().allMatch(RoutePlanner.Segment::walkable));
        boolean clear = true;
        for (RoutePlanner.Segment s : planner.segments()) for (Line.Point p : s.points()) {
            int bx = (int) Math.floor(p.x()), by = (int) Math.floor(p.y()), bz = (int) Math.floor(p.z());
            boolean door = grid.doors().stream().anyMatch(d -> d.fills(bx, by, bz));
            if (!door && w.kindAt(bx, by, bz) != BlockView.EMPTY) clear = false;
        }
        check("line never goes through walls", clear);
        boolean joined = true;
        for (int i = 1; i < planner.segments().size(); i++) {
            List<Line.Point> a = planner.segments().get(i - 1).points(), b = planner.segments().get(i).points();
            if (a.get(a.size() - 1).distance(b.get(0)) > 2.5) joined = false;
        }
        check("pieces meet at the doors", joined);
        double full = planner.remaining(x, 69, z);
        planner.update(20, DungeonGrid.centerX(8) + 0.5, 69, DungeonGrid.centerZ(8) + 0.5);
        check("gets shorter on the way", planner.remaining(DungeonGrid.centerX(8), 69, DungeonGrid.centerZ(8)) < full && planner.route().size() == 1);
        planner.update(30, DungeonGrid.centerX(14), 69, DungeonGrid.centerZ(14));
        check("arrives", planner.status() == RoutePlanner.Status.ARRIVED && planner.segments().isEmpty());
        planner.update(31, 500, 69, 500);
        check("outside the dungeon", planner.status() == RoutePlanner.Status.OUTSIDE);
        // Wall off the room completely: show a straight line and say so.
        w.fill(cx - 14, 69, cz + 5, cx + 14, 99, cz + 5, BlockView.FULL);
        w.fill(cx - 17, 69, cz + 5, cx - 15, 99, cz + 5, BlockView.FULL);
        w.fill(DungeonGrid.centerX(1) - 14, 69, cz + 5, DungeonGrid.centerX(1) + 14, 99, cz + 5, BlockView.FULL);
        RoutePlanner blocked = new RoutePlanner(grid, w);
        for (int tick = 0; tick < 10; tick++) blocked.update(tick, x, 69, z);
        check("blocked room falls back to a straight piece", blocked.segments().stream().filter(s -> !s.walkable()).count() == 1);
    }

    private static void keyChecks() {
        KeyTracker keys = new KeyTracker();
        String pickup = "§e§lRIGHT CLICK §7on §7a §8WITHER §7door§7 to open it. This key can only be used to open §a1§7 door!";
        keys.onChat(pickup);
        keys.onKeyTaken(DoorType.WITHER);
        check("one key from two sources", keys.held(DoorType.WITHER) == 1 && keys.held(DoorType.BLOOD) == 0);
        Door wither = new Door(0, 0, DoorType.WITHER, 0, 1);
        keys.onDoor(wither, true);
        keys.onDoor(wither, false);
        keys.onDoor(wither, false);
        keys.onChat("§a[MVP§c+§a] Someone§f opened a §8§lWITHER §fdoor!");
        check("one door uses one key", keys.held(DoorType.WITHER) == 0);
        keys.onKeyTaken(DoorType.WITHER);
        check("works without chat lines", new KeyTracker().held(DoorType.WITHER) == 0);
        KeyTracker silent = new KeyTracker();
        silent.onDoor(wither, false);
        silent.onKeyTaken(DoorType.WITHER);
        check("door that was already open costs nothing", silent.held(DoorType.WITHER) == 1);
        silent.onChat("§cThe §c§lBLOOD DOOR§c has been opened!");
        silent.onChat("Player: give me a WITHER door!");
        check("other chat is ignored", silent.held(DoorType.WITHER) == 1 && silent.held(DoorType.BLOOD) == 0);
        check("key names", KeyTracker.keyType("§8Wither Key") == DoorType.WITHER && KeyTracker.keyType("Blood Key") == DoorType.BLOOD
            && KeyTracker.keyType("Wither Essence") == null);

        FakeWorld w = dungeon();
        DungeonGrid grid = new DungeonGrid();
        grid.scan(w);
        KeyPlanner planner = new KeyPlanner(grid, w);
        double x = DungeonGrid.centerX(1), z = DungeonGrid.centerZ(1);
        KeyPlanner.Target near = new KeyPlanner.Target(1, KeyPlanner.Kind.MOB, x + 10, 71, z), far = new KeyPlanner.Target(2, KeyPlanner.Kind.MOB, x + 30, 71, z),
            elsewhere = new KeyPlanner.Target(3, KeyPlanner.Kind.MOB, DungeonGrid.centerX(0) + 13, 71, z), key = new KeyPlanner.Target(4, KeyPlanner.Kind.KEY, x + 25, 70, z + 3);
        planner.update(0, x, 69, z, true, List.of(far, elsewhere, near));
        check("closest starred mob", planner.target().id() == 1 && planner.segment().walkable());
        planner.update(1, x + 18, 69, z, true, List.of(far, near));
        check("does not flicker between mobs", planner.target().id() == 1);
        planner.update(2, x, 69, z, true, List.of(far, elsewhere));
        check("next mob after a kill", planner.target().id() == 2);
        planner.update(3, x, 69, z, true, List.of(elsewhere));
        check("mobs in other rooms are left out", planner.target() == null && planner.segment() == null);
        planner.update(4, x, 69, z, false, List.of(near));
        check("no mob path with a key in hand", planner.target() == null);
        planner.update(5, x, 69, z, true, List.of(near, key));
        check("dropped key comes first", planner.target().id() == 4);
        planner.update(6, DungeonGrid.centerX(0), 69, z, true, List.of(key));
        planner.update(60, DungeonGrid.centerX(0), 69, z, true, List.of(key));
        check("key in the next room", planner.segment().walkable());
    }

    private static void pathChecks() {
        FakeWorld w = new FakeWorld();
        w.fill(0, 10, 0, 30, 10, 30, BlockView.FULL);
        w.fill(15, 11, 0, 15, 20, 28, BlockView.FULL);
        List<PathFinder.Node> path = finder(w).find(node(5, 11, 5), node(25, 11, 5), 0, 50_000);
        check("walks around a wall", path != null && path.stream().anyMatch(n -> n.z() > 28));
        check("never inside blocks", path.stream().allMatch(n -> w.kindAt(n.x(), n.y(), n.z()) == BlockView.EMPTY
            && w.kindAt(n.x(), n.y() + 1, n.z()) == BlockView.EMPTY));
        w.fill(15, 11, 29, 15, 20, 30, BlockView.FULL);
        check("no path through a full wall", finder(w).find(node(5, 11, 5), node(25, 11, 5), 0, 50_000) == null);

        FakeWorld steps = new FakeWorld();
        steps.fill(0, 10, 0, 5, 10, 4, BlockView.FULL);
        for (int i = 0; i < 5; i++) steps.fill(6 + i, 11 + i, 0, 6 + i, 11 + i, 4, BlockView.FULL);
        steps.fill(11, 15, 0, 20, 15, 4, BlockView.FULL);
        check("climbs steps", finder(steps).find(node(1, 11, 2), node(18, 16, 2), 0, 50_000) != null);
        check("drops down", finder(steps).find(node(18, 16, 2), node(1, 11, 2), 0, 50_000) != null);
        steps.fill(12, 15, 0, 13, 15, 4, BlockView.EMPTY);
        check("jumps a two-block gap", finder(steps).find(node(1, 11, 2), node(18, 16, 2), 0, 50_000) != null);
        steps.fill(14, 15, 0, 15, 15, 4, BlockView.EMPTY);
        check("does not jump four blocks", finder(steps).find(node(1, 11, 2), node(18, 16, 2), 0, 50_000) == null);

        FakeWorld lava = new FakeWorld();
        lava.fill(0, 10, 0, 20, 10, 4, BlockView.FULL);
        lava.fill(8, 11, 0, 13, 11, 4, BlockView.LAVA);
        check("refuses lava", finder(lava).find(node(1, 11, 2), node(18, 11, 2), 0, 50_000) == null);

        FakeWorld ladder = new FakeWorld();
        ladder.fill(0, 10, 0, 8, 10, 4, BlockView.FULL);
        ladder.fill(9, 10, 0, 20, 18, 4, BlockView.FULL);
        ladder.fill(8, 11, 2, 8, 18, 2, BlockView.CLIMB);
        check("uses ladders", finder(ladder).find(node(1, 11, 2), node(15, 19, 2), 0, 50_000) != null);
        check("snaps a player in the air to the floor", node(3, 11, 2).equals(finder(ladder).snap(node(3, 17, 2))));
    }

    private static void gateChecks() {
        check("the Hypixel addresses from the game log are blocked", !ServerGate.isAllowed("mc.hypixel.net", null) && !ServerGate.isAllowed("stuck.hypixel.net:25565", null));
        check("blocks Hypixel", !ServerGate.isAllowed("mc.hypixel.net", null) && !ServerGate.isAllowed("HYPIXEL.NET:25565", null)
            && !ServerGate.isAllowed("alpha.hypixel.net.", null) && !ServerGate.isAllowed("stuck.hypixel.net", null));
        check("blocks Hypixel behind another address", !ServerGate.isAllowed("1.2.3.4", "Hypixel BungeeCord"));
        check("allows others", ServerGate.isAllowed("play.practice.example", "Paper") && ServerGate.isAllowed(null, null)
            && ServerGate.isAllowed("nothypixel.net", null));
    }

    private static PathFinder finder(FakeWorld w) {
        return new PathFinder(w, (x, z) -> true, -2, 0, -2, 32, 40, 32);
    }

    private static PathFinder.Node node(int x, int y, int z) { return new PathFinder.Node(x, y, z); }

    private static void check(String name, boolean ok) {
        if (!ok) throw new AssertionError("FAILED: " + name);
        passed++;
        System.out.println("ok   " + name);
    }
}

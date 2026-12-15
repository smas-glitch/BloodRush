package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the line from the player to the Blood Room up to date. The route is split at the doors;
 * each piece is searched once and kept, and only the piece the player is in is searched again.
 * At most one search runs per tick.
 */
public final class RoutePlanner {
    public enum Status { SEARCHING_BLOOD, NOT_CONNECTED, ROUTING, ARRIVED, OUTSIDE }

    /** {@code walkable} is false when no path was found and the points are just a straight line. */
    public record Segment(List<Line.Point> points, boolean walkable) {}

    private static final int RETRY_TICKS = 40;
    private static final double OFF_PATH = 4;
    private static final double LIFT = 0.6;

    private record Leg(Segment segment, long tick) {}

    private record LegKey(int fromX, int fromZ, int toX, int toZ) {}

    private final DungeonGrid grid;
    private final RoomSearch search;
    private final Map<LegKey, Leg> legs = new HashMap<>();
    private Leg playerLeg;
    private PathFinder.Node playerTarget;
    private int bloodCell = -1;
    private Status status = Status.SEARCHING_BLOOD;
    private List<Segment> segments = List.of();
    private List<Door> route = List.of();

    public RoutePlanner(DungeonGrid grid, BlockView blocks) {
        this.grid = grid;
        search = new RoomSearch(grid, blocks);
    }

    public void reset() {
        legs.clear();
        playerLeg = null;
        playerTarget = null;
        bloodCell = -1;
        stop(Status.SEARCHING_BLOOD);
    }

    public void update(long tick, double px, double py, double pz) {
        PathFinder.Node player = new PathFinder.Node((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz));
        int cell = DungeonGrid.cellAt(player.x(), player.z());
        if (cell < 0) {
            stop(Status.OUTSIDE);
            return;
        }
        if (bloodCell < 0) bloodCell = BloodRoute.bloodCell(grid, cell);
        if (bloodCell < 0) {
            stop(BloodRoute.bloodDoor(grid) == null ? Status.SEARCHING_BLOOD : Status.NOT_CONNECTED);
            return;
        }
        if (grid.sameRoom(cell, bloodCell)) {
            stop(Status.ARRIVED);
            return;
        }
        List<Door> doors = BloodRoute.doorsBetween(grid, cell, bloodCell);
        if (doors == null) {
            stop(Status.NOT_CONNECTED);
            return;
        }
        status = Status.ROUTING;
        route = doors;

        boolean searched = updatePlayerLeg(tick, cell, player, new Line.Point(px, py, pz), at(doors.get(0)));
        List<Segment> result = new ArrayList<>();
        result.add(playerLeg.segment);
        int room = cell;
        for (int i = 0; i < doors.size(); i++) {
            Door door = doors.get(i);
            room = grid.sameRoom(door.cellA(), room) ? door.cellB() : door.cellA();
            PathFinder.Node to = i + 1 < doors.size() ? at(doors.get(i + 1)) : insideBlood(door);
            LegKey key = new LegKey(door.x(), door.z(), to.x(), to.z());
            Leg leg = legs.get(key);
            boolean stale = leg == null || !leg.segment.walkable && tick - leg.tick >= RETRY_TICKS;
            if (stale && !searched) {
                leg = new Leg(search(room, at(door), to), tick);
                legs.put(key, leg);
                searched = true;
            }
            result.add(leg != null ? leg.segment : straight(at(door), to));
        }
        segments = result;
    }

    private boolean updatePlayerLeg(long tick, int cell, PathFinder.Node player, Line.Point exact, PathFinder.Node target) {
        if (playerLeg != null && target.equals(playerTarget)) {
            List<Line.Point> points = playerLeg.segment.points;
            if (!playerLeg.segment.walkable) {
                if (tick - playerLeg.tick < RETRY_TICKS) {
                    playerLeg = new Leg(straight(player, target), playerLeg.tick);
                    return false;
                }
            } else if (points.get(Line.nearest(points, exact)).distance(exact) <= OFF_PATH) {
                return false;
            }
        }
        playerTarget = target;
        playerLeg = new Leg(search(cell, player, target), tick);
        return true;
    }

    private Segment search(int cell, PathFinder.Node from, PathFinder.Node to) {
        List<PathFinder.Node> path = search.find(List.of(cell), from, to, 1, false);
        if (path == null) return straight(from, to);
        return new Segment(Line.smooth(Line.smooth(Line.fromNodes(path, LIFT))), true);
    }

    private static Segment straight(PathFinder.Node from, PathFinder.Node to) {
        return new Segment(Line.fromNodes(List.of(from, to), LIFT + 1), false);
    }

    private static PathFinder.Node at(Door door) {
        return new PathFinder.Node(door.x(), Door.FLOOR_Y, door.z());
    }

    /** Just past the Blood Door, so the line clearly goes in. */
    private PathFinder.Node insideBlood(Door door) {
        int dx = Integer.signum(DungeonGrid.centerX(bloodCell) - door.x());
        int dz = Integer.signum(DungeonGrid.centerZ(bloodCell) - door.z());
        return new PathFinder.Node(door.x() + dx * 5, Door.FLOOR_Y, door.z() + dz * 5);
    }

    private void stop(Status reason) {
        status = reason;
        segments = List.of();
        route = List.of();
        playerLeg = null;
    }

    public Status status() { return status; }

    public List<Segment> segments() { return segments; }

    /** Doors still ahead, in order. */
    public List<Door> route() { return route; }

    /** Blocks left along the line from the given position. */
    public double remaining(double x, double y, double z) {
        double sum = 0;
        for (int i = 0; i < segments.size(); i++) {
            List<Line.Point> points = segments.get(i).points;
            sum += Line.length(points, i == 0 ? Line.nearest(points, new Line.Point(x, y, z)) : 0);
        }
        return sum;
    }
}

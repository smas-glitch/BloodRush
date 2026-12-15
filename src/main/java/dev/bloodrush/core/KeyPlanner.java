package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Path to whatever gets the team the next key: a key on the ground, else the closest starred mob in
 * the player's room. A room drops its key once all its starred mobs are dead, so they are done one by one.
 */
public final class KeyPlanner {
    public enum Kind { KEY, MOB }

    public record Target(int id, Kind kind, double x, double y, double z) {
        Line.Point point() {
            return new Line.Point(x, y, z);
        }
    }

    private static final int MIN_INTERVAL = 10;
    private static final int RETRY_TICKS = 40;
    private static final double OFF_PATH = 4;
    private static final double TARGET_MOVED = 3;
    /** Another mob has to be this much closer before the path switches to it. */
    private static final double SWITCH = 6;
    /** A little above the blood line, so both can be seen where they overlap. */
    private static final double LIFT = 0.8;

    private final DungeonGrid grid;
    private final RoomSearch search;
    private Target target;
    private Target searchedFor;
    private long searchedAt;
    private RoutePlanner.Segment segment;

    public KeyPlanner(DungeonGrid grid, BlockView blocks) {
        this.grid = grid;
        search = new RoomSearch(grid, blocks);
    }

    public void reset() {
        target = null;
        searchedFor = null;
        segment = null;
    }

    /** @param needKey whether the next locked door still needs a key; a key on the ground is shown anyway */
    public void update(long tick, double px, double py, double pz, boolean needKey, Collection<Target> targets) {
        Line.Point player = new Line.Point(px, py, pz);
        int cell = DungeonGrid.cellAt((int) Math.floor(px), (int) Math.floor(pz));
        target = cell < 0 ? null : choose(cell, player, needKey, targets);
        if (target == null) {
            reset();
            return;
        }
        if (segment != null && searchedFor != null && searchedFor.id == target.id) {
            long age = tick - searchedAt;
            if (age < MIN_INTERVAL) return;
            boolean moved = searchedFor.point().distance(target.point()) > TARGET_MOVED;
            if (segment.walkable() && !moved
                && segment.points().get(Line.nearest(segment.points(), player)).distance(player) <= OFF_PATH) return;
            if (!segment.walkable() && age < RETRY_TICKS) return;
        }
        searchedFor = target;
        searchedAt = tick;
        segment = path(cell, node(player), node(target.point()));
    }

    private Target choose(int cell, Line.Point player, boolean needKey, Collection<Target> targets) {
        Target key = null, mob = null, current = null;
        for (Target t : targets) {
            if (t.kind == Kind.KEY) {
                if (key == null || player.distance(t.point()) < player.distance(key.point())) key = t;
                continue;
            }
            int at = DungeonGrid.cellAt((int) Math.floor(t.x), (int) Math.floor(t.z));
            if (!needKey || at < 0 || !grid.sameRoom(at, cell)) continue;
            if (target != null && t.id == target.id) current = t;
            if (mob == null || player.distance(t.point()) < player.distance(mob.point())) mob = t;
        }
        if (key != null) return key;
        if (current != null && player.distance(current.point()) <= player.distance(mob.point()) + SWITCH) return current;
        return mob;
    }

    private RoutePlanner.Segment path(int cell, PathFinder.Node from, PathFinder.Node to) {
        List<Integer> cells = new ArrayList<>();
        cells.add(cell);
        int goalCell = DungeonGrid.cellAt(to.x(), to.z());
        List<Door> doors = goalCell < 0 ? null : BloodRoute.doorsBetween(grid, cell, goalCell);
        if (doors != null) for (Door door : doors) {
            cells.add(door.cellA());
            cells.add(door.cellB());
        }
        List<PathFinder.Node> path = doors == null ? null : search.find(cells, from, to, 1, true);
        if (path == null) return new RoutePlanner.Segment(Line.fromNodes(List.of(from, to), LIFT + 1), false);
        return new RoutePlanner.Segment(Line.smooth(Line.smooth(Line.fromNodes(path, LIFT))), true);
    }

    private static PathFinder.Node node(Line.Point p) {
        return new PathFinder.Node((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
    }

    public Target target() { return target; }

    public RoutePlanner.Segment segment() { return segment; }
}

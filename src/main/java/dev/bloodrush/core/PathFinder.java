package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * A* for a walking player: steps, drops, short jumps, ladders and water. Works inside a fixed box
 * and only visits columns that {@link Area} allows.
 */
public final class PathFinder {
    public interface Area {
        boolean contains(int x, int z);
    }

    /** Feet position in block coordinates. */
    public record Node(int x, int y, int z) {}

    private static final int MAX_DROP = 25;
    private static final int MAX_JUMP = 3;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private final BlockView view;
    private final Area area;
    private final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    /** Block kinds read so far, offset by one so that 0 means "not read". */
    private final byte[] kinds;
    private final float[] cost;
    private final int[] previous;
    private final PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
    private int goalX, goalZ;

    public PathFinder(BlockView view, Area area, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.view = view;
        this.area = area;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        sizeX = maxX - minX + 1;
        sizeY = maxY - minY + 1;
        sizeZ = maxZ - minZ + 1;
        int volume = sizeX * sizeY * sizeZ;
        kinds = new byte[volume];
        cost = new float[volume];
        previous = new int[volume];
    }

    /** Path from start to within {@code tolerance} blocks of the goal, or null if there is none within the budget. */
    public List<Node> find(Node start, Node goal, int tolerance, int maxNodes) {
        Node from = snap(start);
        if (from == null) return null;
        Arrays.fill(cost, Float.MAX_VALUE);
        Arrays.fill(previous, -1);
        open.clear();
        goalX = goal.x;
        goalZ = goal.z;

        int startIndex = index(from.x, from.y, from.z);
        cost[startIndex] = 0;
        push(startIndex, from.x, from.z, 0);

        for (int visited = 0; visited < maxNodes && !open.isEmpty(); ) {
            long[] entry = open.poll();
            int current = (int) entry[1];
            float g = Float.intBitsToFloat((int) entry[2]);
            if (g > cost[current]) continue;
            visited++;
            int x = xOf(current), y = yOf(current), z = zOf(current);
            if (Math.abs(x - goal.x) <= tolerance && Math.abs(z - goal.z) <= tolerance && Math.abs(y - goal.y) <= tolerance + 1) {
                return trace(current);
            }
            expand(current, x, y, z, g);
        }
        return null;
    }

    private void expand(int from, int x, int y, int z, float g) {
        byte here = kind(x, y, z);
        boolean swimOrClimb = here == BlockView.WATER || here == BlockView.CLIMB;
        if (swimOrClimb) {
            if (passable(x, y + 2, z)) reach(from, x, y + 1, z, g + 1.5f);
            if (passable(x, y - 1, z)) reach(from, x, y - 1, z, g + 1f);
        }

        boolean headroom = passable(x, y + 2, z);
        for (int i = 0; i < DIRS.length; i++) {
            int dx = DIRS[i][0], dz = DIRS[i][1];
            boolean diagonal = i >= 4;
            if (diagonal && !(bodyFits(x + dx, y, z) && bodyFits(x, y, z + dz))) continue;
            float step = diagonal ? 1.414f : 1f;
            int nx = x + dx, nz = z + dz;
            if (!area.contains(nx, nz)) continue;

            if (bodyFits(nx, y, nz)) {
                if (standable(nx, y, nz)) {
                    reach(from, nx, y, nz, g + step * (kind(nx, y, nz) == BlockView.WATER ? 2f : 1f));
                } else if (!diagonal) {
                    drop(from, nx, y, nz, g + step);
                    if (headroom) jump(from, x, y, z, dx, dz, g);
                }
            } else if (!diagonal && headroom && standable(nx, y + 1, nz)) {
                reach(from, nx, y + 1, nz, g + step + 0.6f);
            }
        }
    }

    private void drop(int from, int x, int y, int z, float g) {
        for (int fall = 1; fall <= MAX_DROP; fall++) {
            if (!passable(x, y - fall, z)) return;
            if (standable(x, y - fall, z)) {
                reach(from, x, y - fall, z, g + 0.4f * fall);
                return;
            }
        }
    }

    private void jump(int from, int x, int y, int z, int dx, int dz, float g) {
        for (int length = 2; length <= MAX_JUMP; length++) {
            int nx = x + dx * length, nz = z + dz * length;
            if (!area.contains(nx, nz)) return;
            if (!bodyFits(nx, y, nz) || !passable(nx, y + 2, nz)) return;
            if (standable(nx, y, nz)) {
                reach(from, nx, y, nz, g + length + 2f);
                return;
            }
        }
    }

    private void reach(int from, int x, int y, int z, float g) {
        if (!inBox(x, y, z)) return;
        int index = index(x, y, z);
        if (g >= cost[index]) return;
        cost[index] = g;
        previous[index] = from;
        push(index, x, z, g);
    }

    private void push(int index, int x, int z, float g) {
        double ahead = Math.hypot(x - goalX, z - goalZ);
        open.add(new long[]{(long) ((g + ahead) * 1024), index, Float.floatToIntBits(g)});
    }

    private List<Node> trace(int index) {
        List<Node> path = new ArrayList<>();
        for (int i = index; i >= 0; i = previous[i]) path.add(new Node(xOf(i), yOf(i), zOf(i)));
        Collections.reverse(path);
        return path;
    }

    /** Nearest place to stand: straight down first (the player may be in the air), then close by. */
    public Node snap(Node at) {
        for (int radius = 0; radius <= 2; radius++) {
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                for (int y = at.y + 1; y >= at.y - MAX_DROP; y--) {
                    if (inBox(at.x + dx, y, at.z + dz) && standable(at.x + dx, y, at.z + dz)) {
                        return new Node(at.x + dx, y, at.z + dz);
                    }
                    if (y < at.y && !passable(at.x + dx, y, at.z + dz)) break;
                }
            }
        }
        return null;
    }

    private boolean standable(int x, int y, int z) {
        if (!bodyFits(x, y, z)) return false;
        byte feet = kind(x, y, z);
        if (feet == BlockView.LOW || feet == BlockView.WATER || feet == BlockView.CLIMB) return true;
        byte below = kind(x, y - 1, z);
        return below == BlockView.FULL || below == BlockView.TALL;
    }

    private boolean bodyFits(int x, int y, int z) {
        byte feet = kind(x, y, z);
        return (passableKind(feet) || feet == BlockView.LOW) && passable(x, y + 1, z);
    }

    private boolean passable(int x, int y, int z) {
        return passableKind(kind(x, y, z));
    }

    private static boolean passableKind(byte kind) {
        return kind == BlockView.EMPTY || kind == BlockView.WATER || kind == BlockView.CLIMB;
    }

    /** Outside the box counts as solid, so nothing ever leaves it. */
    private byte kind(int x, int y, int z) {
        if (!inBox(x, y, z)) return BlockView.FULL;
        int index = index(x, y, z);
        if (kinds[index] == 0) kinds[index] = (byte) (view.kindAt(x, y, z) + 1);
        return (byte) (kinds[index] - 1);
    }

    private boolean inBox(int x, int y, int z) {
        return x >= minX && y >= minY && z >= minZ && x < minX + sizeX && y < minY + sizeY && z < minZ + sizeZ;
    }

    private int index(int x, int y, int z) {
        return ((y - minY) * sizeZ + (z - minZ)) * sizeX + (x - minX);
    }

    private int xOf(int index) { return index % sizeX + minX; }
    private int zOf(int index) { return index / sizeX % sizeZ + minZ; }
    private int yOf(int index) { return index / sizeX / sizeZ + minY; }
}

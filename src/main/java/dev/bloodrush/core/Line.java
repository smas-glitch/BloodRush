package dev.bloodrush.core;

import java.util.ArrayList;
import java.util.List;

/** Turns block paths into a smooth line. */
public final class Line {
    private Line() {}

    public record Point(double x, double y, double z) {
        public double distance(Point o) {
            return Math.sqrt((x - o.x) * (x - o.x) + (y - o.y) * (y - o.y) + (z - o.z) * (z - o.z));
        }

        Point towards(Point o, double t) {
            return new Point(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t);
        }
    }

    public static List<Point> fromNodes(List<PathFinder.Node> nodes, double lift) {
        List<Point> points = new ArrayList<>(nodes.size());
        for (PathFinder.Node n : nodes) points.add(new Point(n.x() + 0.5, n.y() + lift, n.z() + 0.5));
        return points;
    }

    /** Chaikin corner cutting. Keeps both ends and never moves the line more than a fraction of a block. */
    public static List<Point> smooth(List<Point> points) {
        if (points.size() < 3) return points;
        List<Point> out = new ArrayList<>(points.size() * 2);
        out.add(points.get(0));
        for (int i = 0; i < points.size() - 1; i++) {
            Point a = points.get(i), b = points.get(i + 1);
            if (i > 0) out.add(a.towards(b, 0.25));
            if (i < points.size() - 2) out.add(a.towards(b, 0.75));
        }
        out.add(points.get(points.size() - 1));
        return out;
    }

    public static int nearest(List<Point> points, Point to) {
        int best = 0;
        for (int i = 1; i < points.size(); i++) {
            if (points.get(i).distance(to) < points.get(best).distance(to)) best = i;
        }
        return best;
    }

    public static double length(List<Point> points, int from) {
        double sum = 0;
        for (int i = from; i < points.size() - 1; i++) sum += points.get(i).distance(points.get(i + 1));
        return sum;
    }
}

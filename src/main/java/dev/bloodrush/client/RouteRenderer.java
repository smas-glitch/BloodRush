package dev.bloodrush.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bloodrush.core.Line;
import dev.bloodrush.core.RoutePlanner;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Draws world-space lines. The blood route is red, or orange where it is only a direction; the key path is
 * black; boxes are white.
 */
final class RouteRenderer {
    private static final float PATH_WIDTH = 5f, BOX_WIDTH = 2.5f;
    private static final int BOX = 0xFFFFFF;

    private record Edge(Line.Point a, Line.Point b, int rgb, float width) {}

    private final List<Edge> normal = new ArrayList<>();
    private final List<Edge> onTop = new ArrayList<>();

    void bloodLine(List<RoutePlanner.Segment> segments) {
        addPath(normal, segments, 0xFF1E1E, 0xFF961E);
    }

    void keyPath(RoutePlanner.Segment segment) {
        addPath(normal, List.of(segment), 0x000000, 0x000000);
    }

    /** Box around a key or mob, given the top of its head. */
    void box(Vec3 top, boolean throughWalls) {
        box(throughWalls ? onTop : normal, top.x - 0.6, top.y - 1.8, top.z - 0.6, top.x + 0.6, top.y + 0.4, top.z + 0.6, BOX);
    }

    void draw(LevelRenderContext context) {
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack matrices = context.poseStack();
        matrices.pushPose();
        matrices.translate(-camera.x, -camera.y, -camera.z);
        if (!normal.isEmpty()) context.submitNodeCollector().submitCustomGeometry(matrices, RenderTypes.lines(), (pose, buffer) -> {
            for (Edge edge : normal) edge(pose, buffer, edge);
        });
        // Not the ALWAYS_ON_TOP phase: 26.3 skips it unless Minecraft itself draws something there.
        if (!onTop.isEmpty()) context.submitNodeCollector().submitCustom(SubmitRenderPhases.AFTER_TERRAIN,
            new CustomFeatureRenderer.Submit(matrices.last().copy(), ThroughWalls.LINES, (pose, buffer) -> {
                for (Edge edge : onTop) edge(pose, buffer, edge);
            }));
        matrices.popPose();
    }

    private static void addPath(List<Edge> edges, List<RoutePlanner.Segment> segments, int pathColor, int guessColor) {
        Minecraft mc = Minecraft.getInstance();
        Line.Point last = null;
        for (int i = 0; i < segments.size(); i++) {
            List<Line.Point> points = segments.get(i).points();
            int color = segments.get(i).walkable() ? pathColor : guessColor;
            int first = 0;
            if (i == 0) { // leave out what the player already walked
                Vec3 feet = mc.player.position();
                first = Math.min(Line.nearest(points, new Line.Point(feet.x, feet.y, feet.z)) + 1, points.size() - 1);
            } else if (last != null) {
                edges.add(new Edge(last, points.get(0), color, PATH_WIDTH));
            }
            for (int j = first; j < points.size() - 1; j++) edges.add(new Edge(points.get(j), points.get(j + 1), color, PATH_WIDTH));
            last = points.get(points.size() - 1);
        }
    }

    private static void box(List<Edge> edges, double x1, double y1, double z1, double x2, double y2, double z2, int rgb) {
        double[][] corners = {{x1, z1}, {x2, z1}, {x2, z2}, {x1, z2}};
        for (int i = 0; i < 4; i++) {
            double[] a = corners[i], b = corners[(i + 1) % 4];
            edges.add(new Edge(new Line.Point(a[0], y1, a[1]), new Line.Point(b[0], y1, b[1]), rgb, BOX_WIDTH));
            edges.add(new Edge(new Line.Point(a[0], y2, a[1]), new Line.Point(b[0], y2, b[1]), rgb, BOX_WIDTH));
            edges.add(new Edge(new Line.Point(a[0], y1, a[1]), new Line.Point(a[0], y2, a[1]), rgb, BOX_WIDTH));
        }
    }

    private static void edge(PoseStack.Pose pose, VertexConsumer buffer, Edge edge) {
        double length = edge.a.distance(edge.b);
        if (length < 1e-4) return;
        float nx = (float) ((edge.b.x() - edge.a.x()) / length);
        float ny = (float) ((edge.b.y() - edge.a.y()) / length);
        float nz = (float) ((edge.b.z() - edge.a.z()) / length);
        for (Line.Point p : List.of(edge.a, edge.b)) {
            buffer.addVertex(pose.pose(), (float) p.x(), (float) p.y(), (float) p.z())
                .setColor(edge.rgb >> 16 & 255, edge.rgb >> 8 & 255, edge.rgb & 255, 255)
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(edge.width);
        }
    }
}

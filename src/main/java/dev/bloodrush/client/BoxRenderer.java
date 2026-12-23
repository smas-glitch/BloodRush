package dev.bloodrush.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Filled and outlined boxes and floating titles, drawn the way Odin's RenderUtils draws them
 * (BSD 3-Clause, see LICENSE-Odin.txt): with a depth check they hide behind blocks, without one they show through walls.
 */
final class BoxRenderer {
    private record Box(AABB box, int argb, boolean filled, boolean depth, float width) {}

    private record Title(String text, Vec3 pos, float scale, boolean depth) {}

    private static final float FILL_INFLATE = 0.00005f;
    private final List<Box> boxes = new ArrayList<>();
    private final List<Title> titles = new ArrayList<>();

    void filled(AABB box, int argb, boolean depth) {
        boxes.add(new Box(box, argb, true, depth, 0));
    }

    void outline(AABB box, int argb, float width, boolean depth) {
        boxes.add(new Box(box, argb, false, depth, width));
    }

    /** Odin's FILLED_OUTLINE: the fill at half the alpha, the edges at full alpha. */
    void filledOutline(AABB box, int argb, float width, boolean depth) {
        int fill = (argb & 0xFFFFFF) | ((argb >>> 25) << 24);
        boxes.add(new Box(box.inflate(FILL_INFLATE), fill, true, depth, 0));
        outline(box, argb, width, depth);
    }

    void title(String text, Vec3 pos, float scale, boolean depth) {
        titles.add(new Title(text, pos, scale, depth));
    }

    boolean isEmpty() {
        return boxes.isEmpty() && titles.isEmpty();
    }

    void draw(LevelRenderContext context) {
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack matrices = context.poseStack();
        matrices.pushPose();
        matrices.translate(-camera.x, -camera.y, -camera.z);
        for (boolean depth : new boolean[]{true, false}) {
            for (boolean filled : new boolean[]{true, false}) {
                List<Box> group = new ArrayList<>();
                for (Box b : boxes) if (b.depth == depth && b.filled == filled) group.add(b);
                if (group.isEmpty()) continue;
                boolean opaque = group.stream().allMatch(b -> b.argb >>> 24 == 255);
                RenderType type = filled ? (depth ? RenderTypes.debugFilledBox() : ThroughWalls.QUADS)
                    : depth ? (opaque ? RenderTypes.lines() : RenderTypes.linesTranslucent()) : (opaque ? ThroughWalls.LINES : ThroughWalls.LINES_TRANSLUCENT);
                if (depth) context.submitNodeCollector().submitCustomGeometry(matrices, type, (pose, buffer) -> group.forEach(b -> emit(pose, buffer, b)));
                // Not the ALWAYS_ON_TOP phase: 26.3 skips it unless Minecraft itself draws something there.
                else context.submitNodeCollector().submitCustom(SubmitRenderPhases.AFTER_TERRAIN,
                    new CustomFeatureRenderer.Submit(matrices.last().copy(), type, (pose, buffer) -> group.forEach(b -> emit(pose, buffer, b))));
            }
        }
        matrices.popPose();
        for (Title t : titles) title(context, camera, t);
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer buffer, Box b) {
        float x0 = (float) b.box.minX, y0 = (float) b.box.minY, z0 = (float) b.box.minZ;
        float x1 = (float) b.box.maxX, y1 = (float) b.box.maxY, z1 = (float) b.box.maxZ;
        if (b.filled) {
            quad(pose, buffer, b.argb, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
            quad(pose, buffer, b.argb, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
            quad(pose, buffer, b.argb, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
            quad(pose, buffer, b.argb, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
            quad(pose, buffer, b.argb, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
            quad(pose, buffer, b.argb, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
            return;
        }
        float[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i], c = corners[(i + 1) % 4];
            line(pose, buffer, b, a[0], y0, a[1], c[0], y0, c[1]);
            line(pose, buffer, b, a[0], y1, a[1], c[0], y1, c[1]);
            line(pose, buffer, b, a[0], y0, a[1], a[0], y1, a[1]);
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int argb, float... v) {
        for (int i = 0; i < 12; i += 3) buffer.addVertex(pose.pose(), v[i], v[i + 1], v[i + 2]).setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    private static void line(PoseStack.Pose pose, VertexConsumer buffer, Box b, float ax, float ay, float az, float bx, float by, float bz) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-4f) return;
        for (float[] p : new float[][]{{ax, ay, az}, {bx, by, bz}}) {
            buffer.addVertex(pose.pose(), p[0], p[1], p[2])
                .setColor(b.argb >> 16 & 255, b.argb >> 8 & 255, b.argb & 255, b.argb >>> 24)
                .setNormal(pose, dx / length, dy / length, dz / length)
                .setLineWidth(b.width);
        }
    }

    /** Text that faces the camera. Same sizes as Odin's drawText. */
    private static void title(LevelRenderContext context, Vec3 camera, Title t) {
        Minecraft mc = Minecraft.getInstance();
        float scale = t.scale * 0.025f;
        FormattedCharSequence text = Language.getInstance().getVisualOrder(FormattedText.of(t.text));
        PoseStack matrices = context.poseStack();
        matrices.pushPose();
        matrices.last().pose()
            .translate((float) (t.pos.x - camera.x), (float) (t.pos.y - camera.y), (float) (t.pos.z - camera.z))
            .rotate(mc.gameRenderer.mainCamera().rotation())
            .scale(scale, -scale, scale);
        context.submitNodeCollector().submitText(matrices, -mc.font.width(t.text) / 2f, 0, text, true,
            t.depth ? Font.DisplayMode.POLYGON_OFFSET : Font.DisplayMode.SEE_THROUGH, 0xF000F0, -1, 0, 0);
        matrices.popPose();
    }
}

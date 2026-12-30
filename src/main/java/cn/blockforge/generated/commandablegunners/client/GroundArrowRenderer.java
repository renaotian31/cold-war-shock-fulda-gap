package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/** 将箭形裁到脚下的方块顶面；跨台阶时各段使用自己的高度，不用斜面跨过落差。 */
final class GroundArrowRenderer extends RenderType {
    private static final RenderType LAYER = create("cg_ground_arrow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES, 2048, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST).createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new BufferBuilder(2048));
    private static final double BORDER_LIFT = .016, FILL_LIFT = .028;
    private record Point(double x, double z) {
        double axis(boolean useX) { return useX ? x : z; }
    }
    private record Surface(double minX, double minZ, double maxX, double maxZ, double y) {
        boolean covers(double x, double z) { return x >= minX && x < maxX && z >= minZ && z < maxZ; }
    }
    private record Stamp(List<Point> points, int color, double lift) {}

    private GroundArrowRenderer() {
        super("cg_ground_arrow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES,
                2048, false, false, () -> {}, () -> {});
    }

    static List<Vec3> draw(RenderLevelStageEvent event, ClientLevel world, List<Vec3> slots, float yaw) {
        var positions = new ArrayList<Vec3>(slots.size());
        var vertices = BUFFER.getBuffer(LAYER);
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack().last().pose();
        for (var slot : slots) positions.add(drawSlot(vertices, pose, camera, world, slot, yaw));
        BUFFER.endBatch(LAYER);
        return positions;
    }

    private static Vec3 drawSlot(VertexConsumer vertices, Matrix4f pose, Vec3 camera, ClientLevel world, Vec3 slot, float yaw) {
        float localYaw = SableEntityRotationCompat.projectWorldYawToLocal(world, slot, yaw);
        Vec3 f = Vec3.directionFromRotation(0, localYaw);
        var outlineShaft = shaft(slot, f, -1.4, .51, .42);
        var outlineHead = head(slot, f, .42, 1.82, .91);
        var stamps = List.of(new Stamp(outlineShaft, TacticalPanel.DARK, BORDER_LIFT),
                new Stamp(outlineHead, TacticalPanel.DARK, BORDER_LIFT),
                new Stamp(shaft(slot, f, -1.29, .62, .30), TacticalPanel.TEXT, FILL_LIFT),
                new Stamp(head(slot, f, .54, 1.60, .67), TacticalPanel.TEXT, FILL_LIFT));
        double minX = slot.x, minZ = slot.z, maxX = slot.x, maxZ = slot.z;
        for (int i = 0; i < 2; i++) for (Point p : stamps.get(i).points) {
            minX = Math.min(minX, p.x); minZ = Math.min(minZ, p.z);
            maxX = Math.max(maxX, p.x); maxZ = Math.max(maxZ, p.z);
        }
        int slotY = Mth.floor(slot.y);
        double centerY = slot.y;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(minX); x <= Mth.floor(maxX); x++) for (int z = Mth.floor(minZ); z <= Mth.floor(maxZ); z++) {
            if (!world.hasChunkAt(pos.set(x, slotY, z))) continue;
            var faces = surfaces(world, pos, x, slotY, z);
            if (faces.isEmpty()) continue;
            if (x == Mth.floor(slot.x) && z == Mth.floor(slot.z)) {
                var center = topAt(faces, slot.x, slot.z);
                if (center != null) centerY = center.y;
            }
            if (faces.size() == 1) {
                paint(vertices, pose, camera, world, stamps, faces.get(0));
                continue;
            }
            // 楼梯等方块在同一格内有多个高度，按面的边界分区，每小块只画最高的可用顶面。
            var xs = new TreeSet<Double>();
            var zs = new TreeSet<Double>();
            for (var face : faces) {
                xs.add(face.minX); xs.add(face.maxX);
                zs.add(face.minZ); zs.add(face.maxZ);
            }
            var rows = new ArrayList<>(zs);
            Double left = null;
            for (double right : xs) {
                if (left != null) for (int i = 1; i < rows.size(); i++) {
                    double low = rows.get(i - 1), high = rows.get(i);
                    var face = topAt(faces, (left + right) * .5, (low + high) * .5);
                    if (face != null) paint(vertices, pose, camera, world, stamps, new Surface(left, low, right, high, face.y));
                }
                left = right;
            }
        }
        return SableEntityRotationCompat.projectCommandPositionToWorld(world, new Vec3(slot.x, centerY + FILL_LIFT, slot.z));
    }

    private static List<Surface> surfaces(ClientLevel world, BlockPos.MutableBlockPos pos, int x, int slotY, int z) {
        var faces = new ArrayList<Surface>();
        for (int y = slotY; y >= slotY - 4; y--) {
            pos.set(x, y, z);
            if (!world.isInWorldBounds(pos)) continue;
            var state = world.getBlockState(pos);
            var collision = state.getCollisionShape(world, pos);
            if (collision.isEmpty() && !state.is(Blocks.SNOW)) continue;
            // 采用承重方块的外形，避免标记沉进灵魂沙的表面或被雪层盖住。
            var shape = state.getShape(world, pos);
            boolean full = false;
            for (var box : (shape.isEmpty() ? collision : shape).toAabbs()) {
                double left = Math.max(0, box.minX), low = Math.max(0, box.minZ);
                double right = Math.min(1, box.maxX), high = Math.min(1, box.maxZ);
                if (left >= right || low >= high) continue;
                faces.add(new Surface(x + left, z + low, x + right, z + high, y + box.maxY));
                if (left == 0 && low == 0 && right == 1 && high == 1) full = true;
            }
            if (full) break;
        }
        faces.sort(Comparator.comparingDouble(Surface::y).reversed());
        return faces;
    }

    private static Surface topAt(List<Surface> faces, double x, double z) {
        for (var face : faces) if (face.covers(x, z)) return face;
        return null;
    }

    private static List<Point> shaft(Vec3 center, Vec3 forward, double start, double end, double halfWidth) {
        return List.of(point(center, forward, start, -halfWidth), point(center, forward, end, -halfWidth),
                point(center, forward, end, halfWidth), point(center, forward, start, halfWidth));
    }

    private static List<Point> head(Vec3 center, Vec3 forward, double base, double tip, double halfWidth) {
        return List.of(point(center, forward, base, -halfWidth), point(center, forward, tip, 0),
                point(center, forward, base, halfWidth));
    }

    private static Point point(Vec3 c, Vec3 f, double along, double across) {
        return new Point(c.x + f.x * along + f.z * across, c.z + f.z * along - f.x * across);
    }

    private static void paint(VertexConsumer vertices, Matrix4f pose, Vec3 camera, ClientLevel world,
                              List<Stamp> stamps, Surface face) {
        for (var stamp : stamps) {
            var polygon = clip(clip(clip(clip(stamp.points, true, face.minX, true), true, face.maxX, false),
                    false, face.minZ, true), false, face.maxZ, false);
            if (polygon.size() < 3) continue;
            var projected = new Vec3[polygon.size()];
            for (int i = 0; i < projected.length; i++) {
                var p = polygon.get(i);
                projected[i] = SableEntityRotationCompat.projectCommandPositionToWorld(world,
                        new Vec3(p.x, face.y + stamp.lift, p.z)).subtract(camera);
            }
            for (int i = 1; i + 1 < projected.length; i++) {
                vertex(vertices, pose, projected[0], stamp.color);
                vertex(vertices, pose, projected[i], stamp.color);
                vertex(vertices, pose, projected[i + 1], stamp.color);
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 p, int color) {
        out.vertex(pose, (float) p.x, (float) p.y, (float) p.z).color(color | 0xFF000000).endVertex();
    }

    private static List<Point> clip(List<Point> polygon, boolean useX, double boundary, boolean lower) {
        if (polygon.isEmpty()) return polygon;
        var result = new ArrayList<Point>(polygon.size() + 1);
        Point prev = polygon.get(polygon.size() - 1);
        double a = prev.axis(useX) - boundary;
        for (var point : polygon) {
            double b = point.axis(useX) - boundary;
            if ((lower ? a >= 0 : a <= 0) != (lower ? b >= 0 : b <= 0)) {
                double t = a / (a - b);
                result.add(useX ? new Point(boundary, Mth.lerp(t, prev.z, point.z))
                        : new Point(Mth.lerp(t, prev.x, point.x), boundary));
            }
            if (lower ? b >= 0 : b <= 0) result.add(point);
            prev = point;
            a = b;
        }
        return result;
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.TrenchConfig;
import cn.blockforge.generated.commandablegunners.TrenchGeometry;
import cn.blockforge.generated.commandablegunners.TrenchPlan;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 将半格采样条带裁到各自的碰撞顶面，左右边缘不共享高度。网格只在草稿变化时生成。 */
final class TrenchPreviewRenderer extends RenderType {
    private static final int BATCH_TRIANGLES = 2048;
    private static final RenderType LAYER = create("cg_trench_preview", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES, 98304, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setCullState(NO_CULL)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new BufferBuilder(98304));
    private static final double LIFT = .013, EDGE = .055, EPS = 1e-8;
    private static final PoseStack LABEL_POSE = new PoseStack();

    private TrenchPreviewRenderer() {
        super("cg_trench_preview", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 98304, false, false, () -> {}, () -> {});
    }

    private record XZ(double x, double z) {
        XZ mix(XZ b, double t) { return new XZ(Mth.lerp(t, x, b.x), Mth.lerp(t, z, b.z)); }
    }
    private record Section(XZ left, XZ right) {
        Section mix(Section b, double t) { return new Section(left.mix(b.left, t), right.mix(b.right, t)); }
    }
    private record Surface(double x, double z, double right, double far, double y) {}
    private record Terrain(List<Surface> surfaces, boolean invalid) {}
    private record Triangle(XZ a, XZ b, XZ c, double y, Long key, int layer, boolean invalid) {}
    record Preview(List<Triangle> mesh, Vec3 end, String text, Set<Long> outOfRange, TrenchConfig.Settings settings) {}

    static Preview prepare(Level level, TrenchPlan.Plan plan, TrenchConfig.Settings settings, Set<Long> outOfRange) {
        var path = plan.footprint().path();
        var builder = new Strip(level, plan, outOfRange);
        double radius = path.width() / 2.0;
        for (var trail : path.trails()) {
            var pts = trail.points();
            Section a = section(pts, 0, trail.closed(), radius);
            double accumulated = 0, nextTick = 1;
            for (int i = 1; i < pts.size(); i++) {
                Section b = section(pts, i, trail.closed(), radius);
                var from = pts.get(i - 1);
                var to = pts.get(i);
                double len = to.subtract(from).horizontalDistance();
                if (len < EPS) continue;
                int pieces = Math.max(1, Mth.ceil(len / settings.sampleSpacingBlocks()));
                Section last = a;
                for (int j = 1; j <= pieces; j++) {
                    double t = j / (double)pieces;
                    Section next = j == pieces ? b : a.mix(b, t);
                    builder.band(last, next, 0, 1, 0);
                    builder.band(last, next, 0, EDGE / path.width(), 1);
                    builder.band(last, next, 1 - EDGE / path.width(), 1, 1);
                    last = next;
                }
                while (nextTick < accumulated + len - EPS || i < pts.size() - 1 && nextTick <= accumulated + len + EPS) {
                    double at = Mth.clamp((nextTick - accumulated) / len, 0, 1);
                    var tickA = a.mix(b, Math.max(0, at - .027 / len));
                    var tickB = a.mix(b, Math.min(1, at + .027 / len));
                    double mark = Math.min(.24 / path.width(), .28);
                    builder.band(tickA, tickB, 0, mark, 2);
                    builder.band(tickA, tickB, 1 - mark, 1, 2);
                    nextTick++;
                }
                if (!trail.closed()) {
                    if (i == 1) builder.band(a, a.mix(b, Math.min(EDGE / len, 1)), 0, 1, 1);
                    if (i == pts.size() - 1) builder.band(a.mix(b, Math.max(0, 1 - EDGE / len)), b, 0, 1, 1);
                }
                accumulated += len;
                a = b;
            }
        }
        var end = path.trails().isEmpty() ? path.end() : path.trails().get(0).points().get(path.trails().get(0).points().size() - 1);
        double y = builder.labelHeight(end);
        if (!Double.isFinite(y)) y = end.y;
        return new Preview(List.copyOf(builder.mesh), new Vec3(end.x, y + .57, end.z), TrenchClient.meters(path.measure()) + " m", outOfRange, settings);
    }

    private static Section section(List<Vec3> pts, int i, boolean closed, double radius) {
        int last = pts.size() - 1;
        var c = pts.get(i);
        var a = pts.get(i > 0 ? i - 1 : closed ? last - 1 : 0);
        var b = pts.get(i < last ? i + 1 : closed ? 1 : last);
        double ax = c.x - a.x, az = c.z - a.z, al = Math.hypot(ax, az);
        double bx = b.x - c.x, bz = b.z - c.z, bl = Math.hypot(bx, bz);
        if (al < EPS) { ax = bx; az = bz; al = bl; }
        if (bl < EPS) { bx = ax; bz = az; bl = al; }
        if (al < EPS || bl < EPS) return new Section(new XZ(c.x, c.z), new XZ(c.x, c.z));
        ax /= al; az /= al; bx /= bl; bz /= bl;
        double nx = -az - bz, nz = ax + bx, nl = Math.hypot(nx, nz);
        if (nl < EPS) { nx = -az; nz = ax; nl = 1; }
        nx /= nl; nz /= nl;
        double offset = radius / Math.max(.55, nx * -az + nz * ax);
        return new Section(new XZ(c.x + nx * offset, c.z + nz * offset), new XZ(c.x - nx * offset, c.z - nz * offset));
    }

    private static final class Strip {
        final List<Triangle> mesh = new ArrayList<>();
        final Map<Long, Terrain> terrain = new HashMap<>();
        final Level level;
        final TrenchPlan.Plan plan;
        final Set<Long> outOfRange;
        Strip(Level level, TrenchPlan.Plan plan, Set<Long> outOfRange) { this.level = level; this.plan = plan; this.outOfRange = outOfRange; }

        Terrain terrain(int x, int z, long key) {
            var known = terrain.get(key);
            if (known != null) return known;
            var column = plan.byCell().get(key);
            var pos = column == null ? null : column.top();
            if (pos == null) {
                // 细描边也可能落到施工网格之外，那一侧仍用自己的真实地表。
                double y = TrenchPlan.ground(level, new Vec3(x + .5, plan.footprint().path().end().y, z + .5));
                if (Double.isFinite(y)) pos = BlockPos.containing(x + .5, y - .001, z + .5);
            }
            var faces = new ArrayList<Surface>();
            if (pos != null && (column == null || column.cap() != null)) {
                var state = level.getBlockState(pos);
                if (!state.getFluidState().isEmpty()) {
                    double y = column == null ? pos.getY() + state.getFluidState().getHeight(level, pos) : column.surface();
                    faces.add(new Surface(x, z, x + 1, z + 1, y));
                } else if (state.isCollisionShapeFullBlock(level, pos)) {
                    faces.add(new Surface(x, z, x + 1, z + 1, pos.getY() + 1));
                } else {
                    for (var box : state.getCollisionShape(level, pos).toAabbs()) {
                        faces.add(new Surface(x + box.minX, z + box.minZ, x + box.maxX, z + box.maxZ, pos.getY() + box.maxY));
                    }
                }
            }
            Terrain value = new Terrain(List.copyOf(faces), column != null && column.problem() != null || outOfRange.contains(key));
            terrain.put(key, value);
            return value;
        }

        double labelHeight(Vec3 point) {
            int x = Mth.floor(point.x), z = Mth.floor(point.z);
            double y = Double.NaN;
            for (var face : terrain(x, z, TrenchGeometry.Cell.key(x, z)).surfaces) {
                if (point.x >= face.x && point.x <= face.right && point.z >= face.z && point.z <= face.far
                        && (!Double.isFinite(y) || face.y > y)) y = face.y;
            }
            return y;
        }

        void band(Section a, Section b, double left, double right, int layer) {
            XZ p = a.left.mix(a.right, left), q = b.left.mix(b.right, left);
            XZ r = b.left.mix(b.right, right), s = a.left.mix(a.right, right);
            var poly = List.of(p, q, r, s);
            int x0 = Mth.floor(Math.min(Math.min(p.x, q.x), Math.min(r.x, s.x)));
            int x1 = Mth.floor(Math.max(Math.max(p.x, q.x), Math.max(r.x, s.x)) - EPS);
            int z0 = Mth.floor(Math.min(Math.min(p.z, q.z), Math.min(r.z, s.z)));
            int z1 = Mth.floor(Math.max(Math.max(p.z, q.z), Math.max(r.z, s.z)) - EPS);
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                long key = TrenchGeometry.Cell.key(x, z);
                var ground = terrain(x, z, key);
                for (var face : ground.surfaces) {
                    var clipped = clip(clip(clip(clip(poly, face.x, true, true), face.right, true, false), face.z, false, true), face.far, false, false);
                    if (clipped.size() < 3) continue;
                    double y = face.y + LIFT + layer * .004;
                    for (int i = 2; i < clipped.size(); i++) mesh.add(new Triangle(clipped.get(0), clipped.get(i - 1), clipped.get(i), y, key, layer, ground.invalid));
                }
            }
        }

        private static List<XZ> clip(List<XZ> in, double line, boolean x, boolean low) {
            if (in.isEmpty()) return in;
            var out = new ArrayList<XZ>(in.size() + 1);
            var a = in.get(in.size() - 1);
            double av = x ? a.x : a.z;
            boolean insideA = low ? av >= line : av <= line;
            for (var b : in) {
                double bv = x ? b.x : b.z;
                boolean insideB = low ? bv >= line : bv <= line;
                if (insideA != insideB) out.add(a.mix(b, (line - av) / (bv - av)));
                if (insideB) out.add(b);
                a = b; av = bv; insideA = insideB;
            }
            return out;
        }
    }

    static void draw(RenderLevelStageEvent event, Preview preview, Map<Long, TrenchPlan.Problem> remote,
                     Map<Long, Long> claimed, long tick, boolean allRed, TrenchPlan.Problem endpoint) {
        var pose = event.getPoseStack().last().pose();
        var camera = event.getCamera().getPosition();
        var settings = preview.settings;
        long tip = TrenchGeometry.Cell.key(Mth.floor(preview.end.x), Mth.floor(preview.end.z));
        VertexConsumer out = null;
        int count = 0;
        for (var tri : preview.mesh) {
            boolean red = allRed || tri.invalid || remote.containsKey(tri.key) || !claimed.isEmpty() && claimed.getOrDefault(tri.key, -1L) >= tick
                    || endpoint != null && tri.key == tip;
            int color = tri.layer == 2 ? settings.tickColor() : tri.layer == 1 ? (red ? settings.invalidEdge() : settings.validEdge())
                    : red ? settings.invalidFill() : settings.validFill();
            if (out == null) out = BUFFER.getBuffer(LAYER);
            vertex(out, pose, camera, tri.a, tri.y, color);
            vertex(out, pose, camera, tri.b, tri.y, color);
            vertex(out, pose, camera, tri.c, tri.y, color);
            if (++count >= BATCH_TRIANGLES) { BUFFER.endBatch(LAYER); out = null; count = 0; }
        }
        if (out != null) BUFFER.endBatch(LAYER);
        LABEL_POSE.pushPose();
        try {
            LABEL_POSE.mulPoseMatrix(pose);
            LABEL_POSE.translate(preview.end.x - camera.x, preview.end.y - camera.y, preview.end.z - camera.z);
            LABEL_POSE.mulPose(event.getCamera().rotation());
            LABEL_POSE.scale(-.025f, -.025f, .025f);
            var font = Minecraft.getInstance().font;
            font.drawInBatch(preview.text, -font.width(preview.text) / 2f, 0, allRed || endpoint != null ? 0xffff4444 : 0xffffffff,
                    false, LABEL_POSE.last().pose(), BUFFER, Font.DisplayMode.NORMAL, 0x8213212d, 0xf000f0);
            BUFFER.endBatch();
        } finally {
            LABEL_POSE.popPose();
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 camera, XZ p, double y, int color) {
        out.vertex(pose, (float)(p.x - camera.x), (float)(y - camera.y), (float)(p.z - camera.z))
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }
}

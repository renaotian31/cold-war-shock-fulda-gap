package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.CoverConfig;
import cn.blockforge.generated.commandablegunners.CoverLayout;
import cn.blockforge.generated.commandablegunners.CoverLean;
import cn.blockforge.generated.commandablegunners.UnitStance;
import cn.blockforge.generated.commandablegunners.VehicleFormation;
import net.minecraft.world.level.Level;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;

/** The preview uses only the plain humanoid mesh; no entity or equipment renderer is involved. */
final class CoverPreviewRenderer {
    private static final int BLUE = 0x369fff, RED = 0xff4148, YELLOW = 0xffcf45, OLIVE = 0x1e2606;
    private static final float SCALE = 1F;
    private static final class Drawing {
        static final MultiBufferSource.BufferSource BATCH = MultiBufferSource.immediate(new BufferBuilder(32768));
        static final RenderType MARKERS = OverlayPass.create(false);
        static final RenderType BODY = OverlayPass.create(true);
        static final HumanoidModel<LivingEntity> STANDING = silhouette(false);
        static final HumanoidModel<LivingEntity> CROUCHING = silhouette(true);
    }

    private CoverPreviewRenderer() {}

    record Ghost(CoverLayout.Slot slot, CommandableGunner unit, java.util.List<Vec3> route) {
        boolean valid() { return route != null; }
    }

    static void draw(RenderLevelStageEvent event, CoverLayout.Plan plan) {
        var ghosts = new ArrayList<Ghost>(plan.slots().size());
        for (var p : plan.slots()) ghosts.add(new Ghost(p.slot(), p.unit(), p.valid() ? p.route().points() : null));
        draw(event, ghosts, OLIVE);
    }

    static void drawMixed(RenderLevelStageEvent event, Level level, java.util.Map<BaseCombatEntity, VehicleFormation.FootSlot> slots,
                          float yaw) {
        var ghosts = new ArrayList<Ghost>(slots.size());
        slots.forEach((unit, placement) -> {
            Vec3 point = SableEntityRotationCompat.projectCommandPositionToWorld(level, placement.position());
            var slot = new CoverLayout.Slot(point, 0, 0, placement.usable(), 0, UnitStance.STAND, yaw);
            ghosts.add(new Ghost(slot, unit instanceof CommandableGunner gunner ? gunner : null,
                    placement.usable() ? java.util.List.of() : null));
        });
        draw(event, ghosts, 0x63e7fc);
    }

    static void drawPosts(RenderLevelStageEvent event, ArrayList<Ghost> ghosts) {
        // 深色壕底改用浅青色，以免与悬停时的橄榄色掩体虚影混淆。
        if (!ghosts.isEmpty()) draw(event, ghosts, 0x63e7fc);
    }

    private static void draw(RenderLevelStageEvent event, ArrayList<Ghost> ghosts, int tint) {
        var cam = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        stack.pushPose();
        try {
            stack.translate(-cam.x, -cam.y, -cam.z);
            var matrix = stack.last().pose();
            var mesh = Drawing.BATCH.getBuffer(Drawing.MARKERS);
            for (var p : ghosts) {
                int color = color(p);
                marker(mesh, matrix, p.slot().at(), color, p.valid());
                if (p.valid()) {
                    var points = p.route();
                    for (int i = 1; i < points.size(); i++) {
                        Vec3 from = i == 1 ? p.unit().getPosition(event.getPartialTick()) : points.get(i - 1);
                        ribbon(mesh, matrix, from.add(0, .065, 0), points.get(i).add(0, .065, 0), .032, color, 160);
                    }
                }
            }
            Drawing.BATCH.endBatch(Drawing.MARKERS);

            ghosts.sort(Comparator.comparingDouble((Ghost p) -> p.slot().at().distanceToSqr(cam)).reversed());
            var bodies = Drawing.BATCH.getBuffer(Drawing.BODY);
            int opacity = Math.round(CoverConfig.get().opacity() * 255);
            for (var p : ghosts) body(stack, bodies, p, p.valid() ? tint : RED, opacity);
            Drawing.BATCH.endBatch(Drawing.BODY);

            var arrows = Drawing.BATCH.getBuffer(Drawing.MARKERS);
            for (var p : ghosts) arrow(arrows, matrix, p.slot());
            Drawing.BATCH.endBatch(Drawing.MARKERS);
        } finally {
            stack.popPose();
        }
    }

    private static HumanoidModel<LivingEntity> silhouette(boolean crouch) {
        var root = LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 32).bakeRoot();
        var model = new HumanoidModel<LivingEntity>(root);
        model.hat.visible = false;
        SoldierMotion.previewAim(model, crouch, net.minecraft.world.entity.HumanoidArm.RIGHT);
        return model;
    }

    private static void body(PoseStack stack, VertexConsumer mesh, Ghost placement, int color, int opacity) {
        var slot = placement.slot();
        var unit = placement.unit();
        var at = slot.at();
        boolean crouch = UnitStance.base(slot.stance()) == UnitStance.CROUCH;
        var model = crouch ? Drawing.CROUCHING : Drawing.STANDING;
        stack.pushPose();
        try {
            stack.translate(at.x, at.y + .008, at.z);
            stack.mulPose(Axis.YP.rotationDegrees(180F - slot.yaw()));
            if (slot.prone()) SoldierMotion.previewProne(model, unit == null ? net.minecraft.world.entity.HumanoidArm.RIGHT : unit.getMainArm());
            else if (unit != null) PreviewGunPose.apply(model, stack, unit, crouch);
            else SoldierMotion.previewAim(model, crouch, net.minecraft.world.entity.HumanoidArm.RIGHT);
            SoldierMotion.lean(model, CoverLean.angle(CoverLean.sign(slot.stance()), crouch ? 1 : 0));
            stack.scale(-SCALE, -SCALE, SCALE);
            stack.translate(0, -1.5, 0);
            var vertices = new SilhouetteVertices(mesh, color, opacity);
            if (unit != null) {
                var renderer = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(unit);
                if ((Object) renderer instanceof ClientInit.RiflemanRenderer rifleman
                        && rifleman.previewGeometry().preview(model, stack, vertices)) return;
            }
            model.renderToBuffer(stack, vertices, 0, 0, 1, 1, 1, 1);
        } finally {
            stack.popPose();
        }
    }

    private static void arrow(VertexConsumer b, Matrix4f m, CoverLayout.Slot slot) {
        double yaw = Math.toRadians(slot.yaw());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        double head = SCALE * (2 - (UnitStance.base(slot.stance()) == UnitStance.CROUCH ? CoverLean.CROUCH_DROP / 16D : 0));
        Vec3 center = slot.leaning()
                ? slot.at().add(CoverLean.offset(slot.yaw(), slot.stance())).add(0, .41, 0)
                : slot.at().add(0, slot.prone() ? .92 : head + .075, 0);
        arrowShape(b, m, center, forward, side, -.24, .15, .54, .077, .21, 0x172535, 240);
        arrowShape(b, m, center, forward, side, -.20, .19, .47, .039, .12, 0xffffff, 255);
    }

    private static void arrowShape(VertexConsumer b, Matrix4f m, Vec3 center, Vec3 forward, Vec3 side,
                                   double tail, double base, double tip, double stem, double wing, int color, int alpha) {
        Vec3 a = center.add(forward.scale(tail));
        Vec3 d = center.add(forward.scale(base));
        Vec3 width = side.scale(stem), wings = side.scale(wing);
        quad(b, m, a.add(width), a.subtract(width), d.subtract(width), d.add(width), color, alpha);
        vertex(b, m, d.add(wings), color, alpha);
        vertex(b, m, d.subtract(wings), color, alpha);
        vertex(b, m, center.add(forward.scale(tip)), color, alpha);
    }

    private static int color(Ghost p) { return !p.valid() ? RED : p.slot().standby() ? YELLOW : BLUE; }

    private static void marker(VertexConsumer b, Matrix4f m, Vec3 point, int color, boolean valid) {
        var p = point.add(0, .021, 0);
        double r = .30;
        var a = p.add(-r, 0, -r); var c = p.add(r, 0, r);
        var d = p.add(-r, 0, r); var e = p.add(r, 0, -r);
        quad(b, m, a, d, c, e, color, 77);
        ribbon(b, m, a, d, .033, color, 230); ribbon(b, m, d, c, .033, color, 230);
        ribbon(b, m, c, e, .033, color, 230); ribbon(b, m, e, a, .033, color, 230);
        if (!valid) {
            ribbon(b, m, a, c, .035, color, 220);
            ribbon(b, m, d, e, .035, color, 220);
        }
    }

    private static void ribbon(VertexConsumer b, Matrix4f m, Vec3 a, Vec3 d, double width, int color, int alpha) {
        Vec3 dir = d.subtract(a);
        double len = dir.horizontalDistance();
        if (len < 1e-5) return;
        Vec3 off = new Vec3(-dir.z * width / len, 0, dir.x * width / len);
        quad(b, m, a.add(off), a.subtract(off), d.subtract(off), d.add(off), color, alpha);
    }

    private static void quad(VertexConsumer b, Matrix4f m, Vec3 a, Vec3 d, Vec3 c, Vec3 e, int color, int alpha) {
        vertex(b, m, a, color, alpha); vertex(b, m, d, color, alpha); vertex(b, m, c, color, alpha);
        vertex(b, m, a, color, alpha); vertex(b, m, c, color, alpha); vertex(b, m, e, color, alpha);
    }

    private static void vertex(VertexConsumer b, Matrix4f m, Vec3 p, int rgb, int alpha) {
        b.vertex(m, (float)p.x, (float)p.y, (float)p.z).color(rgb >> 16, rgb >> 8 & 255, rgb & 255, alpha).endVertex();
    }

    private abstract static class OverlayPass extends RenderType {
        static RenderType create(boolean body) {
            return create(body ? "cg_cover_silhouette" : "cg_cover_markers", DefaultVertexFormat.POSITION_COLOR,
                    body ? VertexFormat.Mode.QUADS : VertexFormat.Mode.TRIANGLES, 32768, false, false,
                    CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(body ? CULL : NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }

        private OverlayPass() {
            super("cg_cover_overlay", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    private record SilhouetteVertices(VertexConsumer out, int rgb, int opacity) implements VertexConsumer {
        @Override public void vertex(float x, float y, float z, float r, float g, float b, float a,
                                     float u, float v, int overlay, int light, float nx, float ny, float nz) {
            vertex(x, y, z).color(0, 0, 0, 0).endVertex();
        }
        // QuadMesh 使用链式提交，必须返回包装器，而不是后面的原始缓冲区，否则颜色和透明度被绕过。
        @Override public VertexConsumer vertex(double x, double y, double z) { out.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) {
            out.color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, opacity);
            return this;
        }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() { out.endVertex(); }
        @Override public void defaultColor(int r, int g, int b, int a) { out.defaultColor(r, g, b, a); }
        @Override public void unsetDefaultColor() { out.unsetDefaultColor(); }
    }
}

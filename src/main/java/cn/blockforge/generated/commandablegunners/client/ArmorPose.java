package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;

/** 只在一次士兵绘制内共享最终关节矩阵。不能把上一个兵或上一帧的姿势留给装备。 */
public final class ArmorPose implements AutoCloseable {
    private static ArmorPose current;
    private final HumanoidModel<?> model;
    private final ModelPart[] parts;
    private final PoseStack.Pose[] snapshots;
    private ArmorPose previous;
    private LivingEntity unit;
    private PoseStack drawing;
    private int captured, wounded, detail;

    ArmorPose(HumanoidModel<?> model, ModelPart[] parts) {
        this.model = model;
        this.parts = parts;
        snapshots = new PoseStack.Pose[parts.length];
        for (int i = 0; i < parts.length; i++) snapshots[i] = new PoseStack().last();
    }

    ArmorPose begin(LivingEntity wearer) {
        if (unit != null) return new ArmorPose(model, parts).begin(wearer);
        detail = SoldierDetail.level(wearer);
        unit = wearer;
        previous = current;
        current = this;
        captured = wounded = 0;
        return this;
    }

    @Override public void close() {
        current = previous;
        previous = null;
        drawing = null;
        unit = null;
        captured = wounded = 0;
    }

    static void drawing(HumanoidModel<?> model, PoseStack stack) {
        ArmorPose frame = current;
        if (frame == null || frame.model != model) return;
        PoseStack root = frame.drawing;
        frame.drawing = stack;
        if (stack != null || root == null) return;
        // 先按部位覆盖受伤网格的实际姿势。连续命中头部不能让胸甲也改用头部坐标，
        // 也不能因已采到原始关节，就跳过延后绘制的破损网格。
        frame.wounded = WoundedPose.capture(frame.unit, frame.parts, frame.snapshots);
        frame.captured |= frame.wounded;
        if ((frame.captured & 3) == 3 || !frame.unit.isAlive() || CorpsePose.current(frame.unit) != null) return;
        // 伤口层可以跳过某个部件的常规绘制。趁还在本次制服的根坐标下，
        // 用同一帧头和躯干的最终位置、角度补齐，不能沿用上一帧或另一个士兵。
        frame.completeAnchor(0, root);
        frame.completeAnchor(1, root);
    }

    private void completeAnchor(int index, PoseStack root) {
        if ((captured & (1 << index)) != 0) return;
        ModelPart part = parts[index];
        root.pushPose();
        try {
            if (model.young) {
                if (part == model.head) root.translate(0, 1, 0);
                else {
                    root.scale(.5F, .5F, .5F);
                    root.translate(0, 1.5F, 0);
                }
            }
            // 临时缩成零是隐藏皮肤的手段，不应把仍穿戴着的护甲也缩没。
            if (Math.abs(part.xScale * part.yScale * part.zScale) > 1e-6F) part.translateAndRotate(root);
            else {
                root.translate(part.x / 16F, part.y / 16F, part.z / 16F);
                root.mulPose(new org.joml.Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot));
            }
            save(index, root.last());
        } finally { root.popPose(); }
    }

    // 只采集制服实际使用的栈，排除受击计算的临时栈、持枪和装备层的二次变换。
    public static void capture(ModelPart part, PoseStack stack) {
        ArmorPose frame = current;
        if (frame == null || frame.drawing != stack || !part.visible || part.skipDraw) return;
        for (int i = 0; i < frame.parts.length; i++) {
            if (part != frame.parts[i]) continue;
            frame.save(i, stack.last());
            return;
        }
    }

    private void save(int index, PoseStack.Pose source) {
        if (!source.pose().isFinite() || !source.normal().isFinite()
                || Math.abs(source.pose().determinant3x3()) < 1e-8F) return;
        snapshots[index].pose().set(source.pose());
        snapshots[index].normal().set(source.normal());
        captured |= 1 << index;
    }

    static int detailFor(LivingEntity wearer) {
        return current != null && current.unit == wearer ? current.detail : 0;
    }

    static ArmorPose forUnit(LivingEntity wearer) {
        return current != null && current.unit == wearer && current.captured != 0 ? current : null;
    }

    HumanoidModel<?> model() { return model; }

    boolean wounded(ModelPart part) {
        if (this != current || unit == null || wounded == 0) return false;
        for (int i = 0; i < parts.length; i++) {
            if (part == parts[i]) return (wounded & (1 << i)) != 0;
        }
        return false;
    }

    boolean apply(ModelPart part, PoseStack stack) {
        if (this != current || unit == null) return false;
        for (int i = 0; i < parts.length; i++) {
            if (part != parts[i] || (captured & (1 << i)) == 0) continue;
            stack.last().pose().set(snapshots[i].pose());
            stack.last().normal().set(snapshots[i].normal());
            return true;
        }
        return false;
    }
}

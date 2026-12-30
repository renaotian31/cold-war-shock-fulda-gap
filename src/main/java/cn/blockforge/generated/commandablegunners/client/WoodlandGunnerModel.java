package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import cn.blockforge.generated.commandablegunners.EngineerUnit;
import cn.blockforge.generated.commandablegunners.CommandableGunner;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import cn.blockforge.generated.commandablegunners.UnitStance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import ydmsama.hundred_years_war.client.models.TaczMercenaryModel;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;

/** 保留百年战争的持枪动作，只替换外观。 */
final class WoodlandGunnerModel extends TaczMercenaryModel implements SoldierModel {
    final UnitGeometry geometry;
    private float pendingLean;

    WoodlandGunnerModel(ModelPart root, String uniform) {
        this(new UnitGeometry(root, uniform));
    }

    private WoodlandGunnerModel(UnitGeometry geometry) {
        super(geometry.root, false);
        this.geometry = geometry;
        geometry.bind(this);
    }

    @Override public void m_6973_(TaczMercenaryEntity unit, float swing, float amount, float age, float yaw, float pitch) {
        SoldierMotion.reset(this);
        super.m_6973_(unit, swing, amount, age, yaw, pitch);
        SoldierMotion.animate(this, unit, swing, amount, age);
        pendingLean = UnitStance.leanAngle(unit, age - unit.tickCount);
        if (unit instanceof CommandableGunner gunner && (gunner.isTrenchDigging()
                || gunner instanceof EngineerUnit engineer && engineer.isBuilding())) {
            float progress = unit.getAttackAnim(age - Mth.floor(age));
            var arm = unit.getMainArm() == HumanoidArm.RIGHT ? rightArm : leftArm;
            arm.xRot = -0.84F - 1.1F * Mth.sin(progress * Mth.PI * 2F);
            arm.yRot = 0F;
            arm.zRot = unit.getMainArm() == HumanoidArm.RIGHT ? 0.07F : -0.07F;
            return;
        }
        // 枪包动作可用时不再把双臂写成固定角度；缺动作时保留原来的托举姿势。
        if (unit instanceof LauncherGunner gunner && gunner.launcherRaised() && unit.isAlive()
                && !UnitStance.usesCrawlPose(unit) && !shouldPreserveBasePose(unit)) {
            float up = head.xRot;
            float progress = gunner.swapProgress(age - (float) Math.floor(age));
            float reach = net.minecraft.util.Mth.clamp(1 - Math.abs(progress - 0.37F) / 0.37F, 0, 1);
            rightArm.xRot = -1.68F + up + 1.15F * reach;
            rightArm.yRot = head.yRot - 0.12F + 0.32F * reach;
            rightArm.zRot = 0.1F + 0.36F * reach;
            leftArm.xRot = -1.45F + up + 1.4F * reach;
            leftArm.yRot = head.yRot - 0.65F + 0.55F * reach;
            leftArm.zRot = -0.05F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        // 此时百年战争已完成 TaCZ 动画和瞄准俯仰。装备层随后沿用这些关节，不再重复侧倾。
        SoldierMotion.lean(this, pendingLean);
        pendingLean = 0;
        ArmorPose.drawing(this, pose);
        try {
            if (!geometry.draw(young, pose, consumer, light, overlay, red, green, blue, alpha))
                super.renderToBuffer(pose, geometry.uniformConsumer(consumer), light, overlay, red, green, blue, alpha);
        } finally { ArmorPose.drawing(this, null); }
    }
}

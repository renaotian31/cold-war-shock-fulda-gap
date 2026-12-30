package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.CoverLean;
import cn.blockforge.generated.commandablegunners.LauncherGunner;
import cn.blockforge.generated.commandablegunners.UnitStance;
import com.atsuishio.superbwarfare.item.gun.GunItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

/** 人形的六个关节是同级的。模型中 Y 向下，朝向为 -Z，地面在 Y=24。 */
final class SoldierMotion {
    private SoldierMotion() {}

    static void reset(HumanoidModel<?> m) {
        m.head.resetPose();
        m.hat.resetPose();
        m.body.resetPose();
        m.rightArm.resetPose();
        m.leftArm.resetPose();
        m.rightLeg.resetPose();
        m.leftLeg.resetPose();
    }

    static void animate(HumanoidModel<?> m, LivingEntity unit, float swing, float amount, float age) {
        if (unit.isPassenger() || unit.isSleeping() || unit.isInWater() || !unit.isAlive()) return;
        float partial = Mth.clamp(age - unit.tickCount, 0, 1);
        float stance = UnitStance.animation(unit, partial);
        float weight = Mth.clamp(amount * 1.7F, 0, 1);
        float phase = swing * .6662F;
        if (stance <= 0) {
            if (!unit.isSprinting() || weight <= 0) return;
            float lean = .20F * weight;
            m.body.xRot += lean;
            m.body.z -= 10 * lean;
            m.head.z -= 10 * lean;
            m.leftArm.z -= 8 * lean;
            m.rightArm.z -= 8 * lean;
            m.leftLeg.xRot -= .22F * Mth.cos(phase) * weight;
            m.rightLeg.xRot += .22F * Mth.cos(phase) * weight;
            m.hat.copyFrom(m.head);
            return;
        }
        var held = unit.getMainHandItem();
        boolean gun = held.getItem() instanceof GunItem || TaczIntegration.isGunItem(held)
                || unit instanceof LauncherGunner gunner && gunner.launcherRaised();
        int grip = !gun ? 0 : unit.getMainArm() == HumanoidArm.RIGHT ? -1 : 1;
        float crouch = Math.min(1, stance);
        if (!m.crouching) playerCrouch(m, crouch, gun);
        // 枪包在绘制前写入玩家持枪动作。未提供动作的枪、驾驶员以及趴下过渡用这个双手基姿。
        if (gun) holdGun(m, crouch, grip, phase, weight);
        if (stance > 1) {
            float t = stance - 1;
            crawl(m, t * t * (3 - 2 * t), UnitStance.crawlCycle(unit, partial),
                    UnitStance.crawlWeight(unit, partial), age, grip,
                    unit instanceof CommandableGunner gunner && gunner.usingCoverSight());
        }
        m.hat.copyFrom(m.head);
    }

    // 持枪动画已写入四肢后，将同一个绕腰变换左乘到四个上身关节。
    // 关节位置也必须绕腰转，否则只有头在歪，手和枪会脱离肩膀。
    static void lean(HumanoidModel<?> model, float angle) {
        if (angle == 0) return;
        float sin = Mth.sin(angle), cos = Mth.cos(angle);
        tilt(model.body, angle, sin, cos);
        tilt(model.head, angle, sin, cos);
        tilt(model.rightArm, angle, sin, cos);
        tilt(model.leftArm, angle, sin, cos);
        model.hat.copyFrom(model.head);
    }

    private static void tilt(ModelPart part, float angle, float sin, float cos) {
        float waist = 24 - 16 * CoverLean.WAIST;
        float x = part.x, dy = part.y - waist;
        part.x = cos * x - sin * dy;
        part.y = waist + sin * x + cos * dy;
        part.zRot += angle;
    }

    static void previewProne(HumanoidModel<?> model, HumanoidArm arm) {
        reset(model);
        // 与士兵停下卧射的最后一帧共用骨骼，不叠加枪包的站立动作。
        crawl(model, 1, 0, 0, 0, arm == HumanoidArm.RIGHT ? -1 : 1, true);
        model.hat.copyFrom(model.head);
    }

    static void previewAim(HumanoidModel<?> model, boolean crouch, HumanoidArm arm) {
        reset(model);
        float stance = crouch ? 1F : 0F;
        if (crouch) playerCrouch(model, stance, true);
        holdGun(model, stance, arm == HumanoidArm.RIGHT ? -1 : 1, 0, 0);
    }

    private static void playerCrouch(HumanoidModel<?> m, float t, boolean gun) {
        m.body.xRot = Mth.lerp(t, m.body.xRot, .5F);
        m.body.y = Mth.lerp(t, m.body.y, 3.2F);
        m.head.y = Mth.lerp(t, m.head.y, CoverLean.CROUCH_DROP);
        m.rightArm.y += 3.2F * t;
        m.leftArm.y += 3.2F * t;
        if (!gun) {
            m.rightArm.xRot += .4F * t;
            m.leftArm.xRot += .4F * t;
        }
        m.rightLeg.y = Mth.lerp(t, m.rightLeg.y, 12.2F);
        m.leftLeg.y = Mth.lerp(t, m.leftLeg.y, 12.2F);
        m.rightLeg.z = Mth.lerp(t, m.rightLeg.z, 4);
        m.leftLeg.z = Mth.lerp(t, m.leftLeg.z, 4);
    }

    private static void holdGun(HumanoidModel<?> m, float t, int grip, float phase, float weight) {
        ModelPart trigger = grip < 0 ? m.rightArm : m.leftArm;
        ModelPart support = grip < 0 ? m.leftArm : m.rightArm;
        float pitch = Mth.clamp(m.head.xRot, -.8F, .75F);
        float yaw = Mth.clamp(m.head.yRot, -.6F, .6F);
        float bob = .16F * Mth.cos(phase * 2) * weight;
        // 后手握枪，另一只手向前托枪。蹲走只随脚步起伏，不随腿甩臂。
        pose(trigger, t, grip * 5, 5.05F + bob, .75F, -1.49F + pitch, yaw + grip * .18F, 0);
        pose(support, t, -grip * 5, 5.35F + bob, -1.65F, -1.39F + pitch, yaw - grip * .64F, 0);
    }

    private static final float CHEST_Z = -6.20F;
    private static final float REACH = UnitStance.CRAWL_CYCLE_BLOCKS * 16 * .20F;

    private static void crawl(HumanoidModel<?> m, float t, float cycle, float weight, float age, int grip, boolean inOpening) {
        // 支撑段反向挪动的模型距离等于身体前进的距离，只在两端圆滑换向。
        float ramp = .25F - Math.abs(Mth.frac(cycle + .25F) - .5F);
        float end = Math.max(0, Math.abs(ramp) - .15F);
        float stroke = (ramp - Math.copySign(5 * end * end, ramp)) / .20F * weight;
        float phase = cycle * Mth.TWO_PI;
        float recovery = Mth.cos(phase) * weight;
        float pull = Mth.sin(2 * phase) * weight;
        float breath = Mth.sin(age * .115F) * .10F;
        float pitch = Mth.clamp(m.head.xRot, -.24F, .14F);
        float chestY = 18.45F + breath - .16F * pull;
        float chestZ = CHEST_Z - .24F * pull;
        float incline = 1.34F + .012F * pull;
        float hipY = chestY + 12 * Mth.cos(incline);
        // 躯干前后发力不拖动支撑中的手脚。
        float hipZ = CHEST_Z + 12 * Mth.sin(incline);
        pose(m.body, t, 0, chestY, chestZ, incline, 0, stroke * .045F);
        pose(m.head, t, 0, chestY + .46F, chestZ - 3.42F, pitch - .045F,
                Mth.clamp(m.head.yRot, -.58F, .58F), 0);

        // 右手和左腿一起向前，另两肢向后；换边时才微抬正在前送的手和脚。
        crawlArm(m.rightArm, -1, stroke, recovery, chestZ, pitch, t, grip);
        crawlArm(m.leftArm, 1, -stroke, -recovery, chestZ, pitch, t, grip);
        // 卧射口宽 16 像素，给宽袖和臂袋留出余量；普通匍匐仍按原间距换手。
        if (inOpening) {
            m.rightArm.x += t;
            m.leftArm.x -= t;
        }
        crawlLeg(m.rightLeg, -1, -stroke, -recovery, hipY, hipZ, t);
        crawlLeg(m.leftLeg, 1, stroke, recovery, hipY, hipZ, t);
    }

    private static void crawlLeg(ModelPart leg, int side, float reach, float recovery, float y, float z, float t) {
        float lift = Math.max(0, recovery);
        // 腿根预留一段在腰下，伸到最后仍接着躯干。过渡先转腿后降髋，脚底不钻地。
        float tilt = Mth.lerp(t * (2 - t), leg.xRot, 1.493F + .045F * lift);
        float sole = 12 * Mth.cos(tilt) + 2 * Math.abs(Mth.sin(tilt));
        leg.x = Mth.lerp(t, leg.x, side * 1.9F);
        leg.y = Math.min(Mth.lerp(t, leg.y, y - .20F * lift), 24.05F - sole);
        leg.z = Mth.lerp(t, leg.z, z - REACH * (1 + reach));
        leg.xRot = tilt;
        leg.yRot = Mth.lerp(t, leg.yRot, side * (.105F + .055F * reach));
        leg.zRot *= 1 - t;
    }

    private static void crawlArm(ModelPart arm, int side, float reach, float recovery, float z, float pitch, float t, int grip) {
        boolean trigger = side == grip;
        float lift = Math.max(0, recovery);
        // 贴地沿前后轴抽送；握枪手只平移，枪口不跟着划大弧线。
        float y = trigger ? 20.88F - .14F * lift : 21.75F - .44F * lift;
        float armZ = trigger ? z + .72F - 1.28F * reach : CHEST_Z + .60F - REACH * reach;
        float inward = trigger ? .045F : .10F;
        float angle = trigger ? -Mth.HALF_PI + .55F * pitch : -Mth.HALF_PI - .02F * lift;
        pose(arm, t, side * 5, y, armZ, angle, side * inward, 0);
    }

    private static void pose(ModelPart part, float t, float x, float y, float z, float rx, float ry, float rz) {
        part.x = Mth.lerp(t, part.x, x);
        part.y = Mth.lerp(t, part.y, y);
        part.z = Mth.lerp(t, part.z, z);
        part.xRot = Mth.lerp(t, part.xRot, rx);
        part.yRot = Mth.lerp(t, part.yRot, ry);
        part.zRot = Mth.lerp(t, part.zRot, rz);
    }
}

package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.client.PreviewGunPose;
import cn.blockforge.generated.commandablegunners.MachineGunner;
import cn.blockforge.generated.commandablegunners.SovietSniper;
import cn.blockforge.generated.commandablegunners.UnitStance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.client.utils.HywTaczNpcAnimationCompat;
import ydmsama.hundred_years_war.main.entity.entities.BaseTaczCombatEntity;

/** M60、SVD 和举起的发射器只借用 TaCZ M16A4 的人物动作，不替换实际装备。 */
@Mixin(value = HywTaczNpcAnimationCompat.class, remap = false)
public abstract class MachineGunnerAnimationMixin {
    @Unique
    private static ItemStack commandableGunners$getAnimationStack(BaseTaczCombatEntity entity) {
        return PreviewGunPose.animationGun(entity);
    }

    @Redirect(
            method = "playAnimation",
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/main/entity/entities/BaseTaczCombatEntity;m_21205_()Lnet/minecraft/world/item/ItemStack;"),
            remap = false)
    private static ItemStack commandableGunners$playAnimationGun(BaseTaczCombatEntity entity) {
        return commandableGunners$getAnimationStack(entity);
    }

    @Redirect(
            method = "shouldSuppressVanillaThirdPersonPose",
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/main/entity/entities/BaseTaczCombatEntity;m_21205_()Lnet/minecraft/world/item/ItemStack;"),
            remap = false)
    private static ItemStack commandableGunners$thirdPersonPoseGun(BaseTaczCombatEntity entity) {
        return commandableGunners$getAnimationStack(entity);
    }

    @ModifyArg(
            method = "lambda$playAnimation$0",
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/client/utils/HywTaczNpcAnimationCompat;getLoopUpperAnimationName(Lydmsama/hundred_years_war/main/entity/entities/BaseTaczCombatEntity;FF)Ljava/lang/String;"),
            index = 2,
            remap = false)
    private static float commandableGunners$aimPose(BaseTaczCombatEntity entity, float movement, float originalAim) {
        // 到达蓝标后使用与虚影相同的瞄准上身动作；行进时仍然播放原来的跑步动作。
        if (entity instanceof CommandableGunner unit && unit.coverDestination() != null
                && unit.position().distanceToSqr(unit.coverDestination()) < .12 * .12) return 1.0F;
        if (entity instanceof LauncherGunner gunner && gunner.launcherRaised()) return 1.0F;
        if (entity instanceof SovietSniper sniper && SovietSniper.hasPso(sniper.getMainHandItem())) {
            return sniper.shouldShowAimPose() ? 1.0F : 0.0F;
        }
        if (entity instanceof MachineGunner gunner && MachineGunner.isM60Stack(gunner.getMainHandItem())) {
            return gunner.shouldShowAimPose() ? 1.0F : 0.0F;
        }
        return originalAim;
    }

    // 只对枪械动画选片报告潜行。沿用枪包的 crouch_lower、crouch_walk_*、hold/aim_upper，
    // 不写实体的 Pose，不会让士兵离座，也不影响玩家本人或其他百年战争单位。
    @Redirect(method = {"getLowerAnimationName", "getLoopUpperAnimationName"},
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/main/entity/entities/BaseTaczCombatEntity;m_20089_()Lnet/minecraft/world/entity/Pose;"),
            remap = false)
    private static Pose commandableGunners$gunPose(BaseTaczCombatEntity entity) {
        Pose actual = entity.getPose();
        return actual == Pose.STANDING && UnitStance.of(entity) == UnitStance.CROUCH ? Pose.CROUCHING : actual;
    }

    @Redirect(
            method = "applyManualPitchPose",
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/main/entity/entities/BaseTaczCombatEntity;m_21205_()Lnet/minecraft/world/item/ItemStack;"),
            remap = false)
    private static ItemStack commandableGunners$manualPitchGun(BaseTaczCombatEntity entity) {
        // 爬行时已经按地面高度限制俯仰，不再给头和双臂叠一次站姿的俯仰。
        return UnitStance.usesCrawlPose(entity) ? ItemStack.EMPTY : commandableGunners$getAnimationStack(entity);
    }
}

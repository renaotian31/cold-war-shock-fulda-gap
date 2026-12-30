package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.CoverOrders;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

/** 让百年战争原有的方块、友军和弹道检查从同一个探头或卧射视点开始。 */
@Mixin(value = BaseCombatEntity.class, remap = false)
abstract class CoverShotMixin {
    @Redirect(method = "isObstructed", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;m_146892_()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 commandableGunners$coverSight(BaseCombatEntity shooter) {
        return shooter instanceof CommandableGunner unit ? unit.firingEye() : shooter.getEyePosition();
    }

    @Redirect(method = "isObstructed", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;m_146892_()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 commandableGunners$coverAim(LivingEntity target) {
        return (Object)this instanceof CommandableGunner unit ? unit.firingAim(target) : target.getEyePosition();
    }

    @Mixin(value = TaczIntegration.class, remap = false)
    static abstract class Gun {
        // 掩体位固定了腰部朝向。仍沿用原来的 5 度开火误差，但看跟枪转动的头部，
        // 否则每刻身体最多转 10 度又被复位，稍偏向侧面的目标永远等不到开火。
        @Redirect(method = "isNpcFacingReadyToFire", at = @At(value = "INVOKE", target =
                "Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;getTrueYBodyRot()F"))
        private static float commandableGunners$aimFacing(BaseCombatEntity shooter) {
            return shooter instanceof CommandableGunner unit && unit.usingCoverSight()
                    ? unit.getTrueVisualHeadRot() : shooter.getTrueYBodyRot();
        }

        @Inject(method = "computeYaw", at = @At("HEAD"), cancellable = true)
        private static void commandableGunners$coverYaw(LivingEntity shooter, LivingEntity target, CallbackInfoReturnable<Float> cir) {
            if (shooter instanceof CommandableGunner unit && unit.usingCoverSight()) {
                Vec3 aim = unit.firingAim(target).subtract(unit.firingEye());
                cir.setReturnValue((float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
            }
        }

        @Inject(method = "computePitch", at = @At("HEAD"), cancellable = true)
        private static void commandableGunners$coverPitch(LivingEntity shooter, LivingEntity target, CallbackInfoReturnable<Float> cir) {
            if (shooter instanceof CommandableGunner unit && unit.usingCoverSight()) {
                Vec3 aim = unit.firingAim(target).subtract(unit.firingEye());
                cir.setReturnValue((float)-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
            }
        }

        @Inject(method = "adjustNpcBulletSpawn", at = @At("RETURN"))
        private static void commandableGunners$checkSpread(Entity shot, LivingEntity shooter, ItemStack gun,
                                                           CallbackInfoReturnable<Entity> cir) {
            if (shot != null && !shot.level().isClientSide && shooter instanceof CommandableGunner unit)
                CoverOrders.checkSpread(unit, shot);
        }

        // 默认枪口向右下方偏移，左探头时会被移回墙里。沿已校验的瞄准线起弹，
        // 不跳过墙边第一段碰撞，后续仍由原模组记录弹道起点、散布和伤害。
        @Inject(method = "clampNpcBulletSpawnToVisiblePath", at = @At("HEAD"), cancellable = true)
        private static void commandableGunners$coverMuzzle(LivingEntity shooter, Vec3 eye, Vec3 proposed, Vec3 direction,
                                                          CallbackInfoReturnable<Vec3> cir) {
            if (shooter instanceof CommandableGunner unit && unit.usingCoverSight()) cir.setReturnValue(unit.firingEye());
        }
    }
}

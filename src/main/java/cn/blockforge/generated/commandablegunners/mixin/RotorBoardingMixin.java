package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RotorBoarding;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

@Mixin(value = BaseCombatEntity.class, remap = false)
abstract class RotorBoardingMixin {
    @Unique private long cg$boardDeadline;
    @Unique private Entity cg$boardTarget;

    @Inject(method = "setFollowVehicleTarget", at = @At("RETURN"))
    private void commandableGunners$requestPickup(Entity target, CallbackInfo ci) {
        var unit = (BaseCombatEntity)(Object)this;
        if (unit.getFollowVehicleTarget() == target && RotorBoarding.isAircraftOrder(unit)) {
            cg$boardDeadline = 0;
            unit.stopActiveMovementIntent();
        }
    }

    @Inject(method = "m_8119_()V", at = @At("TAIL"))
    private void commandableGunners$tickPickup(CallbackInfo ci) {
        var unit = (BaseCombatEntity)(Object)this;
        if (unit.level().isClientSide) return;
        // 也处理直接从存档恢复的目标，不依赖原跟随目标能否启动寻路。
        var target = unit.getFollowVehicleTarget();
        if (target != cg$boardTarget) {
            cg$boardTarget = target;
            cg$boardDeadline = 0;
        }
        cg$boardDeadline = RotorBoarding.followAssigned(unit, cg$boardDeadline);
    }
}

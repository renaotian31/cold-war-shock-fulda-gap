package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.MarchFire;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.BaseCombatEntityAttackGoal;

/** 自动追击会抢占移动或清空路径；枪械射击由实体自己的攻击周期执行。 */
@Mixin(value = BaseCombatEntityAttackGoal.class, remap = false)
abstract class MarchPursuitMixin {
    @Shadow @Final protected BaseCombatEntity mob;

    @Inject(method = {"m_8036_", "m_8045_"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void commandableGunners$leaveRouteAlone(CallbackInfoReturnable<Boolean> result) {
        if (MarchFire.active(mob)) result.setReturnValue(false);
    }
}

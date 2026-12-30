package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RotorBoarding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.FollowEntityGoal;

@Mixin(value = FollowEntityGoal.class, remap = false)
abstract class RotorBoardingFollowMixin {
    @Shadow @Final private BaseCombatEntity mob;

    @Inject(method = "m_8037_()V", at = @At("HEAD"), cancellable = true)
    private void commandableGunners$useBoardingInsteadOfFollowing(CallbackInfo ci) {
        if (RotorBoarding.isAircraftOrder(mob)) ci.cancel();
    }
}

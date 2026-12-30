package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import cn.blockforge.generated.commandablegunners.MachineGunner;
import cn.blockforge.generated.commandablegunners.SovietSniper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.models.TaczMercenaryModel;
import ydmsama.hundred_years_war.client.utils.HywTaczNpcAnimationCompat;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;

@Mixin(value = TaczMercenaryModel.class, remap = false)
public abstract class MachineGunnerModelMixin {
    @Inject(
            method = "shouldPreserveBasePose(Lydmsama/hundred_years_war/main/entity/entities/TaczMercenaryEntity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void commandableGunners$preserveGunPose(TaczMercenaryEntity entity, CallbackInfoReturnable<Boolean> result) {
        // 有动作资源时不叠加旧火铳的持枪姿势；缺资源时仍使用原来的姿势。
        boolean borrowsGunPose = entity instanceof MachineGunner || entity instanceof SovietSniper
                || entity instanceof LauncherGunner gunner && gunner.launcherRaised();
        if (borrowsGunPose && HywTaczNpcAnimationCompat.shouldSuppressVanillaThirdPersonPose(entity)) {
            result.setReturnValue(true);
        }
    }
}

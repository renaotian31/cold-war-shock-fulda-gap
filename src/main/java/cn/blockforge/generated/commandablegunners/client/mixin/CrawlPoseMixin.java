package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.UnitStance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.utils.HywPlayerAnimatorCompatHelper;

/** 百年战争在 setupAnim 之后还会写入玩家四肢和弯曲量。趴姿走它自带的清理分支。 */
@Mixin(value = HywPlayerAnimatorCompatHelper.class, remap = false)
public abstract class CrawlPoseMixin {
    @Inject(method = "supportsHywMobAnimation", at = @At("HEAD"), cancellable = true, remap = false)
    private static void commandableGunners$useProneBones(LivingEntity entity, CallbackInfoReturnable<Boolean> result) {
        if (UnitStance.usesCrawlPose(entity)) result.setReturnValue(false);
    }
}

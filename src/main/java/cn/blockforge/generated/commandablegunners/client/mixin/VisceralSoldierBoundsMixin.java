package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.SoldierModel;
import net.minecraft.client.model.HumanoidModel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 使用人体尺寸建物理骨架，不要从透明的单面装饰、分段袖口或腿袋推断肢体长度。 */
@Pseudo
@Mixin(targets = "dev.tomer.visceral.client.skeleton.PoseModel", remap = false)
abstract class VisceralSoldierBoundsMixin {
    @Shadow @Final public Object model;

    @Inject(method = "bounds(Ljava/lang/Object;)[F", at = @At("HEAD"), cancellable = true, require = 0)
    private void commandableGunners$bodyBounds(Object part, CallbackInfoReturnable<float[]> result) {
        if (!(model instanceof SoldierModel) || !(model instanceof HumanoidModel<?> h)) return;
        if (part == h.head) result.setReturnValue(new float[]{-.25F, -.5F, -.25F, .25F, 0, .25F});
        else if (part == h.body) result.setReturnValue(new float[]{-.25F, 0, -.125F, .25F, .75F, .125F});
        else if (part == h.rightArm || part == h.leftArm) {
            float x = part == h.rightArm ? -1F/16 : 1F/16;
            result.setReturnValue(new float[]{x-.125F, -.125F, -.125F, x+.125F, .625F, .125F});
        } else if (part == h.rightLeg || part == h.leftLeg) {
            result.setReturnValue(new float[]{-.125F, 0, -.125F, .125F, .75F, .125F});
        }
    }
}

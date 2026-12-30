package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.ArmorPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModelPart.class, priority = 800, remap = false)
abstract class ArmorPoseMixin {
    @Inject(method = {"m_104299_(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V"}, at = @At("RETURN"), require = 0)
    private void commandableGunners$joint(PoseStack pose, CallbackInfo ci) {
        ArmorPose.capture((ModelPart)(Object)this, pose);
    }
}

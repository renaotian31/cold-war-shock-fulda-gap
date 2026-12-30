package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.NatoVehicleCrates;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 龙之崛起会优先读取自己的贴图配置，不能只改卓越前线父类的取图逻辑。
@Pseudo
@Mixin(targets = "com.redabysslucia.dragonrise_reforge.client.model.entity.DragonriseVehicleModel", remap = false)
abstract class WarsawT80bvmPaintMixin {
    @Inject(method = "getTextureResource(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void commandableGunners$warsawT80bvm(VehicleEntity vehicle, CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation paint = NatoVehicleCrates.t80bvmPaint(vehicle);
        if (paint != null) cir.setReturnValue(paint);
    }
}

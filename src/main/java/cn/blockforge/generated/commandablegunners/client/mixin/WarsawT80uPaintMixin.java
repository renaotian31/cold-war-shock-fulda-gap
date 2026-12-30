package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.NatoVehicleCrates;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModel;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VehicleModel.class, remap = false)
abstract class WarsawT80uPaintMixin {
    @Inject(method = "getTextureResource(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true)
    private void commandableGunners$warsawT80u(VehicleEntity vehicle, CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation paint = NatoVehicleCrates.t80uPaint(vehicle);
        if (paint != null) cir.setReturnValue(paint);
    }
}

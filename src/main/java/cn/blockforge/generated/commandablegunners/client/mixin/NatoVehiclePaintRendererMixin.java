package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.NatoVehicleCrates;
import com.atsuishio.superbwarfare.client.renderer.entity.VehicleRenderer;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VehicleRenderer.class, remap = false)
abstract class NatoVehiclePaintRendererMixin {
    // 旧版以及沿用 GeckoLib 的扩展载具，共用这个车身绘制入口。
    @Inject(method = "getRenderType(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/MultiBufferSource;F)Lnet/minecraft/client/renderer/RenderType;",
            at = @At("HEAD"), cancellable = true)
    private void commandableGunners$paint(VehicleEntity vehicle, ResourceLocation base, MultiBufferSource buffers,
                                         float partialTick, CallbackInfoReturnable<RenderType> cir) {
        ResourceLocation paint = NatoVehicleCrates.paint(vehicle, true);
        if (paint != null) cir.setReturnValue(RenderType.entityCutoutNoCull(paint));
    }

}

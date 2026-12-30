package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.NatoVehicleCrates;
import cn.blockforge.generated.commandablegunners.client.HumveeGlass;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.VehicleModelEntry;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer", remap = false)
abstract class NatoVehicleModernPaintMixin {
    @Redirect(method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/entity/vehicle/VehicleModelEntry;getTexture()Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation commandableGunners$paint(VehicleModelEntry model, VehicleEntity vehicle,
                                                      float yaw, float partialTick, PoseStack pose,
                                                      MultiBufferSource buffers, int light) {
        ResourceLocation paint = NatoVehicleCrates.paint(vehicle);
        return paint == null ? model.getTexture() : paint;
    }

    @Redirect(method = "render(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/client/model/entity/VehicleModelInstance;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/client/renderer/RenderType;II)V"))
    private void commandableGunners$glass(VehicleModelInstance model, PoseStack pose, MultiBufferSource buffers,
                                          RenderType cubes, RenderType mesh, int light, int overlay,
                                          VehicleEntity vehicle, float yaw, float partialTick, PoseStack renderPose,
                                          MultiBufferSource renderBuffers, int renderLight) {
        var glass = model.getBone(HumveeGlass.BONE);
        var texture = HumveeGlass.texture(vehicle);
        if (glass == null || !glass.visible || texture == null) {
            model.renderToBuffer(pose, buffers, cubes, mesh, light, overlay);
            return;
        }
        glass.visible = false;
        try {
            model.renderToBuffer(pose, buffers, cubes, mesh, light, overlay);
        } finally {
            glass.visible = true;
        }
        var type = HumveeGlass.layer(texture, true);
        model.renderSingleBonePass(pose, glass.index(), HumveeGlass.buffers(type, buffers).getBuffer(type),
                light, overlay, 1, 1, 1, 1, false, false);
    }
}

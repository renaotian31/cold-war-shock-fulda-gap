package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.client.HelipadVisual;
import cn.blockforge.generated.entity_walls.CastleWallEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.client.CastleWallRenderer;
import cn.blockforge.generated.entity_walls.client.UnfinishedTowerRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CastleWallRenderer.class, remap = false)
abstract class HelipadRendererMixin {
    @Inject(method = "render(Lcn/blockforge/generated/entity_walls/CastleWallEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void cg$render(CastleWallEntity site, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (Helipad.matches(site)) HelipadVisual.render(site, pose, buffers, light, false);
    }

    @Inject(method = "shouldRender(Lcn/blockforge/generated/entity_walls/CastleWallEntity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z", at = @At("HEAD"), cancellable = true)
    private void cg$visible(CastleWallEntity site, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (Helipad.matches(site)) cir.setReturnValue(HelipadVisual.visible(site, frustum));
    }

    @Mixin(value = UnfinishedTowerRenderer.class, remap = false)
    abstract static class Worksite {
        @Inject(method = "render(Lcn/blockforge/generated/entity_walls/WallEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
        private void cg$render(WallEntity site, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
            if (!Helipad.matches(site)) return;
            HelipadVisual.render(site, pose, buffers, light, true);
            ci.cancel();
        }
    }
}

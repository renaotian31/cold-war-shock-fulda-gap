package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.GroundVehicleOperator;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.freecam.ui.wheel.CommandWheelHandler;
import ydmsama.hundred_years_war.client.render.EntityFootprintRenderer;
import ydmsama.hundred_years_war.client.render.UnitFootprintBatch;
import ydmsama.hundred_years_war.client.renderer.FreecamTargetRenderer;
import ydmsama.hundred_years_war.client.utils.ClientRelationHelper;

@Mixin(value = FreecamTargetRenderer.class, remap = false)
abstract class FreecamTargetRendererMixin {
    // 卓越前线的驾驶位用座位编号判断，不参与原版的 controllingPassenger 检查。
    @Inject(method = "shouldRenderEntityTargetLines(Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void commandableGunners$showDriverOrders(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (GroundVehicleOperator.vehicleOf(entity) != null) {
            cir.setReturnValue(true);
        }
    }

    // 封闭驾驶位不渲染乘员，补一次原版选中框，仍走原版批次和队伍配色。
    @Inject(method = "onRenderLevelStage(Lnet/minecraftforge/client/event/RenderLevelStageEvent;)V",
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/client/render/UnitFootprintBatch;finish()V"))
    private static void commandableGunners$drawHiddenDriverFootprint(RenderLevelStageEvent event, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        CommandWheelHandler wheel = CommandWheelHandler.getInstance();
        if (mc.level == null || !(Freecam.isEnabled() || wheel.shouldRenderCommandEffect())) return;

        boolean preview = wheel.isSelectionPreviewActive();
        Iterable<Entity> candidates = preview ? mc.level.entitiesForRendering()
                : SelectionHandler.getInstance().getDistinctSelectedEntities();
        var pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        for (Entity driver : candidates) {
            if (!driver.isAlive() || mc.level.getEntity(driver.getId()) != driver
                    || (preview && !wheel.isPreviewSelectionEntity(driver))) continue;
            VehicleEntity vehicle = GroundVehicleOperator.vehicleOf(driver);
            if (vehicle == null || !vehicle.hidePassenger(driver)) continue;

            float[] color = ClientRelationHelper.getInstance().getRelationColor(driver);
            pose.pushPose();
            try {
                // 与原版地面框使用相同的实体插值坐标。
                pose.translate(Mth.lerp(partialTick, vehicle.xOld, vehicle.getX()) - camera.x,
                        Mth.lerp(partialTick, vehicle.yOld, vehicle.getY()) - camera.y,
                        Mth.lerp(partialTick, vehicle.zOld, vehicle.getZ()) - camera.z);
                EntityFootprintRenderer.render(vehicle, pose, UnitFootprintBatch.lines(mc.renderBuffers().bufferSource()),
                        partialTick, EntityFootprintRenderer.selectedMargin(vehicle), color[0], color[1], color[2]);
            } finally {
                pose.popPose();
            }
        }
    }
}

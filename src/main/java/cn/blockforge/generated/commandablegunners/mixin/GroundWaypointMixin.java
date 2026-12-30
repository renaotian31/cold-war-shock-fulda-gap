package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.GroundVehicleRoute;
import cn.blockforge.generated.commandablegunners.GroundWaypoint;
import cn.blockforge.generated.commandablegunners.TrenchWork;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.CombatSurfaceMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.FormMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.goals.PatrolGoal;

@Mixin(value = MoveToBlockGoal.class, remap = false)
abstract class GroundWaypointMixin {
    @Shadow private BaseCombatEntity mob;

    // 排队途经点自行处理上下车，普通移动命令则沿用原有的收尾流程。
    @Inject(method = "hasReachedTarget(DZ)Z", at = @At("HEAD"), cancellable = true)
    private void commandableGunners$vehicleArrival(double radius, boolean groupPath, CallbackInfoReturnable<Boolean> result) {
        if ((Object) this instanceof GroundWaypoint leg && leg.driving()) result.setReturnValue(false);
        else if (GroundVehicleRoute.commandArrived(mob, (Goal) (Object) this)) result.setReturnValue(true);
    }

    @Inject(method = "hasReachedTarget(DZ)Z", at = @At("RETURN"), cancellable = true)
    private void cg$waitForTrenchFloor(double radius, boolean groupPath, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && TrenchWork.aboveTrenchMarker(mob, ((MoveToBlockGoal) (Object) this).getCommandMarkerPosition())) {
            result.setReturnValue(false);
        }
    }

    @Mixin(value = PatrolGoal.class, remap = false)
    abstract static class Patrol {
        @Shadow @org.spongepowered.asm.mixin.Final private BaseCombatEntity mob;
        @Shadow private BlockPos targetPos;

        @Inject(method = "hasArrivedAtCurrentPoint()Z", at = @At("HEAD"), cancellable = true)
        private void cg$vehicleArrival(CallbackInfoReturnable<Boolean> result) {
            if (GroundVehicleRoute.arrived(mob, this, GroundVehicleRoute.patrolTarget(mob, targetPos))) result.setReturnValue(true);
        }
    }

    @Mixin(value = FormMoveGoal.class, remap = false)
    abstract static class Formation {
        @Shadow private BaseCombatEntity mob;
        @Shadow private BlockPos targetPos;
        @Shadow private BlockPos movementTargetPos;
        @Shadow private Vec3 recoveredSlotCenter;

        @Inject(method = "hasReachedFirstStageTarget()Z", at = @At("HEAD"), cancellable = true)
        private void cg$firstStageArrival(CallbackInfoReturnable<Boolean> result) {
            if ((movementTargetPos == null || movementTargetPos.equals(targetPos))
                    && cg$commandArrived()) result.setReturnValue(true);
        }

        @Inject(method = "hasReachedSecondStageSlot()Z", at = @At("HEAD"), cancellable = true)
        private void cg$slotArrival(CallbackInfoReturnable<Boolean> result) {
            if (recoveredSlotCenter == null && cg$commandArrived()) result.setReturnValue(true);
        }

        @Inject(method = "hasReachedSecondStageSlot()Z", at = @At("RETURN"), cancellable = true)
        private void cg$waitForTrenchSlot(CallbackInfoReturnable<Boolean> result) {
            if (result.getReturnValueZ() && recoveredSlotCenter == null && TrenchWork.aboveTrenchMarker(mob, targetPos)) {
                result.setReturnValue(false);
            }
        }

        @Unique private boolean cg$commandArrived() {
            return GroundVehicleRoute.commandArrived(mob, (Goal) (Object) this);
        }
    }

    @Mixin(value = CombatSurfaceMoveGoal.class, remap = false)
    abstract static class SurfaceMove {
        @Shadow private BaseCombatEntity unit;

        @Redirect(method = "m_8037_()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_165925_()D"))
        private double cg$horizontalArrival(Vec3 offset) {
            return GroundVehicleRoute.commandArrived(unit, (Goal) (Object) this) ? 0 : offset.horizontalDistanceSqr();
        }
    }
}

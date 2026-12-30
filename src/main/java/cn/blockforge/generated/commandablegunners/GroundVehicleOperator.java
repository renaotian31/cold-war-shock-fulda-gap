package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import cn.blockforge.generated.commandablegunners.mixin.GroundPatrolGoalAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.CombatAlertMovement;
import ydmsama.hundred_years_war.main.entity.goals.CombatSurfaceMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.FormMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.FollowEntityGoal;
import ydmsama.hundred_years_war.main.entity.goals.TargetAttackGoal;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.goals.PatrolGoal;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** 地面驾驶位、上车资格和移动命令的共用规则。 */
public interface GroundVehicleOperator {
    VehicleEntity drivenVehicle();
    GroundPatrolGoalAccess activeGroundPatrol();

    static GroundPatrolGoalAccess runningPatrol(BaseCombatEntity driver, GoalSelector goals) {
        if (driver.getCurrentCommandedGoal() != null || driver.getPatrolPoints().isEmpty()
                || !driver.getNavyPatrolPoints().isEmpty() || driver.shouldPauseCombatMovementAfterTargetLoss()) return null;
        for (WrappedGoal goal : goals.getAvailableGoals()) {
            if (goal.isRunning() && goal.getGoal() instanceof PatrolGoal patrol) {
                var access = (GroundPatrolGoalAccess) patrol;
                return access.cg$hasPatrolCombatTarget() ? null : access;
            }
        }
        return null;
    }

    static VehicleEntity vehicleOf(Entity entity) {
        return entity instanceof GroundVehicleOperator driver ? driver.drivenVehicle() : null;
    }

    static VehicleEntity occupiedDriverSeat(BaseCombatEntity unit) {
        if (!(unit.getVehicle() instanceof VehicleEntity vehicle)) return null;
        return vehicle.getNthEntity(0) == unit && !vehicle.isWreck() ? vehicle : null;
    }

    static boolean isUnarmoredGroundVehicle(VehicleEntity vehicle) {
        return vehicle.getVehicleType() == VehicleType.CAR && vehicle.getEngineInfo() instanceof EngineInfo.Wheel;
    }

    static boolean isDriverGroundVehicle(VehicleEntity vehicle) {
        // 交车时尚未执行首次 travel，先从车型配置读取引擎类型。
        var engine = vehicle.getEngineInfo();
        if (engine instanceof EngineInfo.Wheel) return true;
        if (engine != null && !(engine instanceof EngineInfo.Track)) return false;
        if (NatoFactoryRoster.contains(net.minecraft.world.entity.EntityType.getKey(vehicle.getType()).toString())) {
            if (engine != null) return true;
            var initial = vehicle.computed().getEngineType();
            return initial == EngineType.WHEEL || initial == EngineType.TRACK;
        }
        return engine != null && (vehicle.hasTurret() || vehicle.hasPassengerWeaponStation());
    }

    static boolean canBoard(UUID allowedLastDriver, VehicleEntity vehicle, boolean unarmoredOnly) {
        return (unarmoredOnly ? isUnarmoredGroundVehicle(vehicle) : isDriverGroundVehicle(vehicle))
                && hasAvailableDriverSeat(allowedLastDriver, vehicle);
    }

    static boolean isGroundMoveOrder(Goal goal) {
        if (goal instanceof CombatAlertMovement alert && alert.isCombatAlertMovement()) return false;
        return goal instanceof MoveToBlockGoal || goal instanceof FormMoveGoal
                || goal instanceof CombatSurfaceMoveGoal surface && !surface.destination().isNaval();
    }

    static boolean hasAvailableDriverSeat(UUID allowedLastDriver, VehicleEntity vehicle) {
        return vehicle.getMaxPassengers() > 0 && vehicle.getNthEntity(0) == null
                && canAccessVehicle(allowedLastDriver, vehicle);
    }

    static boolean canAccessVehicle(UUID allowedLastDriver, VehicleEntity vehicle) {
        if (!vehicle.isAlive() || vehicle.isWreck() || SuperbWarfareCompat.locked(vehicle)
                || SuperbWarfareCompat.beingTowed(vehicle)) return false;
        try {
            String lastDriver = vehicle.getLastDriverUUID();
            return lastDriver.isBlank() || lastDriver.equals("undefined") || allowedLastDriver.equals(UUID.fromString(lastDriver));
        } catch (IllegalArgumentException invalidOwner) {
            return false;
        }
    }

    static boolean canOrderBoarding(Player player, BaseCombatEntity unit) {
        return !unit.level().isClientSide && unit.isAlive() && !player.isSpectator() && player.level() == unit.level()
                && ServerRelationHelper.hasControlOver(player, unit);
    }

    static boolean takeDriverSeat(BaseCombatEntity unit, VehicleEntity vehicle) {
        if (!unit.m_7998_(vehicle, false)) return false;
        if ((vehicle.getSeatIndex(unit) != 0 && !vehicle.changeSeat(unit, 0)) || occupiedDriverSeat(unit) != vehicle) {
            unit.m_8127_();
            return false;
        }
        unit.clearCommandedGoals();
        unit.stopActiveMovementIntent();
        return true;
    }

    static void message(Player player, String key, ChatFormatting color) {
        player.displayClientMessage(Component.translatable("message.commandable_gunners.driver." + key).withStyle(color), true);
    }

    static Vec3 commandedDrivePoint(BaseCombatEntity unit, BooleanSupplier suppressCombatAlertMovement) {
        var current = unit.getCurrentCommandedGoal();
        if (current == null) return null;
        var goal = current.goal;
        if (goal instanceof CombatAlertMovement alert && alert.isCombatAlertMovement()
                && suppressCombatAlertMovement.getAsBoolean()) return null;
        if (goal instanceof FollowEntityGoal follow && follow.getCommandMarkerEntity() != null) {
            return follow.getCommandMarkerEntity().position();
        }
        if (goal instanceof TargetAttackGoal attack && attack.getCommandMarkerEntity() != null) {
            return attack.getCommandMarkerEntity().position();
        }
        if (goal instanceof GroundWaypoint leg && leg.driving()) return leg.center();
        BlockPos destination;
        if (goal instanceof MoveToBlockGoal move) {
            destination = move.getCommandMarkerPosition();
            if (destination == null) destination = move.getRequestedCommandPosition();
        } else if (goal instanceof FormMoveGoal formation) {
            destination = formation.getCommandMarkerPosition();
            if (destination == null) destination = formation.getRequestedCommandPosition();
        } else if (goal instanceof CombatSurfaceMoveGoal surface && !surface.destination().isNaval()) {
            return surface.destination().position(unit.level());
        } else {
            return null;
        }
        return destination == null ? null : SableEntityRotationCompat.projectCommandPositionToWorld(
                unit.level(), Vec3.atBottomCenterOf(destination));
    }

    static double arrivalRadius(VehicleEntity vehicle) {
        return Math.max(1.1D, Math.min(2.0D, vehicle.getBbWidth() * 0.4D));
    }
}

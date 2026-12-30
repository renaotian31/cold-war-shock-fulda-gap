package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.Set;
import java.util.UUID;

/** 沿用地面寻路提供的转向点，抵达则按车身中心与玩家标记的水平距离判断。 */
public final class GroundWaypoint extends MoveToBlockGoal {
    private final BaseCombatEntity driver;
    private final VehicleEntity vehicle;
    final PassengerStop stop;
    final Float facing;
    final boolean exactSlot;
    private final Vec3 parkingPosition;
    private final MixedMarch march;
    private final Set<UUID> parkingGroup;
    private long directTick = Long.MIN_VALUE;
    private boolean arrived;

    GroundWaypoint(BaseCombatEntity driver, VehicleEntity vehicle, VehicleFormation.Slot slot,
                   PassengerStop stop, Float facing, boolean exactSlot, MixedMarch march, Set<UUID> parkingGroup) {
        super(driver, 1.0, UUID.randomUUID());
        this.driver = driver;
        this.vehicle = vehicle;
        this.stop = stop;
        this.facing = facing;
        this.exactSlot = exactSlot;
        this.parkingPosition = slot.position();
        this.march = march;
        this.parkingGroup = parkingGroup;
        if (march != null && GroundVehicleOperator.isDriverGroundVehicle(vehicle)) march.vehicles.add(this);
        setTargetPos(slot.block());
        setRequestedCommandPosition(slot.block());
    }

    void issue(ServerPlayer player, boolean queue) {
        driver.clearPatrolPoints();
        if (!queue || driver.getCurrentCommandedGoal() == null) {
            MarchFire.replaceMovement(driver);
            driver.stopActiveMovementIntent();
            driver.setCommandHold(false);
            driver.setShouldExecuteNext(false);
        }
        driver.addCustomGoal(1, this);
        Headquarters.acceptedGoal(player, driver, this);
    }

    public boolean driving() { return GroundVehicleOperator.vehicleOf(driver) == vehicle; }

    Vec3 center() {
        return SableEntityRotationCompat.projectCommandPositionToWorld(driver.level(), parkingPosition);
    }

    boolean sharesParkingLayout(VehicleEntity other) { return parkingGroup.contains(other.getUUID()); }

    boolean hasRoadPace() { return march != null; }

    VehicleEntity mixedVehicle() { return vehicle; }

    boolean activeMixedVehicle() {
        var current = driver.getCurrentCommandedGoal();
        return driver.isAlive() && vehicle.isAlive() && !arrived && driving() && current != null && current.goal == this;
    }

    boolean queuedMixedVehicle() {
        return driver.isAlive() && vehicle.isAlive() && !arrived && driving()
                && driver.getGoalQueue().stream().anyMatch(step -> step.goal == this);
    }

    void markDirect(long now) { directTick = now; }

    double paceLimit(long now, double speed) { return march == null ? speed : march.limit(now, speed); }

    boolean blocksInfantry(GroundVehicleRoute.Footprint pose, GroundVehicleRoute.Footprint start, Vec3 delta) {
        return march != null && march.blocks(pose, start, delta);
    }

    boolean canFollowInLane(VehicleEntity other, Vec3 direction) {
        if (march == null || !(other.getNthEntity(0) instanceof BaseCombatEntity leader)) return false;
        var current = leader.getCurrentCommandedGoal();
        if (current == null || !(current.goal instanceof GroundWaypoint leg) || leg.march != march
                || !leg.activeMixedVehicle() || leader.commandHold()
                || leg.directTick < driver.level().getGameTime() - 1) return false;
        Vec3 ahead = other.position().subtract(vehicle.position());
        Vec3 leaderRun = leg.center().subtract(other.position()).multiply(1, 0, 1).normalize();
        // 只有同向通往更前车位的队友才可跟车。真正移动时仍检查车身间距。
        return ahead.dot(direction) > 0 && Math.abs(ahead.x * direction.z - ahead.z * direction.x) < 2.5
                && leaderRun.dot(direction) > 0.96 && leg.center().subtract(center()).dot(direction) > 4;
    }

    static boolean parkIfArrived(BaseCombatEntity driver, VehicleEntity vehicle) {
        var current = driver.getCurrentCommandedGoal();
        if (current == null || !(current.goal instanceof GroundWaypoint leg) || leg.vehicle != vehicle) return false;
        Vec3 center = leg.center();
        if (!leg.arrived && !GroundVehicleRoute.arrived(driver, leg, center)) return false;
        if (!leg.arrived) {
            leg.arrived = true;
            driver.removeCustomGoal(leg);
            driver.stopActiveMovementIntent();
        }
        DriverVehicleControl.release(vehicle);
        if (leg.stop != null) {
            // 刹住惯性，等最后一名乘客真正换完座位状态。
            vehicle.setPower(0);
            vehicle.setDeltaMovement(vehicle.getDeltaMovement().multiply(0.5, 1, 0.5));
            if (!leg.stop.ready(vehicle, driver, center)) return true;
        }
        if (driver.getCurrentCommandedGoal() == current) {
            driver.stopCrossDomainMovement();
            driver.markMoveCommandArrived();
            leg.executeNext();
        }
        return true;
    }
}

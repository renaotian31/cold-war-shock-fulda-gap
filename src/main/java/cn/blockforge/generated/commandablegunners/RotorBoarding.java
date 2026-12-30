package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.entities.tags.SiegeUnit;
import ydmsama.hundred_years_war.main.entity.utils.CavalryMountToggleable;
import ydmsama.hundred_years_war.main.network.ServerPacketHandler;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** 「跟随空中载具」是一次性登机；只在飞机落稳且有乘员座位时完成。 */
public final class RotorBoarding {
    private static final long WAIT_TICKS = 20 * 90;
    private static final double BUTTON_RANGE = 10;
    private final Map<BaseCombatEntity, Long> waiting = new LinkedHashMap<>();
    private boolean boardedDuringPickup;

    public static boolean isAircraftOrder(BaseCombatEntity unit) {
        return !unit.level().isClientSide && unit.getFollowVehicleTarget() instanceof VehicleEntity aircraft
                && PilotAircraftControl.isAircraft(aircraft);
    }

    public static long followAssigned(BaseCombatEntity unit, long deadline) {
        if (!isAircraftOrder(unit)) return 0;
        var aircraft = (VehicleEntity)unit.getFollowVehicleTarget();
        long now = unit.level().getGameTime();
        if (deadline == 0) deadline = now + WAIT_TICKS;
        if (unit.getVehicle() == aircraft && aircraft.getSeatIndex(unit) > 0) {
            clearFollow(unit);
            return 0;
        }
        var pilot = VehicleDriver.rotorPilot(aircraft);
        if (now >= deadline || !canReceive(aircraft, pilot, unit)) {
            clearFollow(unit);
            return 0;
        }
        if (RtsOrders.assignedForPickup(unit)) return deadline; // 到站装载仍由原有路线命令处理。
        if (pilot != null) pilot.rotorBoarding.waiting.put(unit, deadline);
        if (!PilotAircraftControl.isSettledOnLand(aircraft)) {
            if (!unit.getNavigation().isDone()) unit.stopActiveMovementIntent();
            return deadline;
        }
        if (unit.tickCount % 5 != 0) return deadline;
        if (boardGrounded(unit, aircraft)) clearFollow(unit);
        else if (unit.tickCount % 20 == 0) approach(unit, aircraft);
        return deadline;
    }

    static boolean boardGrounded(BaseCombatEntity unit, VehicleEntity aircraft) {
        if (!mayBoard(aircraft, unit) || !inBoardingRange(unit, aircraft)) return false;
        int seat = passengerSeat(aircraft);
        if (seat < 1 || !unit.m_7998_(aircraft, true)) return false;
        int actual = aircraft.getSeatIndex(unit);
        if (actual == 0) aircraft.changeSeat(unit, seat);
        if (unit.getVehicle() == aircraft && aircraft.getSeatIndex(unit) > 0) return true;
        if (unit.getVehicle() == aircraft) unit.m_8127_();
        return false;
    }

    private static boolean inBoardingRange(BaseCombatEntity unit, VehicleEntity aircraft) {
        var hull = SuperbWarfareCompat.hull(aircraft);
        return Math.abs(unit.getY() - hull.minY) <= 2.5 && hull.distanceToSqr(unit.position()) <= 9;
    }

    private static void approach(BaseCombatEntity unit, VehicleEntity aircraft) {
        var hull = SuperbWarfareCompat.hull(aircraft);
        Vec3 feet = unit.position();
        double x = Math.max(hull.minX, Math.min(hull.maxX, feet.x));
        double z = Math.max(hull.minZ, Math.min(hull.maxZ, feet.z));
        double y = hull.minY + 0.2;
        var approaches = new java.util.ArrayList<>(java.util.List.of(
                new Vec3(hull.minX - 0.75, y, z), new Vec3(hull.maxX + 0.75, y, z),
                new Vec3(x, y, hull.minZ - 0.75), new Vec3(x, y, hull.maxZ + 0.75)));
        approaches.sort(Comparator.comparingDouble(feet::distanceToSqr));
        var navigation = unit.getNavigation();
        for (Vec3 point : approaches) {
            var path = navigation.createPath(BlockPos.containing(point), 1);
            if (path != null && path.canReach() && navigation.moveTo(path, 1.0)) return;
        }
    }

    private static int passengerSeat(VehicleEntity aircraft) {
        for (int seat = 1; seat < aircraft.getMaxPassengers(); seat++) {
            if (aircraft.getSeat(seat) != null && aircraft.getNthEntity(seat) == null) return seat;
        }
        return -1;
    }

    static boolean orderNearby(Player commander, BaseCombatEntity unit) {
        VehicleEntity aircraft = unit.level().getEntitiesOfClass(VehicleEntity.class,
                        unit.getBoundingBox().inflate(BUTTON_RANGE, 96, BUTTON_RANGE), candidate -> {
                            VehicleDriver pilot = VehicleDriver.rotorPilot(candidate);
                            return pilot != null && ServerRelationHelper.hasControlOver(commander, pilot)
                                    && horizontalDistanceSqr(unit, candidate) <= BUTTON_RANGE * BUTTON_RANGE
                                    && canReceive(candidate, pilot, unit);
                        }).stream().min(Comparator.comparingDouble(unit::distanceToSqr)).orElse(null);
        if (aircraft == null) return false;
        if (commander instanceof net.minecraft.server.level.ServerPlayer player
                && TrenchWork.departForVehicle(player, unit, aircraft.blockPosition(), () -> orderNearby(commander, unit))) return true;
        unit.clearCommandedGoals();
        unit.clearPatrolPoints();
        unit.clearFollowTargets();
        unit.stopActiveMovementIntent();
        unit.setFollowVehicleTarget(aircraft);
        return unit.getFollowVehicleTarget() == aircraft;
    }

    private static double horizontalDistanceSqr(Entity a, Entity b) {
        return a.position().subtract(b.position()).horizontalDistanceSqr();
    }

    private static boolean canReceive(VehicleEntity aircraft, VehicleDriver pilot, BaseCombatEntity unit) {
        if (unit.level() != aircraft.level() || unit.isPassenger() || !unit.isAlive() || !aircraft.isAlive()
                || unit.isNoAi() || unit.isArmyRecallFrozen() || unit instanceof SiegeUnit
                || unit instanceof CavalryMountToggleable cavalry && cavalry.isHorseEnabled()
                || aircraft.isWreck() || SuperbWarfareCompat.locked(aircraft)
                || SuperbWarfareCompat.beingTowed(aircraft) || passengerSeat(aircraft) < 1) return false;
        if (pilot != null && (pilot.isNoAi() || pilot.isArmyRecallFrozen() || pilot.isUnloadingRotorPassengers(aircraft))) return false;
        var captain = aircraft.getNthEntity(0);
        if (captain != null) {
            return captain != unit && (ServerRelationHelper.hasSameRelationOwner(unit, captain)
                    || ServerRelationHelper.isControlRelation(unit, captain));
        }
        var owner = unit.getOwnerUUID();
        return owner != null && GroundVehicleOperator.canAccessVehicle(owner, aircraft);
    }

    Vec3 pickupPoint(VehicleEntity aircraft, VehicleDriver pilot) {
        long now = aircraft.level().getGameTime();
        waiting.entrySet().removeIf(entry -> {
            BaseCombatEntity unit = entry.getKey();
            if (unit.getVehicle() == aircraft && aircraft.getSeatIndex(unit) > 0) {
                // 验证确实坐上飞机，而不是仅仅走到起落架旁或跟随命令消失。
                boardedDuringPickup = true;
                if (unit.getFollowVehicleTarget() == aircraft) clearFollow(unit);
                return true;
            }
            if (unit.getFollowVehicleTarget() != aircraft) return true;
            if (now < entry.getValue() && canReceive(aircraft, pilot, unit)) return false;
            clearFollow(unit);
            return true;
        });
        if (!waiting.isEmpty()) return waiting.keySet().iterator().next().position();
        if (boardedDuringPickup) {
            boardedDuringPickup = false;
            if (pilot.canAcceptFlightOrders() && PilotAircraftControl.isSettledOnLand(aircraft)) {
                pilot.beginRotorClimb(aircraft);
            }
        }
        return null;
    }

    public static boolean mayBoard(VehicleEntity aircraft, Entity passenger) {
        if (!(passenger instanceof BaseCombatEntity unit) || unit.getFollowVehicleTarget() != aircraft
                || !PilotAircraftControl.isAircraft(aircraft)) return true;
        return canReceive(aircraft, VehicleDriver.rotorPilot(aircraft), unit)
                && PilotAircraftControl.isSettledOnLand(aircraft);
    }

    void cancel(VehicleEntity aircraft) {
        for (BaseCombatEntity unit : waiting.keySet()) {
            if (unit.getFollowVehicleTarget() == aircraft) clearFollow(unit);
        }
        waiting.clear();
        boardedDuringPickup = false;
    }

    private static void clearFollow(BaseCombatEntity unit) {
        unit.clearFollowTargets();
        unit.stopActiveMovementIntent();
        ServerPacketHandler.sendClearFollowTargetToAll(unit.getUUID());
    }
}

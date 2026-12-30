package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.entities.tags.SiegeUnit;
import ydmsama.hundred_years_war.main.entity.utils.CavalryMountToggleable;
import ydmsama.hundred_years_war.main.entity.utils.ManualOrderAdmission;
import ydmsama.hundred_years_war.main.network.ServerPacketHandler;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** 一个停靠点只服务一辆车。名单在停稳后确定，而不是下令时或飞越上空时。 */
final class PassengerStop {
    private static final double PICKUP_RADIUS = 10;
    private final UUID commander;
    private final UUID transport;
    private final boolean loading;
    private final List<BaseCombatEntity> group = new ArrayList<>();
    private int settledTicks;
    private long lastTick = Long.MIN_VALUE;
    private long nextNotice;
    private int confirmed;

    PassengerStop(ServerPlayer player, VehicleEntity vehicle, RoutePreview.Kind action) {
        commander = player.getUUID();
        transport = vehicle.getUUID();
        loading = action == RoutePreview.Kind.LOAD;
    }

    boolean assigned(BaseCombatEntity unit) { return group.contains(unit); }
    boolean complete() { return confirmed >= 5; }
    boolean matches(VehicleEntity vehicle) { return vehicle != null && transport.equals(vehicle.getUUID()); }

    boolean ready(VehicleEntity vehicle, BaseCombatEntity driver, Vec3 point) {
        if (!(vehicle.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        if (now == lastTick) return false;
        lastTick = now;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(commander);
        if (player == null || !player.isAlive() || player.isSpectator() || player.level() != level
                || !ServerRelationHelper.hasControlOver(player, driver)) {
            // 指挥关系失效：结束这条命令，不再操作任何乘客。
            driver.clearCommandedGoals();
            return false;
        }
        if (!PilotAircraftControl.isSettledOnLand(vehicle) || SuperbWarfareCompat.beingTowed(vehicle)) {
            settledTicks = confirmed = 0;
            return false;
        }
        if (++settledTicks < 5) return false;
        boolean complete = loading ? load(player, vehicle, point) : unload(player, vehicle, driver);
        if (!complete) {
            confirmed = 0;
            if (now >= nextNotice) {
                String key = !loading ? "leaving" : SuperbWarfareCompat.locked(vehicle) ? "locked"
                        : freeSeats(vehicle) == 0 ? "full" : group.isEmpty() ? "waiting" : "boarding";
                player.displayClientMessage(Component.translatable("message.commandable_gunners.route." + key), true);
                nextNotice = now + 80;
            }
            return false;
        }
        // 连续确认，避免上一刻刚挂上座位、下一刻却被载具拒绝。
        confirmed++;
        return complete();
    }

    boolean unloading() { return !loading; }

    void failUnload(VehicleEntity vehicle) {
        if (vehicle.level() instanceof ServerLevel level) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(commander);
            if (player != null) VehicleDriver.message(player, "rotor_landing_failed", net.minecraft.ChatFormatting.YELLOW);
        }
    }

    private boolean unload(ServerPlayer player, VehicleEntity vehicle, BaseCombatEntity driver) {
        boolean complete = true;
        for (var rider : List.copyOf(vehicle.getPassengers())) {
            if (rider == driver || !(rider instanceof BaseCombatEntity unit) || unit instanceof VehicleDriver
                    || VehicleCrew.isRotorCrew(vehicle, unit) || !unit.isAlive()
                    || !ServerRelationHelper.hasControlOver(player, unit)) continue;
            if (!dismount(unit, vehicle)) complete = false;
        }
        return complete;
    }

    static boolean dismount(BaseCombatEntity unit, VehicleEntity vehicle) {
        if (unit.getVehicle() != vehicle) return vehicle.getSeatIndex(unit) < 0;
        if (unit.isArmyRecallFrozen() || !unit.canUseLeaveVehicleAction()) return false;
        if (unit.getFollowVehicleTarget() == vehicle) {
            unit.clearFollowTargets();
            unit.stopActiveMovementIntent();
            ServerPacketHandler.sendClearFollowTargetToAll(unit.getUUID());
        }
        if (unit instanceof VehicleDriver pilot) pilot.leaveLandedAircraft();
        else unit.leaveVehicleAction();
        return unit.getVehicle() != vehicle && vehicle.getSeatIndex(unit) < 0;
    }

    private static int freeSeats(VehicleEntity vehicle) {
        int count = 0;
        for (int i = 1; i < vehicle.getMaxPassengers(); i++) if (vehicle.getNthEntity(i) == null) count++;
        return count;
    }

    private static boolean seated(VehicleEntity vehicle, BaseCombatEntity unit) {
        return unit.getVehicle() == vehicle && vehicle.getSeatIndex(unit) > 0;
    }

    private static boolean available(ServerPlayer player, VehicleEntity vehicle, BaseCombatEntity unit) {
        return !(unit instanceof VehicleDriver) && !(unit instanceof SiegeUnit) && !unit.isPassenger()
                && (!(unit instanceof CavalryMountToggleable cavalry) || !cavalry.isHorseEnabled())
                && !unit.isNoAi() && !unit.isArmyRecallFrozen() && GroundVehicleOperator.canOrderBoarding(player, unit)
                && (unit.getFollowVehicleTarget() == vehicle || unit.getActiveFollowTargetEntity() == null
                    && unit.getCurrentCommandedGoal() == null && unit.getGoalQueue().isEmpty())
                && ManualOrderAdmission.canFollow(unit, vehicle);
    }

    private boolean load(ServerPlayer player, VehicleEntity vehicle, Vec3 point) {
        group.removeIf(unit -> !unit.isAlive() || unit.level() != vehicle.level()
                || !ServerRelationHelper.hasControlOver(player, unit));
        if (group.isEmpty()) {
            int seats = freeSeats(vehicle);
            if (seats == 0 || SuperbWarfareCompat.locked(vehicle) || settledTicks % 10 != 5) return false;
            var area = new AABB(point, point).inflate(PICKUP_RADIUS, 5, PICKUP_RADIUS);
            var candidates = vehicle.level().getEntitiesOfClass(BaseCombatEntity.class, area,
                    unit -> unit.position().subtract(point).horizontalDistanceSqr() <= PICKUP_RADIUS * PICKUP_RADIUS
                            && available(player, vehicle, unit) && !RtsOrders.assignedForPickup(unit));
            candidates.sort(Comparator.comparingDouble(unit -> unit.distanceToSqr(vehicle)));
            group.addAll(candidates.subList(0, Math.min(seats, candidates.size())));
            if (group.isEmpty()) return false;
        }
        for (var unit : group) {
            if (seated(vehicle, unit)) continue;
            if (settledTicks % 5 != 0 || SuperbWarfareCompat.locked(vehicle) || freeSeats(vehicle) == 0
                    || !available(player, vehicle, unit)) continue;
            // 到站接人也不能隔着壕壁直接吸到车座上；出壕期间不抢占士兵的梯口寻路。
            if (TrenchWork.leaving(unit) || TrenchWork.departForVehicle(player, unit, vehicle.blockPosition(), () -> {})) continue;
            if (SuperbWarfareCompat.hull(vehicle).distanceToSqr(unit.position()) > 16) {
                if (settledTicks % 20 == 5 && unit.distanceToSqr(vehicle) <= 80 * 80)
                    unit.getNavigation().moveTo(vehicle, 1.0);
                continue;
            }
            // 只在实际尝试入座时给出指定载具，失败也不留下一个会追车的跟随命令。
            boolean temporary = unit.getFollowVehicleTarget() != vehicle;
            if (temporary) unit.setFollowVehicleTarget(vehicle);
            try {
                if (unit.getFollowVehicleTarget() == vehicle && (PilotAircraftControl.isAircraft(vehicle)
                        ? RotorBoarding.boardGrounded(unit, vehicle) : unit.m_7998_(vehicle, false))) {
                    unit.stopActiveMovementIntent();
                }
            } finally {
                if ((temporary || seated(vehicle, unit)) && unit.getFollowVehicleTarget() == vehicle)
                    unit.clearFollowTargets();
            }
        }
        return group.stream().allMatch(unit -> seated(vehicle, unit));
    }
}

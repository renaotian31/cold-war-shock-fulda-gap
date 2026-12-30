package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import ydmsama.hundred_years_war.main.entity.goals.FollowEntityGoal;
import ydmsama.hundred_years_war.main.entity.goals.MarchFormationGoal;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** 只记录阵亡造成的空位。按车、按侧补一次，不把附近路过的步兵拉进队伍。 */
final class RearRelief {
    private record Vacancy(UUID issuer, int side, long since) {}
    private static final Map<VehicleEntity, List<Vacancy>> VACANCIES = new WeakHashMap<>();

    private RearRelief() {}

    static void clear(VehicleEntity vehicle) { VACANCIES.remove(vehicle); }

    static void vacate(VehicleEntity vehicle, UUID issuer, int side) {
        if (!vehicle.isAlive() || vehicle.isWreck()) return;
        var list = VACANCIES.computeIfAbsent(vehicle, key -> new ArrayList<>(2));
        list.removeIf(v -> v.side == side);
        list.add(new Vacancy(issuer, side, vehicle.level().getGameTime()));
    }

    static void tick(VehicleEntity vehicle) {
        var list = VACANCIES.get(vehicle);
        if (list == null || !(vehicle.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        // 等车完成本刻移动再找站位。暂时被挡住时再试几次；没人能补时不停车。
        for (var vacancy : List.copyOf(list)) {
            long age = now - vacancy.since;
            if (age > 60 || !vehicle.isAlive() || vehicle.isInWater() || vehicle.isWreck()) {
                list.remove(vacancy);
                continue;
            }
            if (age % 5 != 0 && age != 1) continue;
            var player = level.getServer().getPlayerList().getPlayer(vacancy.issuer);
            if (player == null || player.level() != level || ServerRelationHelper.isEnemyRelation(player, vehicle)
                    || vehicle.getPassengers().stream().anyMatch(p -> ServerRelationHelper.isEnemyRelation(player, p))
                    || fill(level, player, vehicle, vacancy.side)) list.remove(vacancy);
        }
        if (list.isEmpty()) clear(vehicle);
    }

    private static boolean fill(ServerLevel level, ServerPlayer player, VehicleEntity vehicle, int side) {
        var cfg = CoverConfig.get();
        var line = VehicleCover.rearLine(vehicle, cfg);
        var face = line.vehicleFace();
        var slot = VehicleCover.reliefSlot(level, line, cfg, side);
        if (slot == null) return false;
        var area = new AABB(face.edge(), face.edge()).inflate(16, 3, 16);
        var candidates = new ArrayList<CommandableGunner>();
        for (var u : level.getEntitiesOfClass(CommandableGunner.class, area, Entity::isAlive)) {
            var a = u.coverOrder;
            if (a != null && a.line.vehicleFace() != null && a.line.vehicleFace().vehicle() == vehicle
                    && a.line.vehicleFace().side() == Direction.NORTH && a.slot.leaning()
                    && Math.signum(a.slot.along()) == side) return true;
            var relative = u.position().subtract(face.edge());
            double behind = relative.dot(face.normal());
            if (behind < .05 || behind > 12 || Math.abs(relative.dot(face.tangent())) > face.halfSpan() + 3
                    || !follows(u, vehicle) || !RtsOrders.allowed(player, u) || !CoverOrders.infantry(u, vehicle)
                    || !u.onGround() || TrenchWork.assigned(u) || DefenseWork.controls(u)
                    || RtsOrders.assignedForPickup(u)) continue;
            candidates.add(u);
        }
        candidates.sort(Comparator.comparingDouble((CommandableGunner u) -> u.position().distanceToSqr(slot.at()))
                .thenComparingInt(Entity::getId));
        for (var candidate : candidates) {
            if (CoverOrders.takeOver(player, candidate, line, slot)) return true;
        }
        return false;
    }

    private static boolean follows(CommandableGunner unit, VehicleEntity vehicle) {
        var a = unit.coverOrder;
        if (a != null) {
            var face = a.line.vehicleFace();
            return face != null && face.vehicle() == vehicle && face.side() == Direction.NORTH && !a.slot.leaning();
        }
        var current = unit.getCurrentCommandedGoal();
        if (current != null && current.goal instanceof MixedFootGoal mixed) return mixed.follows(vehicle);
        Entity target = unit.getActiveFollowTargetEntity();
        if (current != null && current.goal instanceof FollowEntityGoal follow) target = follow.getCommandMarkerEntity();
        if (current != null && current.goal instanceof MarchFormationGoal march) target = march.getCommandFollowTarget();
        return target == vehicle || target != null && target == vehicle.getNthEntity(0);
    }
}

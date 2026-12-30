package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** 已就位的车尾探头兵。车先完成碰撞移动，再按实际车身位置走一步，不依赖兵和车的更新先后。 */
public final class RearEscort {
    private static final int MAX_BLOCKED_TICKS = 40;
    private static final Map<VehicleEntity, List<RearEscort>> TEAMS = new IdentityHashMap<>();
    private final VehicleEntity vehicle;
    private final CommandableGunner unit;
    private final Vec3 offset;
    private final float initialYaw, facing;
    private float lastYaw;
    private int blocked;

    private RearEscort(VehicleEntity vehicle, CommandableGunner unit) {
        this.vehicle = vehicle;
        this.unit = unit;
        offset = unit.coverOrder.slot.at().subtract(vehicle.position());
        initialYaw = lastYaw = vehicle.getYRot();
        facing = unit.coverOrder.slot.yaw();
    }

    static void attach(CommandableGunner unit, CoverOrders.Assignment order) {
        var face = order.line.vehicleFace();
        // 车身局部坐标的负 Z 才是车尾，不能按世界朝北判断。
        if (face == null || face.side() != Direction.NORTH || order.slot.prone()
                || PilotAircraftControl.isAircraft(face.vehicle()) || face.vehicle().isWreck()) return;
        // 同一排中间的步兵保持原姿势跟车，作为两侧的后备。补位者到达前只预留位置。
        if (order.escort == null) {
            order.escort = new RearEscort(face.vehicle(), unit);
            TEAMS.computeIfAbsent(face.vehicle(), ignored -> new ArrayList<>(2)).add(order.escort);
        }
        unit.setCoverDestination(order.slot);
    }

    void detach() {
        var team = TEAMS.get(vehicle);
        if (team != null && team.remove(this) && team.isEmpty()) TEAMS.remove(vehicle);
    }

    static void disband(VehicleEntity vehicle) {
        var team = TEAMS.remove(vehicle);
        if (team != null) for (var foot : team) CoverOrders.cancel(foot.unit);
        RearRelief.clear(vehicle);
    }

    static boolean paired(BaseCombatEntity unit, List<BaseCombatEntity> selection) {
        if (!(unit instanceof CommandableGunner gunner) || gunner.coverOrder == null) return false;
        var escort = gunner.coverOrder.escort;
        return escort != null && selection.stream().anyMatch(driver -> GroundVehicleOperator.vehicleOf(driver) == escort.vehicle);
    }

    boolean valid() {
        return vehicle.isAlive() && !vehicle.isWreck() && !vehicle.isInWater() && unit.level() == vehicle.level()
                && Math.abs(unit.getY() - vehicle.getY() - offset.y) < 1.6;
    }

    private boolean waiting() {
        return blocked > 0 || unit.coverOrder == null || !unit.coverOrder.ready;
    }

    private Vec3 gap() {
        float angle = Mth.wrapDegrees(vehicle.getYRot() - initialYaw);
        Vec3 target = vehicle.position().add(offset.yRot(-angle * Mth.DEG_TO_RAD));
        return target.subtract(unit.position()).multiply(1, 0, 1);
    }

    /** 转向时外侧兵走的弧线也占用步长。直行、绕行、起步和停车都只限速，不额外给油。 */
    public static void pace(VehicleEntity vehicle) {
        var team = TEAMS.get(vehicle);
        if (team == null) return;
        float turn = Mth.wrapDegrees(vehicle.getYRot() - team.get(0).lastYaw);
        double limit = Double.POSITIVE_INFINITY;
        for (var foot : team) {
            double walk = foot.waiting() ? 0 : MixedMarch.walkingSpeed(foot.unit);
            limit = Math.min(limit, Math.toDegrees(.65 * walk / Math.max(1, foot.offset.horizontalDistance())));
        }
        if (Math.abs(turn) > limit) {
            vehicle.setYRot(team.get(0).lastYaw + (float)Math.copySign(limit, turn));
            vehicle.setDeltaRot(0);
        }
        vehicle.setDeltaMovement(limitMove(vehicle, vehicle.getDeltaMovement()));
    }

    public static Vec3 limitMove(VehicleEntity vehicle, Vec3 motion) {
        if (vehicle.level().isClientSide) return motion;
        var team = TEAMS.get(vehicle);
        if (team == null) return motion;
        double speed = motion.horizontalDistance(), limit = speed;
        for (var foot : team) {
            double remaining = MixedMarch.walkingSpeed(foot.unit) - foot.gap().horizontalDistance();
            limit = Math.min(limit, foot.waiting() ? 0 : Math.max(0, remaining));
        }
        if (limit >= speed) return motion;
        return motion.multiply(limit / speed, 1, limit / speed);
    }

    public static void afterMove(VehicleEntity vehicle) {
        var team = TEAMS.get(vehicle);
        if (team != null) for (var foot : List.copyOf(team)) {
            var a = foot.unit.coverOrder;
            if (a == null || a.escort != foot) continue;
            if (!a.ready) {
                if (!foot.unit.isAlive() || vehicle.level().getGameTime() > a.expires) CoverOrders.failedTravel(foot.unit);
                continue;
            }
            Vec3 delta = foot.gap();
            if (!foot.valid() || !CoverOrders.infantry(foot.unit) || delta.horizontalDistanceSqr() > 1.25 * 1.25) {
                CoverOrders.cancel(foot.unit);
                continue;
            }
            foot.lastYaw = vehicle.getYRot();
            if (foot.step(a, delta)) foot.blocked = 0;
            else if (++foot.blocked >= MAX_BLOCKED_TICKS) CoverOrders.cancel(foot.unit);
        }
        RearRelief.tick(vehicle);
    }

    private boolean step(CoverOrders.Assignment order, Vec3 delta) {
        double distance = delta.horizontalDistance();
        float yaw = Mth.wrapDegrees(facing + Mth.wrapDegrees(lastYaw - initialYaw));
        var slot = order.slot;
        if (distance > .0001) {
            double speed = MixedMarch.walkingSpeed(unit);
            Vec3 step = delta.scale(Math.min(1, speed / distance));
            Vec3 next = unit.position().add(step);
            double floor = CoverLayout.ground(unit.level(), next, .75, .6);
            if (!Double.isFinite(floor) || !unit.onGround()) return false;
            Vec3 eye = CoverLean.offset(yaw, slot.stance());
            Vec3 shoulder = new Vec3(next.x, Math.max(unit.getY(), floor) + eye.y, next.z);
            var head = new AABB(shoulder, shoulder.add(eye.x, 0, eye.z)).inflate(.22, .24, .22);
            if (unit.level().getBlockCollisions(unit, head).iterator().hasNext()
                    || !VehicleClearance.clearStep(unit.level(), unit.getBoundingBox(), step)) return false;
            // 由原版处理台阶、墙和脚下支撑，不能把士兵直接传到车后或穿过障碍。
            unit.move(MoverType.SELF, new Vec3(step.x, -.08, step.z));
            if (unit.coverOrder != order) return false;
        }
        if (yaw != slot.yaw() || !slot.at().equals(unit.position())) {
            order.slot = new CoverLayout.Slot(unit.position(), slot.along(), slot.row(), true, slot.height(), slot.stance(), yaw);
            if (yaw != slot.yaw()) unit.setCoverDestination(order.slot);
            if (order.temporaryHome != null && order.temporaryHome.equals(unit.getHomePosition())
                    && !unit.blockPosition().equals(order.temporaryHome)) {
                order.temporaryHome = unit.blockPosition();
                unit.setHomePosition(order.temporaryHome);
            }
        }
        return gap().horizontalDistanceSqr() < .04 * .04;
    }
}

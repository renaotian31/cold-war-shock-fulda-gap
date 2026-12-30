package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuilderWorkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;

import java.util.List;
import java.util.Set;

/** 步兵先跟随车尾的移动虚影，车辆停车后再抵达预览中分配的最终站位。 */
final class MixedFootGoal extends MoveToBlockGoal {
    private static final int NO_PROGRESS_LIMIT = 300;
    private static final int VEHICLE_WAIT_LIMIT = 100;
    private static final int REJOIN_RADIUS = 22;
    BaseCombatEntity unit;
    final VehicleFormation.FootSlot slot;
    private final MixedMarch march;
    private final float facing;
    private Vec3 last, immediate, routed;
    private long progressAt, nextRoute, nextSlot, waitingSince = Long.MIN_VALUE;
    private boolean stationary, started;

    MixedFootGoal(BaseCombatEntity unit, VehicleFormation.FootSlot slot, MixedMarch march, float facing) {
        super(unit, 1, march.id);
        this.unit = unit;
        this.slot = slot;
        this.march = march;
        this.facing = facing;
        var block = BlockPos.containing(slot.position());
        setTargetPos(block);
        setRequestedCommandPosition(block);
    }

    void issue(ServerPlayer player, boolean queue) {
        if (!RtsOrders.allowed(player, unit) || !VehicleFormation.foot(unit)) return;
        boolean append = queue && (unit.getCurrentCommandedGoal() != null || !unit.getGoalQueue().isEmpty());
        if (!append) {
            if (unit instanceof EngineerUnit engineer && player.getUUID().equals(engineer.getOwnerUUID()))
                BuilderWorkManager.cancelJob(engineer);
            MarchFire.replaceMovement(unit);
            unit.stopActiveMovementIntent();
            unit.setCommandHold(false);
            unit.setShouldExecuteNext(false);
        }
        unit.clearPatrolPoints();
        march.infantry.add(this);
        unit.addCustomGoal(1, this);
        Headquarters.acceptedGoal(player, unit, this);
    }

    private boolean current() {
        var order = unit.getCurrentCommandedGoal();
        return order != null && order.goal == this;
    }

    boolean active() {
        return current() && VehicleFormation.foot(unit) && !unit.commandHold() && !unit.isHolding() && !unit.isNoAi();
    }

    boolean follows(com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity vehicle) {
        return active() && march.vehicles.stream().anyMatch(leg -> leg.mixedVehicle() == vehicle && leg.activeMixedVehicle());
    }

    boolean stuck(long now) { return last != null && now - progressAt > 90; }

    @Override public boolean m_8036_() { return current(); }
    @Override public boolean m_8045_() { return current(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void m_8056_() {
        // 轮到自己开始走才解除旧坚守，不提前改动仍在执行的上一段。
        if (!started && current() && VehicleFormation.foot(unit)) {
            started = true;
            unit.setHolding(false);
            unit.setCommandHold(false);
            unit.clearIdleFacingDirection();
            unit.startMoveCommand(march.id);
            unit.setCommandHomePosition(BlockPos.containing(slot.position()));
        }
        last = unit.position();
        progressAt = unit.level().getGameTime();
        nextRoute = progressAt + Math.floorMod(unit.getId(), 5);
        nextSlot = progressAt + Math.floorMod(unit.getId(), 4);
        waitingSince = Long.MIN_VALUE;
        routed = immediate = null;
        stationary = false;
    }
    @Override public void m_8041_() {
        if (current()) unit.stopActiveMovementIntent();
    }
    @Override public void updateEntityReference(BaseCombatEntity replacement) { unit = replacement; }

    Vec3 waypoint() { return immediate; }

    @Override public void m_8037_() {
        if (!current()) return;
        if (!VehicleFormation.foot(unit)) { finish(false); return; }
        if (!active()) return;
        long now = unit.level().getGameTime();
        Vec3 feet = unit.position();
        if (last == null || feet.distanceToSqr(last) >= .45 * .45) {
            last = feet;
            progressAt = now;
        }
        var frame = march.frame(now);
        Vec3 home = slot.position();
        if (frame == null) {
            if (march.waitingForVehicles()) {
                if (waitingSince == Long.MIN_VALUE) waitingSince = now;
                if (now - waitingSince < VEHICLE_WAIT_LIMIT) { halt(); return; }
            } else waitingSince = Long.MIN_VALUE;
            if (!stationary) {
                // 跟车时没赶上不算终点失败。停车后给每名士兵一次完整的归队机会。
                stationary = true;
                last = feet;
                progressAt = now;
                immediate = null;
                nextSlot = now;
                nextRoute = now;
            }
            if (now >= nextSlot) {
                nextSlot = now + 5;
                var shapes = VehicleClearance.around(unit.level(), new AABB(home, home).inflate(5, 3, 5), null);
                Vec3 checked = VehicleFormation.footSurface(unit, home, .25, shapes);
                if (checked != null) {
                    immediate = checked;
                } else if (immediate == null || VehicleFormation.footSurface(unit, immediate, .25, shapes) == null) {
                    // 车在下令之后挪进落点时，先等路让开。持续占用才从同一排的两侧或后面补位。
                    immediate = now - progressAt <= 35 ? null : alternate(home, Vec3.directionFromRotation(0, facing), shapes);
                }
            }
            if (immediate != null && near(feet, immediate, .40) && Math.abs(feet.y - immediate.y) < .30 && unit.onGround()
                    && VehicleClearance.clear(unit.level(), VehicleFormation.footBody(unit, immediate))) {
                finish(true);
                return;
            }
        } else if (now >= nextSlot || stationary) {
            waitingSince = Long.MIN_VALUE;
            stationary = false;
            nextSlot = now + 4;
            Vec3 follow = frame.rear().add(frame.side().scale(slot.lateral())).subtract(frame.forward().scale(slot.trail()));
            var shapes = VehicleClearance.around(unit.level(), new AABB(follow, follow).inflate(10, 5, 10), null);
            immediate = VehicleFormation.footSurface(unit, follow, 1.6, shapes);
            if (immediate == null) immediate = alternate(follow, frame.forward(), shapes);
            if (immediate != null && near(feet, immediate, 7)) immediate = peek(frame, immediate, shapes);
        }
        if (stationary && now - progressAt > NO_PROGRESS_LIMIT) { finish(false); return; }
        if (immediate == null || !stationary && near(feet, immediate, .55) && Math.abs(feet.y - immediate.y) <= .4) {
            halt();
            if (!stationary && immediate != null) progressAt = now;
            return;
        }
        move(now, feet, immediate);
    }

    private Vec3 alternate(Vec3 origin, Vec3 forward, List<GroundVehicleRoute.Footprint> shapes) {
        var side = new Vec3(forward.z, 0, -forward.x);
        for (int back = 0; back <= 2; back++) {
            for (int across : new int[]{0, -1, 1, -2, 2}) {
                if (back == 0 && across == 0) continue;
                Vec3 test = origin.add(side.scale(across * VehicleFormation.FOOT_GAP))
                        .subtract(forward.scale(back * VehicleFormation.FOOT_GAP));
                Vec3 point = VehicleFormation.footSurface(unit, test, 1.5, shapes);
                if (point != null && march.infantry.stream().noneMatch(other -> other != this && other.active()
                        && (near(point, other.slot.position(), 1.05) || other.immediate != null && near(point, other.immediate, 1.05))))
                    return point;
            }
        }
        return null;
    }

    private Vec3 peek(MixedMarch.Frame frame, Vec3 follow, List<GroundVehicleRoute.Footprint> shapes) {
        if (slot.trail() > 2.8 || !SquadCombat.canFight(unit)) return follow;
        var target = SquadCombat.currentTarget(unit);
        if (target == null || !unit.isTargetWithinAttackRange(target)) return follow;
        Vec3 eye = follow.add(0, unit.getEyeHeight(), 0);
        if (target.position().subtract(frame.rear()).dot(frame.forward()) <= 1
                || !SquadCombat.obstructsShot(unit, target, eye)) return follow;
        double left = frame.left() - unit.getBbWidth() * .5 - .55;
        double right = frame.right() + unit.getBbWidth() * .5 + .55;
        double preferred = slot.lateral() <= 0 ? left : right;
        for (double lateral : new double[]{preferred, preferred == left ? right : left}) {
            Vec3 probe = frame.rear().add(frame.side().scale(lateral)).subtract(frame.forward().scale(.65));
            if (probe.subtract(follow).horizontalDistanceSqr() > 25) continue;
            Vec3 at = VehicleFormation.footSurface(unit, probe, 1.1, shapes);
            if (at == null || march.infantry.stream().anyMatch(other -> other != this && other.active()
                    && other.immediate != null && near(at, other.immediate, 1.05))) continue;
            Vec3 viewpoint = at.add(0, unit.getEyeHeight(), 0);
            if (!SquadCombat.obstructsShot(unit, target, viewpoint)
                    && CoverLayout.clear(unit.level(), unit, viewpoint, target.getEyePosition())) return at;
        }
        return follow;
    }

    private void move(long now, Vec3 from, Vec3 to) {
        boolean close = from.distanceToSqr(to) < 8 * 8;
        if (close && !WireClearance.blocked(unit, from, to)
                && CoverLayout.straight(unit.level(), unit, from, to, 8, false)) {
            var traffic = VehicleFootpath.obstacles(unit, new AABB(from, to).inflate(1.5));
            if (VehicleFootpath.clear(traffic, from, to)) {
                unit.getNavigation().stop();
                unit.getMoveControl().setWantedPosition(to.x, to.y, to.z, 1.14);
                routed = null;
                return;
            }
        }
        var nav = unit.getNavigation();
        var path = nav.getPath();
        if (path instanceof VehicleFootpath detour && !detour.nextSegmentClear(unit)) {
            halt();
            path = null;
        }
        if (now < nextRoute || now - progressAt < 40 && path != null && !path.isDone()
                && routed != null && near(routed, to, 2.2)) return;
        nextRoute = now + 12 + Math.floorMod(unit.getId(), 5);
        if (now - progressAt >= 40) halt(); // 不反复使用看似还没走完、实际上已经卡住的旧路线。

        Vec3 delta = to.subtract(from);
        Vec3 leg = to;
        // 掉队很远时先走附近的一段；普通寻路可能给远目标返回只到眼前的残缺路线。
        if (delta.horizontalDistanceSqr() > 30 * 30) {
            Vec3 probe = from.add(delta.scale(REJOIN_RADIUS / delta.horizontalDistance()));
            Vec3 nearGround = VehicleFormation.footSurface(unit, probe, 2.5, List.of());
            if (nearGround != null) leg = nearGround;
        }
        var block = BlockPos.containing(leg.add(0, .01, 0));
        Set<BlockPos> goals = leg.y - block.getY() > .01 ? Set.of(block, block.above()) : Set.of(block);
        path = from.distanceToSqr(leg) < 30 * 30 ? VehicleFootpath.find(unit, goals, VehicleFootpath.nearby(unit)) : null;
        if (path == null) {
            // 也允许标准导航处理台阶和梯口，但不能用一条明显钻进车身、建筑或铁丝网的路线。
            Path candidate = nav.createPath(goals, 0);
            boolean shortStep = delta.lengthSqr() < 4 && VehicleClearance.clearStep(unit.level(), unit.getBoundingBox(), delta);
            if (candidate != null && (candidate.getNodeCount() > 1 || shortStep) && !candidate.isDone()
                    && !VehicleFootpath.blockedAhead(unit, candidate, candidate.getNextEntityPos(unit))) path = candidate;
        }
        if (path != null && nav.moveTo(path, 1.14)) routed = to;
        else halt();
    }

    private void halt() {
        unit.stopActiveMovementIntent();
        routed = null;
    }

    private void finish(boolean arrived) {
        if (!current()) return;
        unit.stopActiveMovementIntent();
        if (arrived) {
            // 只有停车后的最终落点（含避开车身的补位）才用于归队，不能记住途中跟车或探头的位置。
            unit.setCommandHomePosition(BlockPos.containing(immediate));
            if (!unit.hasQueuedCommandAfterCurrent() && SquadCombat.currentTarget(unit) == null) {
                unit.setIdleFacingDirection(facing);
                unit.setImmediateVisualRotation(facing, facing, 0);
            }
            unit.markMoveCommandArrived();
        } else if (VehicleFormation.foot(unit)) {
            // 寻路超时就地停下，不让自动归队继续冲向被堵住的车位；上车等中断不改写驻守点。
            unit.setHomePosition(unit.blockPosition());
        }
        unit.removeCustomGoal(this);
        executeNext();
    }

    private static boolean near(Vec3 a, Vec3 b, double radius) {
        return a.subtract(b).horizontalDistanceSqr() < radius * radius && Math.abs(a.y - b.y) < 1;
    }
}

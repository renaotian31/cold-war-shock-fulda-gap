package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.FormMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.goals.TargetAttackGoal;
import ydmsama.hundred_years_war.main.entity.navigation.LadderAwareMoveControl;
import ydmsama.hundred_years_war.main.entity.navigation.navy.NavyDeckNavigator;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFollowConstraint;

/** 在普通导航、编队和点名追击都提交了本步方向后，执行独立的短绕行段。 */
class FootMoveControl extends LadderAwareMoveControl {
    final MarchPace pace = new MarchPace();
    final BuildingTraffic buildings;
    private final BuildingExit exit = new BuildingExit();
    private boolean exiting;
    LivingEntity orderedFireTarget;
    private final BaseCombatEntity unit;
    private net.minecraft.world.entity.ai.goal.Goal order;
    private VehicleFootpath bypass;
    private Object workApproach;
    private LivingEntity flankTarget;
    private long retryAt;
    private long progressDeadline;
    private int lastNode;
    private Vec3 drivingWaypoint;
    private long waypointTime;

    FootMoveControl(BaseCombatEntity unit) {
        super(unit);
        this.unit = unit;
        buildings = new BuildingTraffic(unit);
    }

    boolean isFlanking() { return flankTarget != null; }

    private void resetRoute() {
        bypass = null;
        workApproach = null;
        flankTarget = null;
    }

    boolean detouringTo(Object approach) {
        return workApproach != null && workApproach.equals(approach) && unit.level().getGameTime() <= progressDeadline;
    }

    Vec3 drivingWaypoint() {
        return unit.level().getGameTime() - waypointTime <= 2 ? drivingWaypoint : null;
    }

    @Override public void clearMoveTarget() {
        super.clearMoveTarget();
        drivingWaypoint = null;
    }

    Vec3 barracksStep;

    @Override public void m_8126_() {
        barracksStep = NatoBarracks.next(unit, pace);
        if (barracksStep != null) {
            resetRoute();
            clearMoveTarget();
            unit.setXxa(0);
            unit.setSpeed((float)barracksStep.horizontalDistance());
            return;
        }
        pace.tick(unit);
        if (unit instanceof CommandableGunner gunner && gunner.drivenVehicle() != null) {
            resetRoute();
            if (hasWanted()) {
                drivingWaypoint = new Vec3(getWantedX(), getWantedY(), getWantedZ());
                waypointTime = unit.level().getGameTime();
            } else drivingWaypoint = null;
            super.clearMoveTarget();
            unit.setSpeed(0.0F);
            unit.setZza(0.0F);
            unit.setXxa(0.0F);
            return;
        }
        drivingWaypoint = null;
        var current = unit.getCurrentCommandedGoal();
        var goal = current == null ? null : current.goal;
        // 同一处工地可能反复派发新的集合命令。保留正在走的绕行段，撤单或换工地才丢弃。
        boolean changed = workApproach == null ? goal != order : !detouringTo(WireClearance.approachKey(unit));
        order = goal;
        if (changed || unit.isPassenger() || unit.isArmyRecallFrozen()) {
            resetRoute();
            retryAt = 0;
        }
        if (unit instanceof CommandableGunner foot && !unit.level().isClientSide && trenchStep(foot)) {
            resetRoute();
            clearMoveTarget();
            unit.setSpeed(0);
            unit.setXxa(0);
            unit.setZza(0);
            return;
        }
        if (!unit.isPassenger() && !unit.isArmyRecallFrozen() && unit.onGround()
                && !unit.isInWater() && !unit.onClimbable() && !MarchFollowConstraint.isWaiting(unit)) {
            var deck = NavyDeckNavigator.forSurfaceControl(unit);
            if (deck == null || !deck.active() && !deck.pending()) {
                if (leaveBuilding() || approachMarker()) return;
                steer();
                // 寻路失败或等待重算的几帧内，也不执行原先穿门或跳墙的指令。
                if (hasWanted()) {
                    Vec3 delta = new Vec3(getWantedX(), getWantedY(), getWantedZ()).subtract(unit.position());
                    if (delta.lengthSqr() > 1) delta = delta.normalize();
                    Vec3 step = unit.position().add(delta);
                    if (buildings.enters(step) || WireClearance.blocked(unit, unit.position(), step)) {
                        super.clearMoveTarget();
                        return;
                    }
                }
            }
        }
        super.m_8126_();
    }

    private boolean trenchStep(CommandableGunner foot) {
        if (TrenchWork.assigned(foot)) return TrenchWork.controlling(foot);
        var cover = foot.coverOrder;
        Path path = unit.getNavigation().getPath();
        if (path != null && path.isDone()) path = null;
        boolean moving = path != null || hasWanted();
        boolean recovering = TrenchWork.recovering(foot);
        if (!recovering) {
            if (!moving && order == null && cover == null) return false;
            var feet = unit.blockPosition();
            var state = unit.level().getBlockState(feet);
            // 已在壕底对齐虚影时，不要再把士兵拉回方块中心。
            if (cover != null && (cover.ready || cover.precise)) return false;
            if (state != TrenchPlan.SLAB && !state.is(net.minecraft.world.level.block.Blocks.LADDER)
                    && unit.level().getBlockState(feet.below()) != TrenchPlan.SLAB) {
                if (!unit.onGround() || (unit.level().getGameTime() + unit.getId()) % 5 != 0) return false;
                // 能寻到半砖上方的节点，不代表身体已经跨过壕沿。保留有明确终点的下壕检查。
                if (path != null && path.canReach() && cover == null && order == null
                        && path.getTarget().getY() >= feet.getY()) return false;
            }
        }
        // 只提交临时导航的命令可能在爬到一半时用完旧路径，仍要让该次出壕走完。
        Object intent = cover != null ? cover : order != null ? order : this;
        Vec3 end = cover != null && !cover.ready ? cover.slot.at() : null;
        var enemy = order instanceof TargetAttackGoal ? attackTarget() : null;
        boolean pursuit = enemy != null && (!unit.isTargetWithinAttackRange(enemy) || !unit.canFireAtTarget(enemy));
        if (end == null && (moving || recovering || pursuit || order != null && !(order instanceof TargetAttackGoal))) {
            end = GroundVehicleOperator.commandedDrivePoint(foot, () -> false);
            if (end == null && order instanceof ydmsama.hundred_years_war.main.entity.goals.MarchFormationGoal march) {
                var follow = march.getCommandFollowTarget();
                var points = march.getCommandPositions();
                if (follow != null) end = follow.position();
                else if (!points.isEmpty()) end = Vec3.atBottomCenterOf(points.get(0));
            }
            if (end == null) end = destination(path, null);
        }
        return TrenchWork.recover(foot, intent, end);
    }

    private boolean approachMarker() {
        if (!(unit instanceof CommandableGunner gunner)) return false;
        Vec3 at = CoverOrders.preciseTarget(gunner);
        if (at == null) at = DefenseWork.preciseTarget(gunner);
        if (at == null) return false;
        // 掩体标记和工兵站位的最后一段直路已检查过，避免普通导航在格子边缘提前停下。
        resetRoute();
        clearMoveTarget();
        Vec3 delta = at.subtract(unit.position());
        if (delta.lengthSqr() > 1.6 * 1.6 || buildings.enters(at)) return true;
        unit.setYRot((float)Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90F);
        double speed = unit.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        unit.setSpeed((float)Math.min(.85 * speed, delta.horizontalDistance() * .65));
        return true;
    }

    private boolean leaveBuilding() {
        var site = buildings.current();
        if (site == null || unit.commandHold() || unit.isHolding()) {
            if (exiting) {
                exit.reset();
                exiting = false;
                retryAt = 0;
                if (site == null && !unit.getNavigation().isDone()) unit.getNavigation().recomputePath();
            }
            return false;
        }
        if (!exiting && !hasWanted() && unit.getNavigation().isDone() && order == null) return false;
        exiting = true;
        resetRoute();
        super.clearMoveTarget();
        Vec3 next = exit.next(unit, site);
        if (next == null) return true;
        // 已按真实碰撞验证这一小步，避免通用控制器把薄地板上方的整格当成跳跃目标。
        Vec3 delta = next.subtract(unit.position());
        unit.setYRot((float)Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90F);
        double speed = unit.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        unit.setSpeed((float)Math.min(Math.min(speed, 0.14D), delta.horizontalDistance() * 0.65D));
        return true;
    }

    private LivingEntity attackTarget() {
        if (!(order instanceof TargetAttackGoal attack) || unit.commandHold() || unit.isHolding()
                || !SquadCombat.canFight(unit) || !unit.canUseIndependentNavigation()) return null;
        return attack.getCommandMarkerEntity() instanceof LivingEntity enemy && SquadCombat.eligible(unit, enemy)
                && unit.getHywTarget() == enemy ? enemy : null;
    }

    private Vec3 destination(Path route, LivingEntity enemy) {
        if (enemy != null) return enemy.position();
        if (order instanceof MixedFootGoal mixed) return mixed.waypoint();
        BlockPos point = null;
        if (order instanceof MoveToBlockGoal move) {
            point = move.getCommandMarkerPosition();
            if (point == null) point = move.getRequestedCommandPosition();
        } else if (order instanceof FormMoveGoal move) {
            point = move.getCommandMarkerPosition();
            if (point == null) point = move.getRequestedCommandPosition();
        }
        if (point == null && route != null) point = route.getTarget();
        if (point != null) return Vec3.atBottomCenterOf(point);
        return hasWanted() ? new Vec3(getWantedX(), getWantedY(), getWantedZ()) : null;
    }

    private void steer() {
        Path route = unit.getNavigation().getPath();
        if (route != null && route.isDone()) route = null;
        LivingEntity enemy = attackTarget();
        if (order instanceof TargetAttackGoal && enemy == null) {
            resetRoute();
            return;
        }
        if (route instanceof VehicleFootpath || (workApproach == null && order == null && route == null && !hasWanted())) {
            resetRoute();
            return;
        }
        long now = unit.level().getGameTime();
        if (bypass != null) {
            if ((flankTarget != null && enemy != flankTarget)
                    || (enemy != null && unit.isTargetWithinAttackRange(enemy) && unit.canFireAtTarget(enemy))) {
                resetRoute();
                super.clearMoveTarget();
                return;
            }
            follow(route, now);
            return;
        }
        if (now < retryAt) return;
        retryAt = now + 3;
        boolean blockedShot = enemy != null && unit.isTargetWithinAttackRange(enemy)
                && SquadCombat.obstructsShot(unit, enemy, unit.getEyePosition());
        if (blockedShot) {
            if (CombatRepositionGoal.findPath(unit, enemy, false, true) instanceof VehicleFootpath detour) {
                bypass = detour;
                flankTarget = enemy;
            }
        }
        if (bypass == null) {
            Vec3 end = destination(route, enemy);
            if (end == null || (route == null && !hasWanted() && order == null)) return;
            Vec3 wanted = hasWanted() ? new Vec3(getWantedX(), getWantedY(), getWantedZ())
                    : route != null ? route.getNextEntityPos(unit) : end;
            if (!VehicleFootpath.blockedAhead(unit, route, wanted)) {
                if (blockedShot) retryAt = now + 10;
                return;
            }
            bypass = VehicleFootpath.bypass(unit, route, end);
            if (bypass == null) {
                retryAt = now + 10;
                return;
            }
            workApproach = WireClearance.approachKey(unit);
        }
        lastNode = -1;
        follow(route, now);
    }

    private void follow(Path route, long now) {
        Vec3 feet = unit.position();
        while (!bypass.isDone()) {
            Vec3 next = bypass.getNextEntityPos(unit);
            if (feet.subtract(next).horizontalDistanceSqr() > 0.28D * 0.28D || Math.abs(feet.y - next.y) > 0.75D) break;
            if (!bypass.canAdvanceFrom(unit)) break;
            bypass.advance();
        }
        if (bypass.isDone()) {
            // 即使编队途中刷新过路线，也只推进当前士兵的进度，不改共享的节点。
            if (route != null && flankTarget == null) {
                boolean rejoined = false;
                for (int i = route.getNextNodeIndex(); i < route.getNodeCount(); i++) {
                    if (route.getNodePos(i).equals(bypass.getTarget())) {
                        route.setNextNodeIndex(i + 1);
                        rejoined = true;
                        break;
                    }
                }
                // 稀疏路线可能根本没有这个拐点，不能掉头去找楼另一面的旧节点。
                if (!rejoined) unit.getNavigation().recomputePath();
            }
            resetRoute();
            super.clearMoveTarget();
            return;
        }
        if (lastNode != bypass.getNextNodeIndex()) {
            lastNode = bypass.getNextNodeIndex();
            progressDeadline = now + 24;
        }
        Vec3 next = bypass.getNextEntityPos(unit);
        if (now > progressDeadline || feet.distanceToSqr(next) > 9.0D
                || !bypass.nextSegmentClear(unit)) {
            resetRoute();
            super.clearMoveTarget();
            retryAt = now + 2;
            return;
        }
        double speed = hasWanted() && getSpeedModifier() > 0 ? getSpeedModifier() : 1.08D;
        setWantedPosition(next.x, next.y, next.z, speed);
    }
}

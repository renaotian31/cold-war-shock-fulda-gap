package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallLoadTracker;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** 地面自动驾驶：道路让车辆顺行，绕行线路只在确实受阻时更换。 */
public final class GroundVehicleRoute {
    private static final double MARGIN = 0.18;
    private static final double VEHICLE_GAP = VehicleFormation.SPACING;
    private static final double FORMATION_MANEUVER_GAP = 0.30;
    private static final double LOOK_AHEAD = 9.0;
    private static final double GRID_STEP = 3.0;
    private static final int GRID_RADIUS = 9;
    private static final int GRID_SIZE = GRID_RADIUS * 2 + 1;

    public interface Access {
        GroundVehicleRoute cg$groundRoute();
    }

    private Probe frame;
    private int driverId;
    private long lastTick = Long.MIN_VALUE;
    private Object order;
    private Vec3 destination;
    private boolean arrived;
    private boolean aligningAtDestination;
    private List<Vec3> bypass = List.of();
    private int nextPoint;
    private long retryAt;
    private int blockedTicks;
    private List<Vec3> turnaround = List.of();
    private int nextTurn;
    private boolean chooseApproach;
    private boolean reversing;
    private boolean pivoting;
    private double speedLimit;
    private double standingTurn;

    public void resetFrame() { frame = null; standingTurn = 0; }

    public static boolean arrived(BaseCombatEntity driver, Object order, Vec3 target) {
        VehicleEntity vehicle = GroundVehicleOperator.vehicleOf(driver);
        if (vehicle == null || target == null || driver.commandHold() || SuperbWarfareCompat.beingTowed(vehicle)) return false;
        GroundVehicleRoute route = ((Access) vehicle).cg$groundRoute();
        return route != null && route.arrived && route.driverId == driver.getId() && route.order == order
                && route.lastTick >= vehicle.level().getGameTime() - 1 && route.sameTarget(target);
    }

    public static boolean commandArrived(BaseCombatEntity driver, Goal goal) {
        var current = driver.getCurrentCommandedGoal();
        return current != null && current.goal == goal && GroundVehicleOperator.isGroundMoveOrder(goal)
                && arrived(driver, goal, GroundVehicleOperator.commandedDrivePoint(driver, () -> false));
    }

    public static Vec3 patrolTarget(BaseCombatEntity driver, BlockPos target) {
        if (target != null) target = driver.resolveNavigationTarget(target);
        return target == null ? null : SableEntityRotationCompat.projectCommandPositionToWorld(
                driver.level(), Vec3.atBottomCenterOf(target));
    }

    boolean patrol(VehicleEntity vehicle, BaseCombatEntity driver, Vec3 hint) {
        if (driver.isNoAi() || driver.isArmyRecallFrozen() || driver.commandHold()) return false;
        var patrol = ((GroundVehicleOperator) driver).activeGroundPatrol();
        if (patrol == null || SuperbWarfareCompat.beingTowed(vehicle)) return false;
        drive(vehicle, driver, patrol, patrol.cg$hasArrived() ? null : patrolTarget(driver, patrol.cg$getPatrolTarget()), hint);
        return true;
    }

    private boolean sameTarget(Vec3 target) {
        return destination == null || target == null ? destination == target : destination.distanceToSqr(target) < 0.25;
    }

    void drive(VehicleEntity vehicle, BaseCombatEntity driver, Object order, Vec3 target, Vec3 hint) {
        if (SuperbWarfareCompat.beingTowed(vehicle)) return;
        long now = vehicle.level().getGameTime();
        if (lastTick != now - 1 || driverId != driver.getId() || this.order != order || !sameTarget(target)) {
            clearBypass();
            arrived = aligningAtDestination = reversing = pivoting = false;
            turnaround = List.of();
            nextTurn = 0;
            chooseApproach = true;
        }
        lastTick = now;
        driverId = driver.getId();
        this.order = order;
        destination = target;
        GroundWaypoint waypoint = order instanceof GroundWaypoint leg ? leg : null;
        frame = new Probe(vehicle, waypoint);
        speedLimit = 0;
        if (target == null || arrived) {
            stop(vehicle);
            return;
        }

        Vec3 origin = frame.origin;
        if (chooseApproach) {
            chooseApproach = false;
            Vec3 offset = target.subtract(origin);
            if (frame.forward.dot(offset) < 0) {
                reversing = offset.horizontalDistanceSqr() <= 100;
                if (!reversing) turnaround = planTurn(target);
            }
        }
        boolean exactSlot = waypoint != null && waypoint.exactSlot;
        Vec3 parking = exactSlot ? null : frame.parkingPoint(target, reversing);
        Vec3 end = parking == null ? target : parking;
        double remaining = distance(origin, end);
        double tolerance = exactSlot ? 0.22 : parking == null ? 0.65 : 0.30;
        // 已进指定车位时，直接检查车身转向，不拿最后几厘米的位移方向当成车头朝向。
        if (aligningAtDestination || (remaining <= tolerance && Math.abs(target.y - origin.y) < 1.25
                && (exactSlot || frame.lane(origin, end, remaining, reversing)))) {
            if (order instanceof GroundWaypoint leg && leg.facing != null) {
                aligningAtDestination = true;
                if (!face(vehicle, leg.facing)) return;
            }
            arrived = true;
            stop(vehicle);
            return;
        }
        if (remaining < 0.12) { // 同一水平位置的上下两层不能算到达。
            stop(vehicle);
            return;
        }

        // 掉头的拐点不能用普通绕障的直线捷径跳过，否则会重新对着终点倒车。
        if (nextTurn < turnaround.size()) {
            Vec3 point = turnaround.get(nextTurn);
            if (distance(origin, point) < 1.25 || (nextTurn > 0 && origin.subtract(point)
                    .dot(point.subtract(turnaround.get(nextTurn - 1))) >= 0)) nextTurn++;
            if (nextTurn < turnaround.size()) {
                point = turnaround.get(nextTurn);
                if (blockedTicks < 5 && frame.lane(origin, point, LOOK_AHEAD)) {
                    steer(vehicle, point, false);
                    return;
                }
                turnaround = List.of();
            }
        }
        if (nextPoint < bypass.size() && distance(origin, bypass.get(nextPoint)) < 1.15) nextPoint++;
        if (nextPoint < bypass.size() && blockedTicks < 5 && waypoint != null && waypoint.hasRoadPace()
                && frame.lane(origin, end, LOOK_AHEAD, reversing, waypoint)) {
            // 前车起步或绕开障碍后，后车回到原车道，不继续走已没有必要的绕行路线。
            bypass = List.of();
            nextPoint = 0;
        }
        if (nextPoint < bypass.size() && blockedTicks < 5) {
            Vec3 point = bypass.get(nextPoint);
            if (nextPoint + 1 < bypass.size()) {
                Vec3 following = bypass.get(nextPoint + 1);
                if (distance(origin, point) < 3.5 && frame.lane(origin, following, distance(origin, following))) {
                    point = following;
                    nextPoint++;
                }
            }
            if (frame.lane(origin, point, Math.min(4.0, distance(origin, point)))) {
                steer(vehicle, point, false);
                return;
            }
            // 预探稍远处碰到路障时，先尝试就地换路线，不在两边来回切换方向。
            blockedTicks++;
        }
        if (blockedTicks < 5 && frame.lane(origin, end, LOOK_AHEAD, reversing, waypoint)) {
            steer(vehicle, end, true);
            if (waypoint != null && !pivoting && speedLimit > 0) {
                waypoint.markDirect(now);
            }
            return;
        }
        if (now >= retryAt) {
            retryAt = now + 12 + Math.floorMod(vehicle.getId(), 5);
            bypass = detour(end, hint);
            nextPoint = 0;
            blockedTicks = 0;
            if (!bypass.isEmpty()) {
                steer(vehicle, bypass.get(0), false);
                return;
            }
        }
        stop(vehicle);
    }

    /** 在车头前方起弯，两侧都试；转弯的每一段都要能通过整台车。 */
    private List<Vec3> planTurn(Vec3 target) {
        double radius = Mth.clamp(frame.hull.halfL + 2.0, 4.0, 7.0);
        double side = heading(frame.forward, target.subtract(frame.origin)) < 0 ? -1 : 1;
        for (double r : new double[]{radius, radius * 0.75}) {
            for (double sign : new double[]{side, -side}) {
                Vec3 lateral = frame.forward.yRot((float) (sign * Math.PI / 2));
                Vec3 previous = frame.origin;
                var points = new ArrayList<Vec3>();
                for (int i = 1; i <= 4; i++) {
                    double angle = i * Math.PI / 4;
                    Vec3 point = frame.origin.add(frame.forward.scale(r * Math.sin(angle)))
                            .add(lateral.scale(r * (1 - Math.cos(angle))));
                    if (!frame.lane(previous, point, LOOK_AHEAD)) break;
                    points.add(point);
                    previous = point;
                }
                if (points.size() == 4 && frame.lane(previous, target, LOOK_AHEAD)) return points;
            }
        }
        return List.of();
    }

    /** 停车时按车身而非炮塔的方向转动，转角仍经过车身扫掠检查。 */
    boolean face(VehicleEntity vehicle, float yaw) {
        if (frame == null) {
            frame = new Probe(vehicle, null);
            driverId = vehicle.getNthEntity(0).getId();
        }
        stop(vehicle);
        speedLimit = 0;
        double error = Mth.wrapDegrees(yaw - frame.yaw);
        standingTurn = Mth.clamp(error, -4.0, 4.0);
        return Math.abs(error) < 0.1;
    }

    private void clearBypass() {
        bypass = List.of();
        nextPoint = blockedTicks = 0;
        retryAt = 0;
    }

    private record TurnPoint(int x, int z, Vec3 position, double cost, double priority, TurnPoint previous) {}

    private List<Vec3> detour(Vec3 end, Vec3 hint) {
        // 只在直行受阻时扩大探测范围并搜索多段路线，能拐过建筑的多个墙角。
        frame.collectObstacles(GRID_RADIUS * GRID_STEP + LOOK_AHEAD);
        Vec3 origin = frame.origin;
        var queue = new PriorityQueue<>(Comparator.comparingDouble(TurnPoint::priority));
        var best = new TurnPoint[GRID_SIZE][GRID_SIZE];
        var start = new TurnPoint(0, 0, origin, 0, 0, null);
        best[GRID_RADIUS][GRID_RADIUS] = start;
        queue.add(start);
        int budget = 96;
        while (!queue.isEmpty() && budget > 0) {
            TurnPoint node = queue.remove();
            if (best[node.x + GRID_RADIUS][node.z + GRID_RADIUS] != node) continue;
            budget--;
            if (node != start && (distance(node.position, end) < 1.2
                    || frame.lane(node.position, end, LOOK_AHEAD))) {
                var result = new ArrayList<Vec3>();
                for (; node != start; node = node.previous) result.add(node.position);
                Collections.reverse(result);
                int first = 0;
                for (int i = 1; i < result.size() && distance(origin, result.get(i)) <= LOOK_AHEAD; i++) {
                    if (frame.lane(origin, result.get(i), LOOK_AHEAD)) first = i;
                }
                return List.copyOf(result.subList(first, result.size()));
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                int x = node.x + dx, z = node.z + dz;
                if (Math.abs(x) > GRID_RADIUS || Math.abs(z) > GRID_RADIUS) continue;
                Vec3 point = origin.add(x * GRID_STEP, 0, z * GRID_STEP);
                double cost = node.cost + Math.hypot(dx, dz) * GRID_STEP;
                if (node == start) cost += Math.abs(heading(frame.forward, point.subtract(origin))) * 0.5;
                if (node.previous != null && (dx != node.x - node.previous.x || dz != node.z - node.previous.z)) cost += 0.55;
                TurnPoint prior = best[x + GRID_RADIUS][z + GRID_RADIUS];
                if ((prior != null && prior.cost <= cost) || !frame.lane(node.position, point, 5)) continue;
                var next = new TurnPoint(x, z, point, cost, cost + distance(point, end) * 1.15, node);
                best[x + GRID_RADIUS][z + GRID_RADIUS] = next;
                queue.add(next);
            }
        }
        if (hint != null && distance(origin, hint) >= 2 && distance(origin, hint) <= LOOK_AHEAD
                && frame.lane(origin, hint, LOOK_AHEAD)) return List.of(hint);
        return List.of();
    }

    private void steer(VehicleEntity vehicle, Vec3 point, boolean finalLeg) {
        Vec3 offset = point.subtract(frame.origin);
        double turn = Math.toDegrees(heading(frame.forward, offset));
        boolean track = vehicle.getEngineInfo() instanceof EngineInfo.Track;
        if (reversing && (!finalLeg || Math.abs(turn) < 86.0)) reversing = false;
        if (reversing) turn = Mth.wrapDegrees(turn + 180.0);
        if (Math.abs(turn) > 65.0) {
            // 空间不足以绕圈时，先转正再前进，不把长距离移动变成一路倒车。
            face(vehicle, (float) (frame.yaw - turn));
            return;
        }
        // 只有大角度才原地转向，并用不同的开始/结束阈值避免反复刹车。
        pivoting = track && Math.abs(turn) > (pivoting ? 28.0 : 52.0);
        double steer = reversing && !pivoting ? -turn : turn;
        vehicle.setLeftInputDown(steer > 5.0);
        vehicle.setRightInputDown(steer < -5.0);
        double cruise = Mth.clamp(0.32 - Math.max(0, Math.abs(turn) - 8) * 0.004, 0.09, 0.32);
        speedLimit = pivoting ? 0.06 : finalLeg
                ? Math.min(cruise, Math.max(0.05, offset.horizontalDistance() * 0.20)) : cruise;
        // 绕行时也跟随步兵节奏；仍由车体碰撞检查约束实际位移。
        if (frame.parkingOrder != null)
            speedLimit = frame.parkingOrder.paceLimit(vehicle.level().getGameTime(), speedLimit);
        // 保持油门输入连续；引擎算完再限速，不把动力清零后重新起步。
        vehicle.setForwardInputDown(!pivoting && !reversing);
        vehicle.setBackInputDown(!pivoting && reversing);
    }

    private boolean controls(VehicleEntity vehicle) {
        Entity driver = vehicle.getNthEntity(0);
        return frame != null && driver != null && driver.getId() == driverId;
    }

    /** 引擎已经算出真实转角，在碰撞和推挤逻辑之前把不安全的转角退回。 */
    public void afterTravel(VehicleEntity vehicle) {
        if (!controls(vehicle)) return;
        if (standingTurn != 0) {
            vehicle.setYRot(frame.yaw + (float) standingTurn);
            vehicle.setDeltaRot(0);
        }
        double angle = frame.rotation(vehicle);
        int steps = (int) Math.ceil(Math.abs(Math.toDegrees(angle)) / 5.0);
        for (int step = 1; step <= steps; step++) {
            if (frame.free(frame.hull.pose(frame.origin, angle * step / steps, 0), frame.start)) continue;
            vehicle.setYRot(frame.yaw);
            vehicle.setDeltaRot(0);
            blockedTicks++;
            return;
        }
        vehicle.setDeltaMovement(limitSpeed(vehicle.getDeltaMovement()));
        if (Math.abs(angle) > 0.01 && pivoting) blockedTicks = 0;
    }

    private Vec3 limitSpeed(Vec3 motion) {
        double speed = motion.horizontalDistance();
        return speed <= speedLimit ? motion : scaleHorizontal(motion, speedLimit / speed);
    }

    private static Vec3 scaleHorizontal(Vec3 motion, double scale) {
        return new Vec3(motion.x * scale, motion.y, motion.z * scale);
    }

    /** 临近障碍只截短危险的那段水平移动，保留重力和安全的惯性。 */
    public Vec3 guardMove(VehicleEntity vehicle, Vec3 movement) {
        if (!controls(vehicle)) return movement;
        Vec3 limited = limitSpeed(movement);
        double angle = frame.rotation(vehicle);
        if (!frame.safeMotion(limited, angle)) {
            double low = 0, high = 1;
            for (int i = 0; i < 5; i++) {
                double middle = (low + high) * 0.5;
                if (frame.safeMotion(scaleHorizontal(limited, middle), angle)) low = middle;
                else high = middle;
            }
            limited = scaleHorizontal(limited, low);
            if (limited.horizontalDistance() < 0.025) blockedTicks++;
        } else if (limited.horizontalDistance() > 0.03 && (vehicle.forwardInputDown() || vehicle.backInputDown())) {
            blockedTicks = Math.max(0, blockedTicks - 1);
        }
        if (limited != movement) vehicle.setDeltaMovement(limited);
        return limited;
    }

    private static void stop(VehicleEntity vehicle) {
        vehicle.setForwardInputDown(false);
        vehicle.setBackInputDown(false);
        vehicle.setLeftInputDown(false);
        vehicle.setRightInputDown(false);
        vehicle.setPower(0);
        vehicle.setDeltaRot(0);
        vehicle.setDeltaMovement(0, vehicle.getDeltaMovement().y, 0);
    }

    private static double distance(Vec3 from, Vec3 to) { return Math.hypot(to.x - from.x, to.z - from.z); }

    private static double heading(Vec3 forward, Vec3 offset) {
        return Math.atan2(forward.z * offset.x - forward.x * offset.z, forward.x * offset.x + forward.z * offset.z);
    }

    private static final class Probe {
        final VehicleEntity vehicle;
        final Vec3 origin;
        final Vec3 forward;
        final float yaw;
        final Hull hull;
        final Footprint start;
        final GroundWaypoint parkingOrder;
        List<Footprint> walls;
        List<Traffic> traffic;

        private record Traffic(VehicleEntity vehicle, Footprint footprint) {}

        Probe(VehicleEntity vehicle, GroundWaypoint parkingOrder) {
            this.vehicle = vehicle;
            this.parkingOrder = parkingOrder;
            origin = vehicle.position();
            yaw = vehicle.getYRot();
            var direction = vehicle.getForwardDirection();
            forward = new Vec3(direction.x, 0, direction.z).normalize();
            hull = Hull.of(vehicle, origin, forward);
            start = hull.pose(origin, 0, 0);
        }

        double rotation(VehicleEntity vehicle) { return -Math.toRadians(Mth.wrapDegrees(vehicle.getYRot() - yaw)); }

        private double gapTo(VehicleEntity other) {
            // 停进相邻车位时为转角和停车误差留余量，真实碰撞仍单独检查。
            return parkingOrder != null && parkingOrder.sharesParkingLayout(other) ? FORMATION_MANEUVER_GAP : VEHICLE_GAP;
        }

        boolean lane(Vec3 from, Vec3 to, double limit) {
            return lane(from, to, limit, false);
        }

        boolean lane(Vec3 from, Vec3 to, double limit, boolean reverse) {
            return lane(from, to, limit, reverse, null);
        }

        boolean lane(Vec3 from, Vec3 to, double limit, boolean reverse, GroundWaypoint waypoint) {
            Vec3 delta = to.subtract(from).multiply(1, 0, 1);
            double length = delta.horizontalDistance();
            if (length < 0.001) return true;
            double angle = heading(forward, delta) + (reverse ? Math.PI : 0);
            return sweep(hull.pose(from, angle, MARGIN), delta.scale(Math.min(1, limit / length)), from == origin, waypoint);
        }

        Vec3 parkingPoint(Vec3 target, boolean reverse) {
            Vec3 delta = target.subtract(origin).multiply(1, 0, 1);
            double length = delta.horizontalDistance();
            if (length < 0.001 || length > 16 || Math.abs(target.y - origin.y) >= 1.25) return null;
            if (traffic == null) collectObstacles(19);
            double angle = heading(forward, delta) + (reverse ? Math.PI : 0);
            Footprint approach = hull.pose(origin, angle, MARGIN);
            Footprint end = approach.moved(delta, 1);
            double first = Double.POSITIVE_INFINITY;
            double blocked = Double.POSITIVE_INFINITY;
            for (Traffic entry : traffic) {
                Footprint other = entry.footprint;
                double at = approach.firstHit(other, delta, VEHICLE_GAP);
                first = Math.min(at, first);
                // 只有同一辆车挡在目标附近才视为靠边到达，不能遇到路过的车就提早结束。
                if (end.depth(other, VEHICLE_GAP) > 0) blocked = Math.min(at, blocked);
            }
            if (!Double.isFinite(blocked) || blocked > first + 1.0e-5 || !structureClear(approach, delta, true)) return null;
            return origin.add(delta.scale(Math.max(0, blocked - 0.06 / length)));
        }

        boolean safeMotion(Vec3 movement, double angle) {
            Vec3 flat = movement.multiply(1, 0, 1);
            // 实际位移始终检查每台车，队友也不能省略。
            if (flat.horizontalDistanceSqr() < 1.0e-8) return true;
            var actual = hull.pose(vehicle.position(), angle, 0.04);
            return (parkingOrder == null || !parkingOrder.blocksInfantry(actual, start, flat))
                    && sweep(actual, flat, true, null);
        }

        private boolean sweep(Footprint pose, Vec3 delta, boolean allowExit, GroundWaypoint waypoint) {
            if (!structureClear(pose, delta, allowExit)) return false;
            Vec3 direction = waypoint == null ? Vec3.ZERO : delta.normalize();
            for (Traffic entry : traffic) {
                Footprint other = entry.footprint;
                if (!pose.hitsAlong(other, delta, allowExit, 0)
                        && !pose.hitsAlong(other, delta, allowExit, gapTo(entry.vehicle))) continue;
                if (waypoint == null || !waypoint.canFollowInLane(entry.vehicle, direction)) return false;
            }
            return true;
        }

        private boolean structureClear(Footprint pose, Vec3 delta, boolean allowExit) {
            AABB bounds = pose.bounds().expandTowards(delta);
            if (!loaded(bounds)) return false;
            for (var shape : vehicle.level().getBlockCollisions(vehicle, bounds)) {
                for (AABB block : shape.toAabbs()) {
                    if (block.intersects(bounds) && pose.hitsAlong(Footprint.box(block), delta, allowExit, 0)) return false;
                }
            }
            if (walls == null) collectObstacles(19);
            for (Footprint wall : walls) {
                if (pose.hitsAlong(wall, delta, allowExit, 0)) return false;
            }
            return true;
        }

        boolean free(Footprint pose, Footprint reference) {
            if (parkingOrder != null && parkingOrder.blocksInfantry(pose, reference, Vec3.ZERO)) return false;
            AABB bounds = pose.bounds();
            if (!loaded(bounds)) return false;
            for (var shape : vehicle.level().getBlockCollisions(vehicle, bounds)) {
                for (AABB block : shape.toAabbs()) {
                    if (block.intersects(bounds) && pose.enters(Footprint.box(block), reference, 0)) return false;
                }
            }
            if (walls == null) collectObstacles(19);
            for (Footprint wall : walls) if (pose.enters(wall, reference, 0)) return false;
            for (Traffic entry : traffic) {
                var other = entry.footprint;
                if (pose.enters(other, reference, 0) || pose.enters(other, reference, gapTo(entry.vehicle))) return false;
            }
            return true;
        }

        private boolean loaded(AABB bounds) {
            var level = vehicle.level();
            return level.getWorldBorder().isWithinBounds(bounds) && level.hasChunksAt(
                    BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                    BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ));
        }

        private void collectObstacles(double reach) {
            walls = new ArrayList<>();
            traffic = new ArrayList<>();
            double radius = reach + Math.max(hull.halfW, hull.halfL) + 3;
            var area = vehicle.getBoundingBox().inflate(radius, 5, radius);
            // 按真实墙段绕行，不把空着的城门也算成墙。
            for (var wall : WallLoadTracker.wallsIn(vehicle.level(), area)) {
                for (AABB solid : wall.solidBoxes()) if (solid.intersects(area)) walls.add(Footprint.box(solid));
            }
            for (VehicleEntity other : vehicle.level().getEntitiesOfClass(VehicleEntity.class,
                    area, v -> v != vehicle && !v.isRemoved())) {
                var direction = other.getForwardDirection();
                var shape = Hull.of(other, other.position(), new Vec3(direction.x, 0, direction.z).normalize());
                traffic.add(new Traffic(other, shape.pose(other.position(), 0, 0)));
            }
        }
    }

    /** 从碰撞体求车身的长宽，不把旋转后的外接方框当作车身。 */
    record Hull(Vec3 forward, double side, double length, double bottom, double top, double halfW, double halfL) {
        static Hull of(VehicleEntity vehicle, Vec3 pos, Vec3 forward) {
            var parts = vehicle.getOBBs();
            OBB chassis = null;
            for (OBB part : parts) {
                if (part.part != null && "COLLISION".equals(part.part.name())) {
                    chassis = part;
                    break;
                }
            }
            double minW = Double.POSITIVE_INFINITY, minL = minW, minY = minW;
            double maxW = Double.NEGATIVE_INFINITY, maxL = maxW, maxY = maxW;
            for (OBB part : parts) {
                if (chassis != null ? part != chassis : part.part != OBB.Part.BODY) continue;
                for (var vertex : part.getVertices()) {
                    double x = vertex.x - pos.x, z = vertex.z - pos.z;
                    double w = x * forward.z - z * forward.x, l = x * forward.x + z * forward.z;
                    minW = Math.min(minW, w); maxW = Math.max(maxW, w);
                    minL = Math.min(minL, l); maxL = Math.max(maxL, l);
                    minY = Math.min(minY, vertex.y); maxY = Math.max(maxY, vertex.y);
                }
            }
            if (minW == Double.POSITIVE_INFINITY) {
                AABB box = vehicle.getBoundingBox();
                // 没有独立碰撞体的车型按原版方形车身兜底。
                double half = Math.max(box.getXsize(), box.getZsize()) * 0.5;
                return new Hull(forward, 0, 0, box.minY - pos.y, box.maxY - pos.y, half, half);
            }
            return new Hull(forward, (minW + maxW) * 0.5, (minL + maxL) * 0.5,
                    minY - pos.y, maxY - pos.y, (maxW - minW) * 0.5, (maxL - minL) * 0.5);
        }

        Footprint pose(Vec3 position, double angle, double margin) {
            Vec3 dir = forward.yRot((float) angle);
            return new Footprint(position.x + side * dir.z + length * dir.x, position.z - side * dir.x + length * dir.z,
                    position.y + Math.min(bottom + 0.20, (bottom + top) * 0.5), position.y + top,
                    dir.x, dir.z, halfW + margin, halfL + margin);
        }
    }

    record Footprint(double x, double z, double minY, double maxY, double fx, double fz, double w, double l) {
        static Footprint box(AABB box) {
            return new Footprint((box.minX + box.maxX) * 0.5, (box.minZ + box.maxZ) * 0.5,
                    box.minY, box.maxY, 0, 1, box.getXsize() * 0.5, box.getZsize() * 0.5);
        }

        AABB bounds() {
            double dx = extent(1, 0), dz = extent(0, 1);
            return new AABB(x - dx, minY, z - dz, x + dx, maxY, z + dz);
        }

        double extent(double ax, double az) { return w * Math.abs(ax * fz - az * fx) + l * Math.abs(ax * fx + az * fz); }

        Footprint moved(Vec3 delta, double fraction) {
            return new Footprint(x + delta.x * fraction, z + delta.z * fraction, minY, maxY, fx, fz, w, l);
        }

        double depth(Footprint other, double spacing) {
            if (minY >= other.maxY || maxY <= other.minY) return 0;
            return spacing + Math.min(Math.min(overlap(other, fx, fz), overlap(other, fz, -fx)),
                    Math.min(overlap(other, other.fx, other.fz), overlap(other, other.fz, -other.fx)));
        }

        double overlap(Footprint other, double ax, double az) {
            return extent(ax, az) + other.extent(ax, az) - Math.abs((other.x - x) * ax + (other.z - z) * az);
        }

        boolean hitsAlong(Footprint other, Vec3 delta, boolean allowExit, double spacing) {
            double initial = allowExit ? depth(other, spacing) : 0;
            if (initial > 1.0e-5) {
                // 已经离得太近时可退出；只在缓冲区内允许等距并行，不能贴着实体往里挤。
                double step = Math.min(1, 0.02 / Math.max(1.0e-8, delta.horizontalDistance()));
                double next = moved(delta, step).depth(other, spacing);
                return spacing == 0 ? next >= initial - 1.0e-7 : next > initial + 1.0e-7;
            }
            return Double.isFinite(firstHit(other, delta, spacing));
        }

        double firstHit(Footprint other, Vec3 delta, double spacing) {
            if (minY >= other.maxY || maxY <= other.minY) return Double.POSITIVE_INFINITY;
            double start = 0, end = 1;
            // 四条轴上的重叠时间必须同时成立。检查整段而非离散点，避免漏掉薄墙。
            for (int axis = 0; axis < 4; axis++) {
                double ax = switch (axis) { case 0 -> fx; case 1 -> fz; case 2 -> other.fx; default -> other.fz; };
                double az = switch (axis) { case 0 -> fz; case 1 -> -fx; case 2 -> other.fz; default -> -other.fx; };
                double radius = extent(ax, az) + other.extent(ax, az) + spacing - 1.0e-5;
                double gap = (other.x - x) * ax + (other.z - z) * az;
                double rate = delta.x * ax + delta.z * az;
                if (Math.abs(rate) < 1.0e-8) {
                    if (Math.abs(gap) >= radius) return Double.POSITIVE_INFINITY;
                    continue;
                }
                double a = (gap - radius) / rate, b = (gap + radius) / rate;
                start = Math.max(start, Math.min(a, b));
                end = Math.min(end, Math.max(a, b));
                if (start >= end) return Double.POSITIVE_INFINITY;
            }
            return start;
        }

        boolean enters(Footprint other, Footprint reference, double spacing) {
            return depth(other, spacing) > Math.max(0, reference.depth(other, spacing)) + 1.0e-5;
        }
    }
}

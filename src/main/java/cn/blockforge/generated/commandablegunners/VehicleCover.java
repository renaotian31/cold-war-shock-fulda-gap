package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** 车身用车头方向建立局部坐标，斜着停的车也沿真实车边排位。 */
public final class VehicleCover {
    private static final double SHIFT = .20, TURN = 4, PEEK_INSET = .25;

    private VehicleCover() {}

    private record Box(Vec3 center, Vec3 right, Vec3 forward, AABB local) {
        static Box of(VehicleEntity vehicle) {
            var hull = VehicleClearance.hull(vehicle);
            var body = hull.pose(vehicle.position(), 0, 0);
            return new Box(new Vec3(body.x(), vehicle.getY(), body.z()),
                    new Vec3(body.fz(), 0, -body.fx()), hull.forward(),
                    new AABB(-body.w(), hull.bottom(), -body.l(), body.w(), hull.top(), body.l()));
        }

        Vec3 toLocal(Vec3 world) {
            Vec3 p = world.subtract(center);
            return new Vec3(p.dot(right), p.y, p.dot(forward));
        }

        boolean blocks(Vec3 from, Vec3 to) {
            Vec3 start = toLocal(from);
            return local.contains(start) || local.clip(start, toLocal(to)).isPresent();
        }
    }

    public record Pick(CoverLayout.Aim aim, Vec3 location, VehicleEntity vehicle) {}

    public static Pick pick(Level level, Vec3 from, Vec3 to, Predicate<VehicleEntity> allowed) {
        Pick best = null;
        double nearest = from.distanceToSqr(to);
        for (var vehicle : level.getEntitiesOfClass(VehicleEntity.class, new AABB(from, to).inflate(8),
                v -> v.isAlive() && allowed.test(v))) {
            var box = Box.of(vehicle);
            Vec3 localFrom = box.toLocal(from);
            Optional<Vec3> intersection = box.local.clip(localFrom, box.toLocal(to));
            if (intersection.isEmpty()) continue;
            Vec3 p = intersection.get();
            double distance = localFrom.distanceToSqr(p);
            if (distance >= nearest || !usable(vehicle, box)) continue;
            Direction side = side(box, localFrom, p);
            var aim = new CoverLayout.Aim(vehicle.blockPosition(), side, false, false, vehicle.getUUID());
            best = new Pick(aim, box.center.add(box.right.scale(p.x)).add(box.forward.scale(p.z)).add(0, p.y, 0), vehicle);
            nearest = distance;
        }
        return best;
    }

    private static Direction side(Box box, Vec3 from, Vec3 hit) {
        if (Math.abs(hit.y - box.local.maxY) > 1e-4) {
            if (Math.abs(hit.x - box.local.maxX) < 1e-4) return Direction.EAST;
            if (Math.abs(hit.x - box.local.minX) < 1e-4) return Direction.WEST;
            if (Math.abs(hit.z - box.local.maxZ) < 1e-4) return Direction.SOUTH;
            if (Math.abs(hit.z - box.local.minZ) < 1e-4) return Direction.NORTH;
        }
        // 俯视车顶时取镜头这一侧，让站位落在看得见的一边。
        if (Math.abs(from.x) > Math.abs(from.z)) return from.x >= 0 ? Direction.EAST : Direction.WEST;
        return from.z >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static boolean usable(VehicleEntity vehicle, Box box) {
        if (!vehicle.isAlive() || vehicle.isInWater() || vehicle.getDeltaMovement().horizontalDistanceSqr() > .05 * .05
                || Math.abs(vehicle.getDeltaMovement().y) > .12 || box.forward.lengthSqr() < .9
                || box.local.getYsize() < CoverLayout.MIN_COVER) return false;
        if (vehicle.onGround()) return true;
        Vec3 bottom = box.center.add(0, box.local.minY, 0);
        double ground = CoverLayout.ground(vehicle.level(), bottom, .65, .2);
        return Double.isFinite(ground);
    }

    public record Face(VehicleEntity vehicle, Direction side, Vec3 edge, Vec3 normal, Vec3 tangent,
                       double halfSpan, double depth, double bottom, double top) {}

    static CoverLayout.Line line(ServerLevel level, CoverLayout.Aim aim, CoverConfig.Settings cfg) {
        return level.getEntity(aim.vehicle()) instanceof VehicleEntity vehicle ? line(vehicle, aim.face(), cfg) : null;
    }

    public static CoverLayout.Line line(VehicleEntity vehicle, Direction direction, CoverConfig.Settings cfg) {
        if (!direction.getAxis().isHorizontal()) return null;
        Box box = Box.of(vehicle);
        if (!usable(vehicle, box)) return null;
        return line(vehicle, direction, cfg, box);
    }

    // 仅供已核实的阵亡补位使用。玩家仍然只能在停车时创建新的掩体指令。
    static CoverLayout.Line rearLine(VehicleEntity vehicle, CoverConfig.Settings cfg) {
        return line(vehicle, Direction.NORTH, cfg, Box.of(vehicle));
    }

    private static CoverLayout.Line line(VehicleEntity vehicle, Direction direction, CoverConfig.Settings cfg, Box box) {
        boolean eastWest = direction.getAxis() == Direction.Axis.X;
        Vec3 normal = eastWest ? box.right.scale(direction.getStepX()) : box.forward.scale(direction.getStepZ());
        double span = eastWest ? box.local.maxZ : box.local.maxX;
        double across = eastWest ? box.local.maxX : box.local.maxZ;
        Vec3 edge = box.center.add(normal.scale(across));
        double bottom = box.center.y + box.local.minY, top = box.center.y + box.local.maxY;
        var f = new Face(vehicle, direction, edge, normal, new Vec3(normal.z, 0, -normal.x), span, across * 2, bottom, top);
        double half = Math.min(span, cfg.length() * .5);
        return new CoverLayout.Line(vehicle.blockPosition(), eastWest, 1, -half, half, List.of(), f);
    }

    private static byte stance(double height, CoverConfig.Settings cfg) {
        if (height < Math.min(UnitStance.CROUCH_EYE - .4, cfg.low())) return UnitStance.CRAWL;
        return height <= cfg.low() ? UnitStance.CROUCH : UnitStance.STAND;
    }

    private static CoverLayout.Slot slot(Level level, Face face, CoverConfig.Settings cfg, double along) {
        Vec3 sample = face.edge.add(face.tangent.scale(along)).add(face.normal.scale(cfg.first()));
        double floor = CoverLayout.ground(level, new Vec3(sample.x, face.bottom, sample.z), 1.05, .8);
        double height = face.top - floor;
        byte posture = stance(height, cfg);
        float yaw = CoverLayout.yaw(face.normal.scale(height >= 2 ? 1 : -1));
        if (posture == UnitStance.CRAWL) {
            // 卧姿更长：用与实兵占位一致的盒子给手脚让出空间。
            var body = CoverLayout.proneBox(Vec3.ZERO, yaw);
            double depth = (body.getXsize() * Math.abs(face.normal.x) + body.getZsize() * Math.abs(face.normal.z)) * .5;
            sample = sample.add(face.normal.scale(Math.max(0, depth + .25 - cfg.first())));
            floor = CoverLayout.ground(level, new Vec3(sample.x, face.bottom, sample.z), 1.05, .8);
            height = face.top - floor;
        } else {
            double depth = .34 * (Math.abs(face.normal.x) + Math.abs(face.normal.z));
            sample = sample.add(face.normal.scale(Math.max(0, depth + .25 - cfg.first())));
            floor = CoverLayout.ground(level, new Vec3(sample.x, face.bottom, sample.z), 1.05, .8);
            height = face.top - floor;
        }
        boolean valid = Double.isFinite(floor) && height >= CoverLayout.MIN_COVER && stance(height, cfg) == posture
                && face.bottom - floor <= (posture == UnitStance.CRAWL ? .48 : .85);
        var feet = new Vec3(sample.x, Double.isFinite(floor) ? floor : face.bottom, sample.z);
        if (valid && posture == UnitStance.CRAWL) valid = proneRoom(level, face, feet, yaw);
        return new CoverLayout.Slot(feet, along, 0, valid, height, posture, yaw);
    }

    private static boolean proneRoom(Level level, Face face, Vec3 feet, float yaw) {
        if (level.getBlockCollisions(null, CoverLayout.proneBox(feet, yaw)).iterator().hasNext()) return false;
        for (double offset : new double[]{-.7, .7}) {
            if (!Double.isFinite(CoverLayout.ground(level, feet.add(face.normal.scale(offset)), .25, .06))) return false;
        }
        return true;
    }

    private static CoverLayout.Slot peekSlot(Level level, CoverLayout.Line line, CoverConfig.Settings cfg, int side) {
        var face = line.vehicleFace();
        double end = face.halfSpan - PEEK_INSET;
        // 用真实车角，不用配置截短排位后的假边缘。
        if (end < .10 || end > line.to()) return null;
        float yaw = CoverLayout.yaw(face.normal.scale(-1));
        // 朝向车身时，沿车边切线的正方向是士兵的右手侧。
        byte high = side > 0 ? CoverLean.RIGHT : CoverLean.LEFT;
        byte low = side > 0 ? CoverLean.CROUCH_RIGHT : CoverLean.CROUCH_LEFT;
        Vec3 lean = CoverLean.offset(yaw, high);
        // 斜停时，世界轴对齐的探头占位框会向车身多伸一点。
        double padding = .84 * (Math.abs(lean.x * face.normal.x) + Math.abs(lean.z * face.normal.z));
        double depth = Math.max(cfg.first(), .34 * (Math.abs(face.normal.x) + Math.abs(face.normal.z)) + padding + .25);
        double along = side * end;
        Vec3 sample = face.edge.add(face.tangent.scale(along)).add(face.normal.scale(depth));
        double floor = CoverLayout.ground(level, new Vec3(sample.x, face.bottom, sample.z), 1.05, .8);
        if (!Double.isFinite(floor) || face.bottom - floor > .85) return null;
        double height = face.top - floor;
        byte posture = height >= lean.y + .03 ? high : low;
        if (height < CoverLean.offset(yaw, posture).y + .03) return null;
        return new CoverLayout.Slot(new Vec3(sample.x, floor, sample.z), along, 0, true, height, posture, yaw);
    }

    static CoverLayout.Slot reliefSlot(Level level, CoverLayout.Line line, CoverConfig.Settings cfg, int side) {
        var slot = peekSlot(level, line, cfg, side);
        return slot != null && opening(level, line.vehicleFace(), slot) == CoverLayout.MarkerState.VALID ? slot : null;
    }

    private static CoverLayout.MarkerState opening(Level level, Face face, CoverLayout.Slot slot) {
        Vec3 feet = slot.at(), head = feet.add(CoverLean.offset(slot.yaw(), slot.stance()));
        int side = slot.along() > 0 ? 1 : -1;
        double feetAlong = side * feet.subtract(face.edge).dot(face.tangent);
        double headAlong = side * head.subtract(face.edge).dot(face.tangent);
        if (feetAlong > face.halfSpan - .05 || headAlong < face.halfSpan + .05
                || head.y > face.top - .02 || head.y < face.bottom + .04) return CoverLayout.MarkerState.OPENING_BLOCKED;
        double depth = head.subtract(face.edge).dot(face.normal);
        Vec3 end = head.subtract(face.normal.scale(depth + face.depth + .35));
        if (!level.hasChunkAt(BlockPos.containing(head)) || !level.hasChunkAt(BlockPos.containing(end)))
            return CoverLayout.MarkerState.UNLOADED;
        Vec3 shoulder = new Vec3(feet.x, head.y, feet.z);
        if (level.getBlockCollisions(null, new AABB(shoulder, head).inflate(.22, .24, .22)).iterator().hasNext()
                || !CoverLayout.clear(level, face.vehicle, head, end)) return CoverLayout.MarkerState.OPENING_BLOCKED;
        for (var other : level.getEntitiesOfClass(VehicleEntity.class, new AABB(head, end).inflate(8),
                v -> v != face.vehicle && v.isAlive())) {
            if (Box.of(other).blocks(head, end)) return CoverLayout.MarkerState.OPENING_BLOCKED;
        }
        return CoverLayout.MarkerState.VALID;
    }

    private static List<CoverLayout.Slot> slots(Level level, CoverLayout.Line line, CoverConfig.Settings cfg) {
        int count = Math.max(1, Mth.floor((line.to() - line.from() + 1e-4) / cfg.spacing()));
        var result = new ArrayList<CoverLayout.Slot>(count);
        for (int i = 0; i < count; i++) result.add(slot(level, line.vehicleFace(), cfg, (i - (count - 1) * .5) * cfg.spacing()));
        return result;
    }

    private record Candidate(int lane, CoverLayout.Slot slot) {}

    static CoverLayout.Plan plan(Level level, CoverLayout.Line line, Vec3 cursor, List<CommandableGunner> units,
                                 CoverConfig.Settings cfg, Predicate<AABB> reserved) {
        var squad = new HashSet<Entity>(units);
        var remaining = new ArrayList<>(units);
        var valid = new ArrayList<CoverLayout.Placement>();
        var blocked = new ArrayList<CoverLayout.Slot>();
        var used = new ArrayList<AABB>();
        var regular = slots(level, line, cfg);
        var candidates = new ArrayList<Candidate>(regular.size() + 2);
        for (int i = 0; i < regular.size(); i++) candidates.add(new Candidate(i, regular.get(i)));
        for (int side : new int[]{-1, 1}) {
            var peek = peekSlot(level, line, cfg, side);
            if (peek != null && opening(level, line.vehicleFace(), peek) == CoverLayout.MarkerState.VALID)
                candidates.add(new Candidate(side < 0 ? 0 : regular.size() - 1, peek));
        }
        // 同一排位只占一次；车角站不下或走不过去，才试该排位的普通姿势。
        candidates.sort(Comparator.comparing((Candidate c) -> !c.slot.leaning())
                .thenComparingDouble(c -> c.slot.at().subtract(cursor).horizontalDistanceSqr()));
        var filled = new boolean[regular.size()];
        for (var candidate : candidates) {
            if (remaining.isEmpty()) break;
            if (filled[candidate.lane]) continue;
            var slot = candidate.slot;
            for (var it = remaining.iterator(); it.hasNext();) {
                var unit = it.next();
                var box = CoverLayout.footprint(unit, slot);
                if (used.stream().anyMatch(box::intersects) || !CoverLayout.fits(level, slot, unit, cfg, squad, reserved)) continue;
                var route = route(level, unit, line, slot, cfg.range());
                if (route == null) continue;
                valid.add(new CoverLayout.Placement(line, slot, unit, route));
                used.add(box);
                it.remove();
                filled[candidate.lane] = true;
                break;
            }
            if (!filled[candidate.lane] && !slot.leaning()) blocked.add(slot);
        }
        for (int i = 0; i < Math.min(blocked.size(), remaining.size()); i++) {
            var slot = blocked.get(i);
            if (used.stream().noneMatch(CoverLayout.footprint(remaining.get(i), slot)::intersects))
                valid.add(new CoverLayout.Placement(line, slot, remaining.get(i), null));
        }
        return new CoverLayout.Plan(line, List.copyOf(valid));
    }

    static CoverLayout.Route route(Level level, CommandableGunner unit, CoverLayout.Line line, CoverLayout.Slot slot, double range) {
        var ordinary = CoverLayout.route(level, unit, slot, range);
        var hull = VehicleClearance.footprint(line.vehicleFace().vehicle());
        if (ordinary != null && routeClear(unit, hull, ordinary.points())) return ordinary;
        // 原版寻路只看方块。车挡住原路线时，用已有的避车寻路寻找能接上蓝标的格心。
        var at = slot.at();
        var origin = BlockPos.containing(at);
        var exits = new LinkedHashSet<BlockPos>();
        var boxes = VehicleFootpath.nearby(unit);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var candidate = origin.offset(x, 0, z);
            var center = Vec3.atBottomCenterOf(candidate);
            double y = CoverLayout.ground(level, center, .57, .57);
            if (!Double.isFinite(y)) continue;
            var feet = new Vec3(center.x, y, center.z);
            if (VehicleFootpath.outside(boxes, feet) && CoverLayout.straight(level, unit, feet, at, 1.15)
                    && VehicleClearance.clearStep(level, unit.getBoundingBox().move(feet.subtract(unit.position())), at.subtract(feet))) {
                exits.add(BlockPos.containing(feet.add(0, .001, 0)));
            }
        }
        var path = VehicleFootpath.find(unit, exits, boxes);
        if (path == null) return null;
        var points = new ArrayList<Vec3>();
        points.add(unit.position());
        for (int i = 1; i < path.getNodeCount(); i++) points.add(path.getEntityPosAtNode(unit, i));
        if (!CoverLayout.straight(level, unit, points.get(points.size() - 1), at, 1.15)) return null;
        points.add(at);
        return routeClear(unit, hull, points) ? new CoverLayout.Route(path, List.copyOf(points)) : null;
    }

    private static boolean routeClear(CommandableGunner unit, GroundVehicleRoute.Footprint hull, List<Vec3> points) {
        var body = unit.getDimensions(net.minecraft.world.entity.Pose.STANDING);
        for (int i = 1; i < points.size(); i++) {
            Vec3 before = points.get(i - 1), after = points.get(i);
            var step = GroundVehicleRoute.Footprint.box(body.makeBoundingBox(before));
            if (step.hitsAlong(hull, after.subtract(before), i == 1, .12)) return false;
        }
        return true;
    }

    static CoverLayout.Slot requested(Level level, CoverLayout.Line line, CoverConfig.Settings cfg, Vec3 feet, byte stance, float yaw) {
        if (!Double.isFinite(feet.x) || !Double.isFinite(feet.y) || !Double.isFinite(feet.z) || !Float.isFinite(yaw)) return null;
        if (CoverLean.sign(stance) != 0) {
            var slot = peekSlot(level, line, cfg, -CoverLean.sign(stance));
            return slot != null && matches(slot, feet, stance, yaw) ? slot : null;
        }
        for (var slot : slots(level, line, cfg)) {
            if (matches(slot, feet, stance, yaw)) return slot;
        }
        return null;
    }

    private static boolean matches(CoverLayout.Slot slot, Vec3 feet, byte stance, float yaw) {
        return slot.terrain() && slot.stance() == stance && Math.abs(slot.at().y - feet.y) < .02
                && slot.at().subtract(feet).horizontalDistanceSqr() <= SHIFT * SHIFT
                && Math.abs(Mth.wrapDegrees(slot.yaw() - yaw)) <= TURN;
    }

    static CoverLayout.MarkerState check(Level level, Face original, CoverLayout.Slot slot, CoverConfig.Settings cfg) {
        var current = line(original.vehicle, original.side, cfg);
        if (current == null) return CoverLayout.MarkerState.VEHICLE_MOVED;
        var face = current.vehicleFace();
        if (!level.hasChunkAt(BlockPos.containing(slot.at()))) return CoverLayout.MarkerState.UNLOADED;
        double ground = CoverLayout.ground(level, slot.at(), .12, .12);
        if (!Double.isFinite(ground) || Math.abs(ground - slot.at().y) >= .02) return CoverLayout.MarkerState.GROUND_LOST;
        var now = slot.leaning() ? peekSlot(level, current, cfg, -CoverLean.sign(slot.stance()))
                : slot(level, face, cfg, slot.along());
        if (now == null || !matches(now, slot.at(), slot.stance(), slot.yaw())) return CoverLayout.MarkerState.VEHICLE_MOVED;
        if (slot.leaning()) return opening(level, face, slot);
        if (slot.prone() && !proneRoom(level, face, slot.at(), slot.yaw())) return CoverLayout.MarkerState.PRONE_BLOCKED;
        return CoverLayout.MarkerState.VALID;
    }

    static boolean blocksFace(CommandableGunner unit, Vec3 from, Vec3 to) {
        var order = unit.coverOrder;
        if (order == null || !order.ready || order.line.vehicleFace() == null) return false;
        var vehicle = order.line.vehicleFace().vehicle;
        return vehicle.isAlive() && Box.of(vehicle).blocks(from, to);
    }
}

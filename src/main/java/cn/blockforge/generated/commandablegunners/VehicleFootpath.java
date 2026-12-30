package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 单兵绕过车辆或指挥所墙面后，继续原来的远程路线或编队命令。 */
final class VehicleFootpath extends Path {
    private static final int SEARCH_RADIUS = 40;
    private static final int REJOIN_RADIUS = 30;
    private static final double LOOK_AHEAD = 5.0D;

    static List<AABB> nearby(BaseCombatEntity unit) {
        return obstacles(unit, unit.getBoundingBox().inflate(SEARCH_RADIUS, 14, SEARCH_RADIUS));
    }

    /** 检查实际要走的折线，不把弯道另一边的车误当成眼前的路障。 */
    static boolean blockedAhead(BaseCombatEntity unit, Path route, Vec3 wanted) {
        Vec3 from = unit.position();
        List<AABB> boxes = obstacles(unit, unit.getBoundingBox().inflate(LOOK_AHEAD + 1, 3, LOOK_AHEAD + 1));
        if (!clear(boxes, from, wanted) || blockedSegmentAhead(unit, from, wanted)) return true;
        if (route == null) return false;
        for (int i = route.getNextNodeIndex(); i < route.getNodeCount(); i++) {
            Vec3 next = route.getEntityPosAtNode(unit, i);
            if (!clear(boxes, from, next) || blockedSegmentAhead(unit, from, next)) return true;
            if (next.distanceToSqr(unit.position()) >= LOOK_AHEAD * LOOK_AHEAD) break;
            from = NatoFootClearance.feetOnSurface(unit, next);
        }
        return false;
    }

    private static boolean blockedSegmentAhead(BaseCombatEntity unit, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double distance = delta.length();
        if (distance > LOOK_AHEAD) to = from.add(delta.scale(LOOK_AHEAD / distance));
        Vec3 feet = NatoFootClearance.feetOnSurface(unit, to);
        return NatoFootClearance.blocked(unit, from, feet) || WireClearance.blocked(unit, from, feet);
    }

    /** 在被挡路段之后挑选几个可重新接入的节点，避免把整条长途路线换成短途路线。 */
    static VehicleFootpath bypass(BaseCombatEntity unit, Path route, Vec3 destination) {
        List<AABB> boxes = nearby(unit);
        Set<BlockPos> exits = new LinkedHashSet<>();
        Vec3 origin = unit.position();
        Vec3 previous = origin;
        // 目标在附近时优先真正到达目标，避免刚绕开第一面墙就转回去撞第二面。
        Vec3 goal = NatoFootClearance.feetOnSurface(unit, destination);
        if (goal.distanceToSqr(origin) <= REJOIN_RADIUS * REJOIN_RADIUS && outside(boxes, goal)
                && !clearSegment(unit, boxes, origin, goal)) {
            VehicleFootpath exact = find(unit, Set.of(BlockPos.containing(goal)), boxes);
            if (exact != null) return exact;
        }
        boolean crossed = false;
        if (route != null) {
            for (int i = route.getNextNodeIndex(); i < route.getNodeCount(); i++) {
                Vec3 next = route.getEntityPosAtNode(unit, i);
                if (next.distanceToSqr(origin) > REJOIN_RADIUS * REJOIN_RADIUS) break;
                next = NatoFootClearance.feetOnSurface(unit, next);
                if (!clearSegment(unit, boxes, previous, next)) crossed = true;
                if (crossed && outside(boxes, next) && !NatoFootClearance.blocked(unit, next, next)
                        && !WireClearance.blocked(unit, next, next)) {
                    exits.add(route.getNodePos(i));
                    if (exits.size() == 4) break;
                }
                previous = next;
            }
        }
        VehicleFootpath rejoin = find(unit, exits, boxes);
        if (rejoin != null) return rejoin;
        // 直移、稀疏路线、或原路线只算到墙前时，找路障另一侧可站立的格子。
        exits.clear();
        Vec3 delta = destination.subtract(origin);
        double distance = delta.horizontalDistance();
        if (distance < 0.1D) return null;
        for (double d = Math.min(distance, REJOIN_RADIUS); d > 0; d -= 1.0D) {
            Vec3 sample = NatoFootClearance.feetOnSurface(unit, origin.add(delta.scale(d / distance)));
            if (clearSegment(unit, boxes, origin, sample) || !outside(boxes, sample)
                    || NatoFootClearance.blocked(unit, sample, sample)) continue;
            BlockPos base = BlockPos.containing(sample);
            for (int h : new int[] {0, -1, 1}) {
                BlockPos pos = base.offset(0, h, 0);
                Vec3 feet = NatoFootClearance.feetOnSurface(unit, Vec3.atBottomCenterOf(pos));
                if (outside(boxes, feet) && !NatoFootClearance.blocked(unit, feet, feet)) exits.add(pos);
            }
        }
        VehicleFootpath forward = find(unit, exits, boxes);
        if (forward != null) return forward;
        // 连排建筑可能把直线上的候选点全部占满。先去前方外角，下一段再接回命令。
        exits.clear();
        for (AABB box : boxes) {
            if (box.contains(goal) || !SquadCombat.intersectsLine(box, origin, goal)) continue;
            for (double x : new double[]{box.minX - 0.5, box.maxX + 0.5}) {
                for (double z : new double[]{box.minZ - 0.5, box.maxZ + 0.5}) {
                    BlockPos corner = BlockPos.containing(x, origin.y, z);
                    Vec3 point = Vec3.atBottomCenterOf(corner);
                    if (point.distanceToSqr(origin) > REJOIN_RADIUS * REJOIN_RADIUS || !outside(boxes, point)
                            || point.distanceToSqr(goal) >= origin.distanceToSqr(goal)) continue;
                    for (int dy = -1; dy <= 1; dy++) exits.add(corner.offset(0, dy, 0));
                }
            }
        }
        return find(unit, exits, boxes);
    }

    private static boolean clearSegment(BaseCombatEntity unit, List<AABB> obstacles, Vec3 from, Vec3 to) {
        return clear(obstacles, from, to) && !NatoFootClearance.blocked(unit, from, to)
                && !WireClearance.blocked(unit, from, to);
    }

    static boolean outside(List<AABB> boxes, Vec3 point) {
        for (AABB box : boxes) if (box.contains(point)) return false;
        return true;
    }

    private VehicleFootpath(Path source) {
        super(copyNodes(source), source.getTarget(), true);
    }

    @Override public Vec3 getEntityPosAtNode(Entity unit, int index) {
        return NatoFootClearance.feetOnSurface(unit, super.getEntityPosAtNode(unit, index));
    }

    private static List<Node> copyNodes(Path source) {
        List<Node> nodes = new ArrayList<>(source.getNodeCount());
        for (int i = 0; i < source.getNodeCount(); i++) nodes.add(source.getNode(i));
        return nodes;
    }

    static List<AABB> obstacles(BaseCombatEntity unit, AABB searchArea) {
        List<AABB> boxes = vehicles(unit, searchArea);
        BuildingTraffic.collect(unit, searchArea, boxes);
        return boxes;
    }

    static List<AABB> vehicles(BaseCombatEntity unit, AABB searchArea) {
        List<AABB> boxes = new ArrayList<>();
        double margin = unit.getBbWidth() * 0.5D + 0.35D;
        for (VehicleEntity vehicle : unit.level().getEntitiesOfClass(VehicleEntity.class, searchArea.inflate(6.0D),
                v -> v.isAlive() && v != unit.getVehicle())) {
            AABB hull = SuperbWarfareCompat.hull(vehicle);
            if (!hull.intersects(searchArea)) continue;
            // 把车体按士兵半身宽及余量扩张，路线检查就不会让肩膀擦着车角走。
            boxes.add(new AABB(hull.minX - margin, hull.minY - unit.getBbHeight(), hull.minZ - margin,
                    hull.maxX + margin, hull.maxY + 0.1D, hull.maxZ + margin));
        }
        return boxes;
    }

    static boolean clear(List<AABB> obstacles, Vec3 from, Vec3 to) {
        for (AABB box : obstacles) {
            if (box.contains(from)) {
                // 车已贴到身上时允许往外脱离，不允许向车体更深处走。
                double edge = depth(box, from) + 1.0E-5D;
                boolean outward = (from.x - box.minX <= edge && to.x < from.x)
                        || (box.maxX - from.x <= edge && to.x > from.x)
                        || (from.z - box.minZ <= edge && to.z < from.z)
                        || (box.maxZ - from.z <= edge && to.z > from.z);
                if (!outward && to.y >= box.minY && to.y < box.maxY) return false;
            } else if (SquadCombat.intersectsLine(box, from, to)) return false;
        }
        return true;
    }

    private static double depth(AABB box, Vec3 point) {
        return Math.min(Math.min(point.x - box.minX, box.maxX - point.x),
                Math.min(point.z - box.minZ, box.maxZ - point.z));
    }

    static VehicleFootpath find(BaseCombatEntity unit, Set<BlockPos> destinations, List<AABB> obstacles) {
        if (destinations.isEmpty()) return null;
        boolean construction = WireClearance.active(unit);
        if (construction) {
            // 原路线的临时终点可能就在网格内，不能把它当成绕行后的落脚点。
            var safe = new LinkedHashSet<BlockPos>();
            for (var pos : destinations) {
                Vec3 at = NatoFootClearance.feetOnSurface(unit, Vec3.atBottomCenterOf(pos));
                if (!WireClearance.blocked(unit, at, at)) safe.add(pos);
            }
            if (safe.isEmpty()) return null;
            destinations = safe;
        }
        BlockPos origin = unit.blockPosition();
        var region = new PathNavigationRegion(unit.level(), origin.offset(-SEARCH_RADIUS, -12, -SEARCH_RADIUS),
                origin.offset(SEARCH_RADIUS, 12, SEARCH_RADIUS));
        WalkNodeEvaluator evaluator = new WalkNodeEvaluator() {
            @Override public int getNeighbors(Node[] neighbors, Node node) {
                int count = super.getNeighbors(neighbors, node);
                // 贴着车生成时，脚下格中心可能在车里，起步用士兵真实坐标。
                Vec3 from = node.asBlockPos().equals(origin) ? unit.position() : feet(node);
                int accepted = 0;
                for (int i = 0; i < count; i++) {
                    Node neighbor = neighbors[i];
                    if (Math.abs(neighbor.x - origin.getX()) < SEARCH_RADIUS - 1
                            && Math.abs(neighbor.z - origin.getZ()) < SEARCH_RADIUS - 1
                            && unit.level().hasChunkAt(neighbor.asBlockPos()) && clearSegment(unit, obstacles, from, feet(neighbor))) {
                        neighbors[accepted++] = neighbor;
                    }
                }
                return accepted;
            }

            @Override protected double getFloorLevel(BlockPos pos) {
                double ground = super.getFloorLevel(pos);
                Vec3 center = Vec3.atBottomCenterOf(pos);
                return Math.max(ground, NatoFootClearance.feetOnSurface(unit, center).y);
            }

            private Vec3 feet(Node node) {
                double offset = (int) (unit.getBbWidth() + 1.0F) * 0.5D;
                return new Vec3(node.x + offset, getFloorLevel(node.asBlockPos()), node.z + offset);
            }
        };
        evaluator.setCanPassDoors(unit.getNavigation().getNodeEvaluator().canPassDoors());
        evaluator.setCanOpenDoors(unit.getNavigation().getNodeEvaluator().canOpenDoors());
        evaluator.setCanFloat(unit.getNavigation().getNodeEvaluator().canFloat());
        // 绕过长边再折回，累计路程会大于起点到目标的直线距离。
        // 从 64 格网的中段出发，搜索两端时可能先耗尽普通的 1600 个节点；不扩大地图加载范围。
        int maxTravel = construction ? BarbedWireLine.LIMIT + 16 : 58;
        Path route = new PathFinder(evaluator, construction ? 2304 : 1600)
                .findPath(region, unit, destinations, maxTravel, 0, 1.0F);
        if (route == null || !route.canReach() || route.getNodeCount() < 2) return null;
        VehicleFootpath detour = new VehicleFootpath(route);
        // 第一个点往往就在脚下所在格的中心，贴车时直接走向安全的下一点。
        Vec3 originFeet = unit.position();
        if (!clearSegment(unit, obstacles, originFeet, detour.getEntityPosAtNode(unit, 0))) {
            if (!clearSegment(unit, obstacles, originFeet, detour.getEntityPosAtNode(unit, 1))) return null;
            detour.setNextNodeIndex(1);
        }
        return detour;
    }

    boolean canAdvanceFrom(BaseCombatEntity unit) {
        int next = getNextNodeIndex() + 1;
        if (next >= getNodeCount()) return true;
        Vec3 target = getEntityPosAtNode(unit, next);
        if (unit.getMoveControl() instanceof FootMoveControl control && control.buildings.enters(target)) return false;
        return !NatoFootClearance.blocked(unit, unit.position(), target)
                && !WireClearance.blocked(unit, unit.position(), target);
    }

    boolean nextSegmentClear(BaseCombatEntity unit) {
        if (isDone()) return true;
        Vec3 from = unit.position();
        Vec3 to = getNextEntityPos(unit);
        return clearSegment(unit, obstacles(unit, new AABB(from, to).inflate(1.0D, unit.getBbHeight(), 1.0D)), from, to);
    }
}

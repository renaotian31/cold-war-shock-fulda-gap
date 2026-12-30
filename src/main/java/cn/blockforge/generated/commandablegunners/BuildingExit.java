package cn.blockforge.generated.commandablegunners;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 已在楼里时只找可到达的室外落脚点，而不是朝最终目标顶墙。 */
final class BuildingExit {
    private record Step(Vec3 feet, Step previous) {}
    private static final double EPS = 1.0E-5;
    private static final int[][] DIRECTIONS = {{0,-1},{0,1},{-1,0},{1,0}};
    private final ArrayDeque<Vec3> path = new ArrayDeque<>();
    private AABB site;
    private long deadline;
    private long retryAt;

    void reset() {
        site = null;
        path.clear();
        retryAt = 0;
    }

    Vec3 next(BaseCombatEntity unit, AABB inside) {
        long now = unit.level().getGameTime();
        if (!inside.equals(site)) {
            reset();
            site = inside;
        }
        Vec3 from = unit.position();
        while (!path.isEmpty() && from.subtract(path.peek()).horizontalDistanceSqr() < 0.10 * 0.10) {
            path.remove();
            deadline = now + 24;
        }
        if (path.isEmpty() && now >= retryAt) {
            search(unit, from);
            deadline = now + 24;
            // 卷帘门关着或门外被堵，稍后再查，不向墙上跳也不穿墙传送。
            retryAt = now + 12 + (unit.getId() & 7);
        }
        Vec3 target = path.peek();
        if (target == null) return null;
        if (now > deadline || from.distanceToSqr(target) > 2.25 || !passable(unit, from, target)
                || !VehicleFootpath.clear(VehicleFootpath.vehicles(unit, unit.getBoundingBox().inflate(1)), from, target)) {
            path.clear();
            return null;
        }
        return target;
    }

    private void search(BaseCombatEntity unit, Vec3 origin) {
        List<AABB> barriers = new ArrayList<>();
        BuildingTraffic.collect(unit, site.inflate(1), barriers);
        barriers.remove(site);
        barriers.addAll(VehicleFootpath.vehicles(unit, site.inflate(1)));
        if (!search(unit, origin, barriers, 2)) {
            // 个别侧门的净空中心恰好落在四分之一格上，例如机场侧室。
            search(unit, origin, barriers, 4);
        }
    }

    private boolean search(BaseCombatEntity unit, Vec3 origin, List<AABB> barriers, int scale) {
        var queue = new ArrayDeque<Step>();
        Set<Long> visited = new HashSet<>();
        Step start = new Step(origin, null);
        queue.add(start);
        // 半格网格能对准不在方块中心的门。首步从真实站位出发，避免贴墙强制回格心。
        while (!queue.isEmpty() && visited.size() < 1800) {
            Step step = queue.remove();
            Vec3 from = step.feet;
            if (!site.contains(from)) {
                for (; step.previous != null; step = step.previous) path.addFirst(step.feet);
                return true;
            }
            int x = (int)Math.round(from.x * scale), z = (int)Math.round(from.z * scale);
            if (step == start) {
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    offer(unit, step, x + dx, z + dz, scale, queue, visited, barriers);
                }
            } else {
                for (int[] d : DIRECTIONS) offer(unit, step, x + d[0], z + d[1], scale, queue, visited, barriers);
            }
        }
        return false;
    }

    private static void offer(BaseCombatEntity unit, Step step, int x, int z, int scale, ArrayDeque<Step> queue,
                              Set<Long> visited, List<AABB> barriers) {
        long key = ((long)x << 32) | (z & 0xffffffffL);
        if (visited.contains(key)) return;
        Vec3 from = step.feet;
        double px = (double)x / scale, pz = (double)z / scale;
        if (!unit.level().hasChunkAt(BlockPos.containing(px, from.y, pz))) return;
        double r = unit.getBbWidth() * 0.5 - EPS;
        AABB support = new AABB(px - r, from.y - 1.0 - EPS, pz - r, px + r,
                from.y + Math.min(0.6, unit.maxUpStep()) + EPS, pz + r);
        double floor = Double.NEGATIVE_INFINITY;
        for (var shape : unit.level().getBlockCollisions(unit, support)) {
            for (AABB part : shape.toAabbs()) {
                if (part.intersects(support) && part.maxY <= support.maxY) floor = Math.max(floor, part.maxY);
            }
        }
        if (!Double.isFinite(floor)) return;
        Vec3 to = new Vec3(px, floor, pz);
        if (!VehicleFootpath.clear(barriers, from, to) || !passable(unit, from, to)) return;
        visited.add(key);
        queue.add(new Step(to, step));
    }

    private static boolean passable(BaseCombatEntity unit, Vec3 from, Vec3 to) {
        // 跨过薄地板时按较高一侧验身高，不能用整个方块的最高点代替脚下表面。
        double r = unit.getBbWidth() * 0.5 - EPS;
        double y = Math.max(from.y, to.y) + EPS;
        AABB body = new AABB(Math.min(from.x, to.x) - r, y, Math.min(from.z, to.z) - r,
                Math.max(from.x, to.x) + r, y + unit.getBbHeight(), Math.max(from.z, to.z) + r);
        return !unit.level().getBlockCollisions(unit, body).iterator().hasNext();
    }
}

package cn.blockforge.generated.commandablegunners;

import java.util.*;
import java.util.function.Predicate;

/** 梯口和上岸后的路线一起评估。只查询当前壕线和可站立的位置，不修改地形。 */
final class TrenchBank {
    interface Floor { boolean contains(int x, int z); }
    record Point(int x, int y, int z) {}
    record Exit(long key, Point at, double cost) {}
    record Route(long key, Deque<Point> rim) {}
    private record Step(Point at, Exit exit, double cost, Step previous) {}
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};

    private TrenchBank() {}

    static Route choose(Floor trench, Predicate<Point> walkable, int x, int z, List<Exit> exits) {
        if (exits.isEmpty()) return null;
        Comparator<Exit> byCost = Comparator.comparingDouble((Exit e) -> e.cost + Math.hypot(e.at.x - x, e.at.z - z))
                .thenComparingLong(Exit::key);
        var direct = exits.stream().filter(e -> clearAhead(trench, e.at, x, z)).min(byCost);
        if (direct.isPresent()) return new Route(direct.get().key, new ArrayDeque<>());

        // 旧壕可能所有梯子都在背向目标的一岸。沿实心壕沿绕到端头，而不是反复出入同一架梯子。
        var frontier = new PriorityQueue<>(Comparator.comparingDouble(Step::cost).thenComparingLong(s -> s.exit.key));
        var costs = new HashMap<Point, Double>();
        for (var e : exits) {
            frontier.add(new Step(e.at, e, e.cost, null));
            costs.merge(e.at, e.cost, Math::min);
        }
        Step best = null;
        double score = Double.POSITIVE_INFINITY;
        while (!frontier.isEmpty() && costs.size() < 1024) {
            Step step = frontier.remove();
            if (step.cost >= score) break;
            if (step.cost > costs.get(step.at)) continue;
            if (clearAhead(trench, step.at, x, z)) {
                double total = step.cost + Math.hypot(step.at.x - x, step.at.z - z);
                if (total < score) { best = step; score = total; }
                continue;
            }
            for (int i = 0; i < 4; i++) {
                Point next = new Point(step.at.x + DX[i], step.at.y, step.at.z + DZ[i]);
                double cost = step.cost + 1;
                if (cost >= costs.getOrDefault(next, Double.POSITIVE_INFINITY) || !onRim(trench, next)
                        || !walkable.test(next)) continue;
                costs.put(next, cost);
                frontier.add(new Step(next, step.exit, cost, step));
            }
        }
        var rim = new ArrayDeque<Point>();
        if (best == null) return new Route(Collections.min(exits, byCost).key, rim);
        for (Step p = best; p.previous != null; p = p.previous) rim.addFirst(p.at);
        return new Route(best.exit.key, rim);
    }

    private static boolean onRim(Floor trench, Point p) {
        if (trench.contains(p.x, p.z)) return false;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (trench.contains(p.x + x, p.z + z)) return true;
        }
        return false;
    }

    private static boolean clearAhead(Floor trench, Point p, int x, int z) {
        double dx = x - p.x, dz = z - p.z, length = Math.hypot(dx, dz);
        // 绕过端头时，中心线可能已经擦过壕角，士兵的半个身位却还在壕边。
        // 先走到朝向目标的两个轴向都不会踩空的格子，再把控制权交回普通寻路。
        if (trench.contains(p.x + Integer.signum(x - p.x), p.z)
                || trench.contains(p.x, p.z + Integer.signum(z - p.z))) return false;
        // 只判断眼前是否折返本壕，不把远处下一处转弯也当作这次出壕的障碍。
        for (double d = .25; d <= Math.min(8, length); d += .25) {
            if (trench.contains((int)Math.floor(p.x + .5 + dx * d / length),
                    (int)Math.floor(p.z + .5 + dz * d / length))) return false;
        }
        return true;
    }
}

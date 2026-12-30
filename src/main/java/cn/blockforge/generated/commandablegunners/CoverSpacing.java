package cn.blockforge.generated.commandablegunners;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** 掩体平面上的搜索范围和排位顺序，不依赖世界或士兵的状态。 */
final class CoverSpacing {
    static final int RADIUS = 5;
    record Offset(int x, int z) {
        int distanceSquared() { return x * x + z * z; }
    }
    static final List<Offset> NEARBY = offsets();

    private CoverSpacing() {}

    static final List<Offset> STEPS = List.of(new Offset(1, 0), new Offset(-1, 0), new Offset(0, 1), new Offset(0, -1));
    private static final int SCAN_LIMIT = 16;
    enum Cell { OPEN, WALL, UNKNOWN }

    // 从所点墙面的脚下向外走。只要能走出探测区就不是内圈；不能把未加载区块当墙。
    static Set<Offset> interior(Offset start, java.util.function.Function<Offset, Cell> at) {
        if (at.apply(new Offset(0, 0)) != Cell.WALL) return Set.of();
        var pending = new ArrayDeque<Offset>();
        var seen = new HashSet<Offset>();
        var inside = new HashSet<Offset>();
        pending.push(start);
        seen.add(start);
        while (!pending.isEmpty()) {
            var p = pending.pop();
            if (Math.abs(p.x) > SCAN_LIMIT || Math.abs(p.z) > SCAN_LIMIT) return Set.of();
            var cell = at.apply(p);
            if (cell == Cell.UNKNOWN) return Set.of();
            if (cell == Cell.WALL) continue;
            inside.add(p);
            for (var step : STEPS) {
                var next = new Offset(p.x + step.x, p.z + step.z);
                if (seen.add(next)) pending.push(next);
            }
        }
        return inside;
    }

    private static List<Offset> offsets() {
        var offsets = new ArrayList<Offset>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                if ((x != 0 || z != 0) && Math.abs(x) <= halfSpan(z)) offsets.add(new Offset(x, z));
            }
        }
        offsets.sort(Comparator.comparingInt(Offset::distanceSquared));
        return List.copyOf(offsets);
    }

    // 给定另一段墙在垂直方向上的水平偏移，求圆内沿墙可用的方块范围。
    static int halfSpan(int across) {
        if (across < -RADIUS || across > RADIUS) return -1;
        return (int)Math.sqrt(RADIUS * RADIUS - across * across);
    }

    // 先将整排均分给士兵，只在各自的区间里优先选射界好的位置；留存备选以便绕开被占的点。
    static <T> void spread(List<T> slots, int units, ToIntFunction<T> priority, Predicate<T> tryAssign) {
        int n = slots.size(), count = Math.min(units, n);
        if (count == 0) return;
        if (count == n) {
            slots.forEach(tryAssign::test);
            return;
        }
        int filled = 0;
        var spare = new ArrayList<T>(n - count);
        for (int i = 0; i < count; i++) {
            int from = i * n / count, to = (i + 1) * n / count;
            int center = (2 * i + 1) * n;
            var band = new ArrayList<Integer>(to - from);
            for (int j = from; j < to; j++) band.add(j);
            band.sort(Comparator.comparingInt((Integer j) -> priority.applyAsInt(slots.get(j)))
                    .thenComparingInt(j -> Math.abs((2 * j + 1) * count - center)));
            boolean placed = false;
            for (int index : band) {
                T slot = slots.get(index);
                if (placed) spare.add(slot);
                else if (tryAssign.test(slot)) {
                    placed = true;
                    filled++;
                }
            }
        }
        for (var slot : spare) {
            if (filled == count) break;
            if (tryAssign.test(slot)) filled++;
        }
    }
}

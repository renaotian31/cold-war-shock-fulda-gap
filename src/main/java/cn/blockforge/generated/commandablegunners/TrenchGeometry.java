package cn.blockforge.generated.commandablegunners;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.blockforge.generated.commandablegunners.TrenchShapeGenerator.EPS;

/** 从共用中心线得到现有施工系统使用的列清单和梯子候选。 */
public final class TrenchGeometry {
    public static final double LADDER_SPACING = 3;
    public static final int MAX_POINTS = 160, MAX_CELLS = 2048, MAX_WORKERS = 64;
    private static final int SCALE = 32;

    private TrenchGeometry() {}

    public record Point(int x, int y, int z) {
        public static Point of(Vec3 at) {
            return new Point((int)Math.round(at.x * SCALE), (int)Math.round(at.y * SCALE), (int)Math.round(at.z * SCALE));
        }
        public Vec3 at() { return new Vec3(x / (double)SCALE, y / (double)SCALE, z / (double)SCALE); }
        public boolean withinWorld() {
            return Math.abs((long)x) <= 30_000_000L * SCALE && Math.abs((long)z) <= 30_000_000L * SCALE
                    && Math.abs((long)y) <= 2048L * SCALE;
        }
    }

    public static CommandableGunner leader(List<CommandableGunner> units) {
        var sorted = units.stream().sorted(Comparator.comparing(CommandableGunner::getUUID)).toList();
        double x = 0, z = 0;
        for (var unit : sorted) { x += unit.getX(); z += unit.getZ(); }
        final double cx = x / sorted.size(), cz = z / sorted.size();
        return sorted.stream().min(Comparator.comparingInt((CommandableGunner u) -> u.getLevel()).reversed()
                .thenComparingDouble(u -> Mth.square(u.getX() - cx) + Mth.square(u.getZ() - cz))).orElseThrow();
    }

    public static Vec3 origin(CommandableGunner leader) {
        // 两格宽的中心线从格线交点出发，让水平或竖直挖掘时两侧各占一格。
        double x = Math.floor(leader.getX() + .5);
        double z = Math.floor(leader.getZ() + .5);
        return new Vec3(x, leader.getY(), z);
    }

    public record Cell(int x, int z, double guideY, double along, int trail, double distance) {
        public long key() { return key(x, z); }
        public static long key(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }
    }

    public record Sample(double along, int trail) {}
    public record Footprint(TrenchShapeGenerator.Path path, List<Cell> cells, List<Sample> exits, double length) {
        public int cost() { return Math.max(1, Mth.ceil(length / 4.0 - EPS)); }
        public boolean tooLong() { return path.tooLong() || cells.size() > MAX_CELLS; }
    }

    public static Footprint layout(TrenchShapeGenerator.Shape shape, List<Point> points, TrenchConfig.Settings settings) {
        return raster(TrenchShapeGenerator.generate(shape, points, settings));
    }

    public static Footprint raster(TrenchShapeGenerator.Path path) {
        var raster = new HashMap<Long, Cell>();
        var exits = new ArrayList<Sample>();
        double distance = 0;
        for (int strip = 0; strip < path.trails().size(); strip++) {
            var trail = path.trails().get(strip);
            double begin = distance;
            var line = trail.points();
            for (int i = 1; i < line.size(); i++) {
                Vec3 a = line.get(i - 1), b = line.get(i);
                double len = b.subtract(a).horizontalDistance();
                if (len < EPS) continue;
                paint(raster, a, b, distance, strip, path.width(), trail.closed() || i > 1, trail.closed() || i < line.size() - 1);
                if (path.width() == 1) bridgeCorners(raster, a, b, distance, strip, len);
                distance += len;
            }
            double measured = distance - begin;
            if (measured > EPS) {
                if (trail.closed()) {
                    int count = Math.max(1, Mth.ceil(measured / LADDER_SPACING - EPS));
                    for (int i = 0; i < count; i++) exits.add(new Sample(begin + i * measured / count, strip));
                } else {
                    for (double at = Math.min(measured * .5, LADDER_SPACING * .5); at < measured; at += LADDER_SPACING) {
                        exits.add(new Sample(begin + at, strip));
                    }
                }
            }
        }
        var cells = raster.values().stream().sorted(Comparator.comparingDouble(Cell::along)
                .thenComparingDouble(Cell::distance).thenComparingInt(Cell::x).thenComparingInt(Cell::z)).toList();
        return new Footprint(path, cells, List.copyOf(exits), distance);
    }

    private static void paint(Map<Long, Cell> cells, Vec3 a, Vec3 b, double before, int trail, int width, boolean startJoin, boolean endJoin) {
        double vx = b.x - a.x, vz = b.z - a.z, len = Math.hypot(vx, vz), r = width / 2.0;
        double reach = r;
        for (int x = Mth.floor(Math.min(a.x, b.x) - reach); x <= Mth.floor(Math.max(a.x, b.x) + reach); x++) {
            for (int z = Mth.floor(Math.min(a.z, b.z) - reach); z <= Mth.floor(Math.max(a.z, b.z) + reach); z++) {
                double dx = x + .5 - a.x, dz = z + .5 - a.z;
                double projection = (dx * vx + dz * vz) / len;
                double side = (dz * vx - dx * vz) / len;
                double over = projection < 0 ? -projection : Math.max(0, projection - len);
                double distance = Math.hypot(side, over);
                if (projection < -EPS && !startJoin || projection >= len - EPS && !endJoin) continue;
                if (distance > reach + EPS || Math.abs(distance - reach) <= EPS && (over > EPS || side > 0)) continue;
                double t = Mth.clamp(projection / len, 0, 1);
                Cell cell = new Cell(x, z, Mth.lerp(t, a.y, b.y), before + t * len, trail, distance);
                cells.merge(cell.key(), cell, (old, fresh) -> fresh.distance < old.distance - EPS ? fresh : old);
            }
        }
    }

    /** 一格宽时逐格沿中心线走，穿过格角也保留一格转接，沿用原来的四邻寻路。 */
    private static void bridgeCorners(Map<Long, Cell> cells, Vec3 a, Vec3 b, double before, int trail, double len) {
        double dx = b.x - a.x, dz = b.z - a.z;
        int x = Mth.floor(a.x), z = Mth.floor(a.z), stopX = Mth.floor(b.x), stopZ = Mth.floor(b.z);
        int sx = Double.compare(dx, 0), sz = Double.compare(dz, 0);
        double tx = sx == 0 ? Double.POSITIVE_INFINITY : (x + (sx > 0 ? 1 : 0) - a.x) / dx;
        double tz = sz == 0 ? Double.POSITIVE_INFINITY : (z + (sz > 0 ? 1 : 0) - a.z) / dz;
        while (true) {
            double t = Mth.clamp(((x + .5 - a.x) * dx + (z + .5 - a.z) * dz) / (len * len), 0, 1);
            double offset = Math.hypot(x + .5 - Mth.lerp(t, a.x, b.x), z + .5 - Mth.lerp(t, a.z, b.z));
            var cell = new Cell(x, z, Mth.lerp(t, a.y, b.y), before + t * len, trail, offset);
            cells.merge(cell.key(), cell, (old, fresh) -> fresh.distance < old.distance - EPS ? fresh : old);
            if (x == stopX && z == stopZ) break;
            if (x != stopX && (z == stopZ || tx <= tz + EPS)) { x += sx; tx += 1 / Math.abs(dx); }
            else { z += sz; tz += 1 / Math.abs(dz); }
        }
    }
}

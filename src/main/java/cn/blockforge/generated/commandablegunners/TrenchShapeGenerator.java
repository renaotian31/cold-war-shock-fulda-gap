package cn.blockforge.generated.commandablegunners;

import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** 纯平面几何：输入控制点和参数，输出按施工顺序排列的中心线。 */
public final class TrenchShapeGenerator {
    public enum Shape {
        STRAIGHT("straight", "━"), ZIGZAG("zigzag", "∨"), SAW("saw", "└"), SQUARES("squares", "□"),
        SNAKE("snake", "∿"), TRAVERSE("traverse", "╪"), FREEHAND("freehand", "✎"), RING("ring", "○");

        public final String key, mark;
        Shape(String key, String mark) { this.key = key; this.mark = mark; }
    }

    public record Trail(List<Vec3> points, boolean closed) {}
    public record Path(List<Trail> trails, Vec3 end, double measure, int width, double depth,
                       boolean tooShort, boolean tooLong, boolean incomplete) {}
    static final double EPS = 1e-6;
    public static final double FREEHAND_SPACING = 1, MAX_HAND_STEP = 1.09;
    public static final int WIDTH = 2;
    public static final double DEPTH = 1.5;

    private TrenchShapeGenerator() {}

    public static Path generate(Shape shape, List<TrenchGeometry.Point> points, TrenchConfig.Settings set) {
        final int width = WIDTH;
        final double depth = DEPTH;
        if (points.size() < 2 || points.size() > TrenchGeometry.MAX_POINTS || points.stream().anyMatch(p -> !p.withinWorld())
                || shape != Shape.FREEHAND && points.size() != 2) {
            return new Path(List.of(), Vec3.ZERO, 0, width, depth, true, false, true);
        }
        var start = points.get(0).at();
        var end = points.get(points.size() - 1).at();
        var delta = end.subtract(start);
        double run = delta.horizontalDistance();
        double max = shape == Shape.RING ? set.ringMaxRadius() : set.maxLinear();
        double min = shape == Shape.RING ? set.ringMinRadius() : set.minLinear();
        boolean longPath = run > max + EPS;
        boolean incomplete = false;
        double measure = run;
        if (run > max) end = start.lerp(end, max / run);
        if (run < EPS && shape != Shape.FREEHAND) return new Path(List.of(), start, 0, width, depth, true, false, false);
        Vec3 forward = run < EPS ? new Vec3(1, 0, 0) : new Vec3(delta.x / run, 0, delta.z / run);
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        run = Math.min(run, max);
        Local plane = new Local(start, end, forward, side, run, max);
        var trails = new ArrayList<Trail>();
        switch (shape) {
            case STRAIGHT -> trails.add(new Trail(List.of(start, end), false));
            case FREEHAND -> {
                var ink = new ArrayList<Vec3>();
                ink.add(start);
                double length = 0;
                for (int i = 1; i < points.size(); i++) {
                    Vec3 p = points.get(i).at(), prev = points.get(i - 1).at();
                    double step = p.subtract(prev).horizontalDistance();
                    if (step > MAX_HAND_STEP || Math.abs(p.y - prev.y) > 8) { incomplete = true; break; }
                    int n = ink.size();
                    if (n > 1 && p.subtract(ink.get(n - 2)).horizontalDistance() < .52) {
                        length -= ink.remove(n - 1).subtract(ink.get(n - 2)).horizontalDistance();
                        continue;
                    }
                    double dist = p.subtract(ink.get(n - 1)).horizontalDistance();
                    if (dist < .2) continue;
                    ink.add(p);
                    length += dist;
                }
                measure = length;
                longPath = length > max + EPS;
                if (longPath) {
                    double drawn = 0;
                    for (int i = 1; i < ink.size(); i++) {
                        Vec3 a = ink.get(i - 1), b = ink.get(i);
                        double span = b.subtract(a).horizontalDistance();
                        if (drawn + span > max) {
                            ink.subList(i, ink.size()).clear();
                            if (max - drawn > EPS) ink.add(a.lerp(b, (max - drawn) / span));
                            break;
                        }
                        drawn += span;
                    }
                }
                end = ink.get(ink.size() - 1);
                if (ink.size() > 1) trails.add(new Trail(List.copyOf(ink), false));
            }
            case RING -> {
                double radius = run;
                int n = Math.max(8, Mth.ceil(radius * 2 * Math.PI / set.ringSpacing()));
                var ring = new ArrayList<Vec3>(n + 1);
                for (int i = 0; i < n; i++) {
                    double theta = i * Math.PI * 2 / n;
                    var p = start.add(forward.scale(radius * Math.cos(theta))).add(side.scale(radius * Math.sin(theta)));
                    ring.add(new Vec3(p.x, end.y, p.z));
                }
                ring.add(ring.get(0));
                trails.add(new Trail(List.copyOf(ring), true));
            }
            case ZIGZAG, SAW -> {
                double angle = Math.toRadians((shape == Shape.ZIGZAG ? set.zigAngle() : set.sawAngle()) / 2);
                double segment = shape == Shape.ZIGZAG ? set.zigSegment() : set.sawSegment();
                double advance = segment * Math.cos(angle), span = segment * Math.sin(angle);
                var line = new ArrayList<Vec3>();
                line.add(start);
                double x = 0, y = 0, sign = 1, step = advance / 2;
                while (x < run - EPS) {
                    double dx = Math.min(step, run - x);
                    x += dx;
                    y += sign * span * (dx / advance);
                    line.add(plane.at(x, y));
                    sign = -sign;
                    step = advance;
                }
                trails.add(new Trail(List.copyOf(line), false));
            }
            case SQUARES -> {
                var line = new ArrayList<Vec3>();
                double step = set.squareSegment(), angle = Math.toRadians(set.squareAngle());
                double across = step * Math.sin(angle), forwardStep = step * Math.cos(angle);
                double x = 0, y = 0;
                line.add(start);
                while (x < run - EPS) {
                    x = Math.min(x + step, run);
                    line.add(plane.at(x, y));
                    if (x >= run - EPS) break;
                    y = y == 0 ? across : 0;
                    x = Math.min(x + forwardStep, run);
                    line.add(plane.at(x, y));
                }
                trails.add(new Trail(List.copyOf(line), false));
            }
            case SNAKE -> {
                int steps = Math.max(1, Mth.ceil(run / Math.min(.5, set.snakeWavelength() / 12)));
                var line = new ArrayList<Vec3>(steps + 1);
                for (int i = 0; i <= steps; i++) {
                    double x = run * i / steps;
                    line.add(plane.at(x, Math.sin(x * Math.PI * 2 / set.snakeWavelength()) * set.snakeAmplitude()));
                }
                trails.add(new Trail(List.copyOf(line), false));
            }
            case TRAVERSE -> {
                trails.add(new Trail(List.of(start, end), false));
                for (double x = set.traverseSpacing(); x < run - EPS; x += set.traverseSpacing()) {
                    trails.add(new Trail(List.of(plane.at(x, -set.traverseLength()), plane.at(x, set.traverseLength())), false));
                }
            }
        }
        return new Path(List.copyOf(trails), end, measure, width, depth, measure < min - EPS, longPath, incomplete);
    }

    private record Local(Vec3 start, Vec3 end, Vec3 forward, Vec3 side, double run, double max) {
        Vec3 at(double x, double y) {
            double limit = Math.sqrt(Math.max(0, max * max - x * x));
            Vec3 p = start.add(forward.scale(x)).add(side.scale(Mth.clamp(y, -limit, limit)));
            return new Vec3(p.x, Mth.lerp(x / run, start.y, end.y), p.z);
        }
    }
}

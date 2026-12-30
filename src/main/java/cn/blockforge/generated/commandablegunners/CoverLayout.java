package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;

/** Common geometry and read-only routing for the hover and the authoritative order. */
public final class CoverLayout {
    public static final int MAX_UNITS = 64;
    private static final double EPS = 1e-4, MEASURE_UP = 4;
    static final double MIN_COVER = .5;
    private static final double MIN_SEPARATION = .68;
    private CoverLayout() {}

    public record Aim(BlockPos block, Direction face, boolean east, boolean south, UUID vehicle) {
        public Aim(BlockPos block, Direction face, boolean east, boolean south) { this(block, face, east, south, null); }
    }
    public record Line(BlockPos seed, boolean alongX, int side, double from, double to, List<Section> samples,
                       VehicleCover.Face vehicleFace) {
        Line(BlockPos seed, boolean alongX, int side, double from, double to, List<Section> samples) {
            this(seed, alongX, side, from, to, samples, null);
        }
        double along(Vec3 p) { return alongX ? p.x : p.z; }
        double across(Vec3 p) { return alongX ? p.z : p.x; }
        double mid() { return (alongX ? seed.getZ() : seed.getX()) + .5; }
        float facing(boolean back) { return yaw(point(0, 0, back ? side : -side)); }
        Vec3 point(double along, double y, double across) { return CoverLayout.point(alongX, along, y, across); }
        public Vec3 center() { return vehicleFace != null ? vehicleFace.edge() : point((from + to) * .5, seed.getY() + .5, mid()); }
        public boolean contains(BlockPos block) {
            if (vehicleFace != null) return seed.equals(block);
            Vec3 p = Vec3.atCenterOf(block);
            double lane = along(p);
            if (Math.abs(across(p) - mid()) > .1 || lane < from || lane > to) return false;
            var s = nearest(lane);
            return block.getY() + 1 > s.floor + EPS && block.getY() < s.floor + s.height - EPS;
        }
        BlockPos blockAt(double along, int y) { return BlockPos.containing(point(along, y, mid())); }
        Section nearest(double along) {
            return samples.get(Mth.clamp(Mth.floor((along - from) * 2), 0, samples.size() - 1));
        }
    }
    public record Section(double along, double edge, double floor, double height, double farFloor, boolean bottomGap) {}
    public record Slot(Vec3 at, double along, int row, boolean terrain, double height, byte stance, float yaw) {
        public boolean standby() { return row == 2; }
        public boolean leaning() { return CoverLean.sign(stance) != 0; }
        public boolean prone() { return stance == UnitStance.CRAWL; }
        public boolean proneStandby() { return standby() && prone(); }
        public boolean fixedSight() { return leaning() || prone() || stance == UnitStance.SLIT_CROUCH; }
        boolean backsToWall() { return !standby() && !leaning() && !prone() && height >= 2 - EPS; }
    }
    public record Route(Path path, List<Vec3> points, boolean crawl) {
        Route(Path path, List<Vec3> points) { this(path, points, false); }
    }
    public record Placement(Line line, Slot slot, CommandableGunner unit, Route route) { public boolean valid() { return route != null; } }
    public record Plan(Line line, List<Placement> slots) {
        public boolean usable() { return slots.stream().anyMatch(p -> p.valid() && (!p.slot.standby() || p.slot.proneStandby())); }
    }

    public static Vec3 threat(Level level, BlockPos block, Predicate<Entity> enemy) {
        Vec3 center = Vec3.atCenterOf(block);
        return level.getEntities((Entity)null, new AABB(block).inflate(32, 12, 32),
                        e -> e.isAlive() && (e instanceof net.minecraft.world.entity.LivingEntity
                                || e instanceof com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity)
                                && e.distanceToSqr(center) <= 32 * 32 && enemy.test(e))
                .stream().min(Comparator.comparingDouble((Entity e) -> e.distanceToSqr(center)).thenComparingInt(Entity::getId))
                .map(e -> e instanceof net.minecraft.world.entity.LivingEntity ? e.getEyePosition() : e.getBoundingBox().getCenter())
                .orElse(null);
    }

    public static Line findLine(Level level, Aim aim, CoverConfig.Settings cfg) {
        // 命中侧面时只沿这个面排队，墙端也不能被更长的垂直墙段抢走。
        if (!aim.face.getAxis().isVertical()) {
            boolean alongX = aim.face.getAxis() == Direction.Axis.Z;
            int side = alongX ? aim.face.getStepZ() : aim.face.getStepX();
            var line = lineOnSide(level, aim.block, cfg, alongX, side);
            if (line != null || !solid(level, aim.block)) return line;
            // 端面背后仍是墙，常规的双侧测地会失败。只补这个端面，不向两侧延伸。
            // 连成整片的台阶或山坡不是墙端，不能因此接管普通移动。
            var adjacent = alongX ? Direction.EAST : Direction.SOUTH;
            if (solid(level, aim.block.relative(adjacent)) && solid(level, aim.block.relative(adjacent.getOpposite()))) return null;
            var center = Vec3.atCenterOf(aim.block);
            double along = alongX ? center.x : center.z, mid = alongX ? center.z : center.x;
            double near = ground(level, point(alongX, along, center.y - .25, mid + side * 1.08), 3.25, 1.45);
            if (!Double.isFinite(near) || near > aim.block.getY() + .5 + EPS
                    || !solid(level, aim.block.relative(aim.face.getOpposite()))) return null;
            var end = measureWall(level, alongX, mid, side, along, near, near);
            return end == null ? null : new Line(aim.block, alongX, side, along - .5, along + .5, List.of(end));
        }
        // 顶面没有水平法线，仍按墙的长边排位，取光标所在的半边。
        if (!solid(level, aim.block)) return null;
        var x = lineOnSide(level, aim.block, cfg, true, aim.south ? 1 : -1);
        var z = lineOnSide(level, aim.block, cfg, false, aim.east ? 1 : -1);
        if (x == null) return z;
        if (z == null) return x;
        if (x.samples.size() != z.samples.size()) return x.samples.size() > z.samples.size() ? x : z;
        var bounds = level.getBlockState(aim.block).getCollisionShape(level, aim.block).bounds();
        return bounds.getXsize() >= bounds.getZsize() ? x : z;
    }

    static Line lineOnSide(Level level, BlockPos seed, CoverConfig.Settings cfg, boolean alongX, int side) {
        if ((side != 1 && side != -1) || !available(level, seed)
                || level.getBlockState(seed).getCollisionShape(level, seed).isEmpty()) return null;
        double mid = (alongX ? seed.getZ() : seed.getX()) + .5;
        double start = alongX ? seed.getX() : seed.getZ();
        double ref = seed.getY() + .25;
        Section a = section(level, alongX, mid, side, start + .25, ref);
        Section b = section(level, alongX, mid, side, start + .75, ref);
        if (a == null && b == null) {
            var post = section(level, alongX, mid, side, start + .5, ref);
            return post == null ? null : new Line(seed, alongX, side, start + .25, start + .75, List.of(post));
        }
        // Some thin shapes only cover half of the clicked block. The gap terminates the strip.
        int lo = a != null ? 0 : 1, hi = b != null ? 1 : 0;
        var samples = new TreeMap<Integer, Section>();
        if (a != null) samples.put(0, a);
        if (b != null) samples.put(1, b);
        boolean left = true, right = true;
        while (samples.size() < cfg.length() * 2 && (left || right)) {
            if (left) {
                var next = section(level, alongX, mid, side, start + (lo - 1) * .5 + .25, samples.get(lo).floor + .25);
                if (next == null || Math.abs(next.floor - samples.get(lo).floor) > .76) left = false;
                else samples.put(--lo, next);
            }
            if (right && samples.size() < cfg.length() * 2) {
                var next = section(level, alongX, mid, side, start + (hi + 1) * .5 + .25, samples.get(hi).floor + .25);
                if (next == null || Math.abs(next.floor - samples.get(hi).floor) > .76) right = false;
                else samples.put(++hi, next);
            }
        }
        return new Line(seed, alongX, side, start + lo * .5, start + (hi + 1) * .5, List.copyOf(samples.values()));
    }

    private static int baseY(Line primary) {
        return Mth.floor(primary.nearest(primary.along(Vec3.atCenterOf(primary.seed))).floor + EPS);
    }

    static boolean nearbySeed(Line primary, BlockPos seed) {
        int dx = seed.getX() - primary.seed.getX(), dz = seed.getZ() - primary.seed.getZ();
        int dy = seed.getY() - baseY(primary);
        return Math.abs(dy) <= 1 && Math.abs(dx) <= CoverSpacing.halfSpan(dz) && !primary.contains(seed);
    }

    // 只取圆内的墙段。即使撞上一条很长的墙，也不能沿它继续向外搜索。
    static Line clipNearby(Line primary, Line other) {
        if (other == null || !nearbySeed(primary, other.seed) || !other.contains(other.seed)) return null;
        int along = other.alongX ? primary.seed.getX() : primary.seed.getZ();
        int across = other.alongX ? other.seed.getZ() - primary.seed.getZ() : other.seed.getX() - primary.seed.getX();
        int span = CoverSpacing.halfSpan(across);
        double from = Math.max(other.from, along - span), to = Math.min(other.to, along + span + 1);
        if (from >= to) return null;
        int first = Mth.floor((from - other.from) * 2), last = Mth.ceil((to - other.from) * 2);
        return new Line(other.seed, other.alongX, other.side, from, to, other.samples.subList(first, last));
    }

    private static boolean solid(Level level, BlockPos p) {
        return available(level, p) && !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    record Area(BlockPos origin, Set<CoverSpacing.Offset> inside) {
        boolean allows(Vec3 feet) {
            return inside.isEmpty() || inside.contains(new CoverSpacing.Offset(
                    Mth.floor(feet.x) - origin.getX(), Mth.floor(feet.z) - origin.getZ()));
        }
    }

    static Area area(Level level, Line primary) {
        var origin = primary.seed.atY(baseY(primary));
        double floor = primary.nearest(primary.along(Vec3.atCenterOf(primary.seed))).floor;
        var start = new CoverSpacing.Offset(primary.alongX ? 0 : primary.side, primary.alongX ? primary.side : 0);
        var inside = CoverSpacing.interior(start, offset -> {
            var p = origin.offset(offset.x(), 0, offset.z());
            if (!available(level, p)) return CoverSpacing.Cell.UNKNOWN;
            // 相对墙脚判断，半砖地板不封路；下方留一格的卧射口仍是墙的一部分。
            for (int y = origin.getY(); y < floor + 2 - EPS; y++) {
                var block = p.atY(y);
                for (var box : level.getBlockState(block).getCollisionShape(level, block).toAabbs()) {
                    if (y + box.maxY >= floor + MIN_COVER - EPS && y + box.minY < floor + 2 - EPS)
                        return CoverSpacing.Cell.WALL;
                }
            }
            return CoverSpacing.Cell.OPEN;
        });
        return new Area(origin, inside);
    }

    static List<Line> nearbyLines(Level level, Line primary, Area area, CoverConfig.Settings cfg) {
        var lines = new ArrayList<Line>();
        var origin = area.origin;
        for (var offset : CoverSpacing.NEARBY) {
            // 开放地形只补同一平面上的断墙，不跨到墙角、平行墙或背面。
            if (area.inside.isEmpty() && (primary.alongX ? offset.z() : offset.x()) != 0) continue;
            if (area.inside.contains(offset)) continue;
            BlockPos seed = origin.offset(offset.x(), 0, offset.z());
            if (solid(level, seed.above())) {
                // 也能从高一格的台面上识别矮墙，实际高度仍从墙边地面量起。
                seed = seed.above();
            } else if (!solid(level, seed)) {
                // 低一级的地面也可能有掩体，整片平地则跳过，避免逐格测墙。
                seed = seed.below();
                if (!solid(level, seed) || solid(level, seed.north()) && solid(level, seed.south())
                        && solid(level, seed.east()) && solid(level, seed.west())) continue;
            }
            if (!nearbySeed(primary, seed)) continue;
            for (var step : CoverSpacing.STEPS) {
                boolean alongX = step.z() != 0;
                int side = alongX ? step.z() : step.x();
                if (area.inside.isEmpty()) {
                    if (alongX != primary.alongX || side != primary.side) continue;
                } else if (!area.inside.contains(new CoverSpacing.Offset(offset.x() + step.x(), offset.z() + step.z()))) {
                    continue;
                }
                boolean known = false;
                for (var found : lines) {
                    if (found.alongX == alongX && found.side == side && found.contains(seed)) { known = true; break; }
                }
                if (known) continue;
                var found = clipNearby(primary, lineOnSide(level, seed, cfg, alongX, side));
                if (found != null) lines.add(found);
            }
        }
        return lines;
    }

    /** Sample a cross-section through collision geometry, including fence boxes taller than their block. */
    private static Section section(Level level, boolean alongX, double mid, int side, double at, double ref) {
        double near = ground(level, point(alongX, at, ref, mid + side * 1.08), 3.25, 1.45);
        double far = ground(level, point(alongX, at, ref, mid - side * 1.08), 3.25, 1.45);
        if (!Double.isFinite(near) || !Double.isFinite(far) || Math.abs(near - far) > 1.25) return null;
        return measureWall(level, alongX, mid, side, at, near, far);
    }

    private static Section measureWall(Level level, boolean alongX, double mid, int side, double at, double near, double far) {
        double top = Math.min(near, far), edge = mid;
        boolean bottomGap = false;
        var column = BlockPos.containing(point(alongX, at, near, mid));
        for (int y = Math.max(level.getMinBuildHeight(), Mth.floor(top - 1.5));
             y < level.getMaxBuildHeight() && y <= Mth.floor(near + MEASURE_UP); y++) {
            // 只在墙脚尚未碰到实体时多看一格；普通矮墙上方的空隙不能算作卧射口。
            if (y > top + EPS && (top > near + EPS || y > near + 1 + EPS)) break;
            var p = column.atY(y);
            if (!available(level, p)) return null;
            for (var box : level.getBlockState(p).getCollisionShape(level, p).toAabbs()) {
                double u = at - (alongX ? p.getX() : p.getZ()), v = mid - (alongX ? p.getZ() : p.getX());
                double minU = alongX ? box.minX : box.minZ, maxU = alongX ? box.maxX : box.maxZ;
                double minV = alongX ? box.minZ : box.minX, maxV = alongX ? box.maxZ : box.maxX;
                if (u < minU - EPS || u > maxU + EPS || v < minV - EPS || v > maxV + EPS) continue;
                if (y + box.minY > top + EPS) {
                    if (top > near + EPS || Math.abs(y + box.minY - near - 1) > EPS) continue;
                    bottomGap = true;
                }
                if (y + box.maxY > top + EPS) top = y + box.maxY;
                if (y + box.maxY > near + .15 && y + box.minY < near + 1.25) {
                    double face = mid - v + (side > 0 ? maxV : minV);
                    edge = side > 0 ? Math.max(edge, face) : Math.min(edge, face);
                }
            }
        }
        double height = top - near;
        if (height < MIN_COVER - EPS || top - far < MIN_COVER - EPS) return null;
        return new Section(at, edge, near, height, far, bottomGap);
    }

    enum MarkerState { VALID, UNLOADED, GROUND_LOST, WALL_LOST, HEIGHT_CHANGED, OPENING_BLOCKED, PRONE_BLOCKED, VEHICLE_BLOCKED, VEHICLE_MOVED }

    // 卧姿的手和脚各伸出约一格，不能仅凭站立时脚下的碰撞箱判断。
    private static final double PRONE_HALF_WIDTH = .49, PRONE_REACH = 1.02;

    private static MarkerState proneRoom(Level level, Line line, Slot slot) {
        var feet = slot.at;
        double rear = line.across(feet) + line.side * PRONE_REACH;
        double far = line.mid() - line.side * .501;
        var heel = line.point(slot.along, feet.y, rear);
        var exit = line.point(slot.along, feet.y, far);
        if (!available(level, BlockPos.containing(heel)) || !available(level, BlockPos.containing(exit)))
            return MarkerState.UNLOADED;
        var lane = new AABB(line.point(slot.along - PRONE_HALF_WIDTH, feet.y + EPS, rear),
                line.point(slot.along + PRONE_HALF_WIDTH, feet.y + 1 - EPS, far));
        if (level.getBlockCollisions(null, lane).iterator().hasNext()) return MarkerState.PRONE_BLOCKED;
        if (!Double.isFinite(ground(level, heel, .25, EPS))) return MarkerState.GROUND_LOST;
        return MarkerState.VALID;
    }

    private static double markerGround(Level level, Vec3 point) {
        return ground(level, point, .77, .67);
    }

    // 临时卧倒不是墙底射孔。按实际落点检查整个人，不能要求前方一定有墙或一格洞。
    private static MarkerState standbyRoom(Level level, Line line, Slot slot) {
        var feet = slot.at;
        var space = proneBox(feet, slot.yaw);
        for (double x : new double[]{space.minX, space.maxX}) {
            for (double z : new double[]{space.minZ, space.maxZ}) {
                if (!available(level, BlockPos.containing(x, feet.y, z))) return MarkerState.UNLOADED;
            }
        }
        if (level.getBlockCollisions(null, space).iterator().hasNext()) return MarkerState.PRONE_BLOCKED;
        // 胸、腰、腿都要有地面支撑，不能横架在壕沟上。
        for (double offset : new double[]{0, -.6, .6}) {
            var p = line.point(slot.along, feet.y, line.across(feet) + offset);
            double y = ground(level, p, offset == 0 ? .02 : .25, EPS);
            if (!Double.isFinite(y)) return MarkerState.GROUND_LOST;
        }
        return MarkerState.VALID;
    }

    static MarkerState checkMarker(Level level, Line line, Slot slot, CoverConfig.Settings cfg) {
        if (line.vehicleFace != null) return VehicleCover.check(level, line.vehicleFace, slot, cfg);
        if (slot.proneStandby()) return standbyRoom(level, line, slot);
        // 待命点在墙段两端之外，nearest 与生成待命点时一样取对应端点。
        var original = line.nearest(slot.along);
        var feet = slot.at;
        var sample = new Vec3(feet.x, original.floor, feet.z);
        if (!level.hasChunkAt(BlockPos.containing(sample)) || !slot.standby()
                && !level.hasChunkAt(line.blockAt(original.along, Mth.floor(original.floor)))) return MarkerState.UNLOADED;
        double floor = markerGround(level, sample);
        if (!Double.isFinite(floor) || Math.abs(floor - feet.y) >= .02) return MarkerState.GROUND_LOST;
        if (slot.standby()) return MarkerState.VALID;

        // 沿用接令时的两侧基准，只重新量原墙柱。用壕底高度重新搜两侧地面会把壕沿误当成地板。
        var wall = measureWall(level, line.alongX, line.mid(), line.side, original.along, original.floor, original.farFloor);
        if (wall == null) return MarkerState.WALL_LOST;
        // 填上底部一格后墙顶高度不变，必须先检查洞口，再走普通墙的高度快判。
        if (slot.prone()) return wall.bottomGap ? proneRoom(level, line, slot) : MarkerState.PRONE_BLOCKED;
        if (wall.bottomGap) return MarkerState.HEIGHT_CHANGED;
        double height = wall.floor + wall.height - feet.y;
        if (height < MIN_COVER - EPS) return MarkerState.WALL_LOST;
        if (slot.stance == UnitStance.SLIT_CROUCH) {
            return CoverLean.frontSlit(level, line, feet, height) ? MarkerState.VALID : MarkerState.OPENING_BLOCKED;
        }
        if (slot.leaning()) {
            if (!CoverLean.supports(height, slot.stance) || (height >= 2 - EPS) != (slot.height >= 2 - EPS))
                return MarkerState.HEIGHT_CHANGED;
            return CoverLean.opening(level, line, slot);
        }
        if (Math.abs(height - slot.height) < EPS) return MarkerState.VALID;
        var updated = coverSlot(line, feet, slot.along, slot.row, true, height, cfg);
        return updated.backsToWall() == slot.backsToWall() && updated.stance == slot.stance
                ? MarkerState.VALID : MarkerState.HEIGHT_CHANGED;
    }

    public static double ground(Level level, Vec3 sample, double below, double above) {
        var base = BlockPos.containing(sample);
        if (!available(level, base)) return Double.NaN;
        double min = sample.y - below, max = sample.y + above;
        double x = sample.x - base.getX(), z = sample.z - base.getZ(), best = Double.NEGATIVE_INFINITY;
        for (int y = Math.min(level.getMaxBuildHeight() - 1, Mth.floor(max));
             y >= Math.max(level.getMinBuildHeight(), Mth.floor(min - 1.5)); y--) {
            var p = base.atY(y);
            for (var box : level.getBlockState(p).getCollisionShape(level, p).toAabbs()) {
                double top = y + box.maxY;
                if (top >= min - EPS && top <= max + EPS && top > best
                        && x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ) best = top;
            }
            if (best >= y + .51) break;
        }
        if (!Double.isFinite(best) || !level.getFluidState(BlockPos.containing(sample.x, best + EPS, sample.z)).isEmpty()) return Double.NaN;
        return best;
    }

    private static boolean available(Level level, BlockPos p) {
        return level.isInWorldBounds(p) && level.getWorldBorder().isWithinBounds(p) && level.hasChunkAt(p);
    }

    private static Vec3 point(boolean alongX, double along, double y, double across) {
        return alongX ? new Vec3(along, y, across) : new Vec3(across, y, along);
    }

    static float yaw(Vec3 direction) {
        return Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)));
    }

    static Slot coverSlot(Line line, Vec3 at, double along, int row, boolean terrain, double height, CoverConfig.Settings cfg) {
        boolean tall = height >= 2 - EPS;
        byte stance = !tall && height <= cfg.low() + EPS ? UnitStance.CROUCH : UnitStance.STAND;
        return new Slot(at, along, row, terrain, height, stance, line.facing(tall));
    }

    record Ranked(Slot slot, int priority) {}

    static boolean clear(Level level, Entity observer, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, observer))
                .getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private static Ranked rank(Level level, Line line, Vec3 enemy, Slot slot, CommandableGunner observer) {
        int height = slot.height <= 1 + EPS ? 0 : slot.backsToWall() ? 2 : 1;
        if (!slot.terrain) return new Ranked(slot, 12);
        double eye = observer.getEyeHeight(Pose.STANDING);
        if (UnitStance.base(slot.stance) == UnitStance.CROUCH) eye = Math.min(eye, UnitStance.CROUCH_EYE);
        Vec3 origin = slot.at.add(0, eye, 0);
        // 敌人和射界只决定先用哪个点，不允许单个虚影侧转或掉头。
        var forward = line.point(0, 0, slot.backsToWall() ? line.side : -line.side);
        if (enemy != null && enemy.subtract(origin).dot(forward) > 0 && clear(level, observer, origin, enemy))
            return new Ranked(slot, height * 4);
        boolean open = clear(level, observer, origin, origin.add(forward.scale(5)));
        return new Ranked(slot, height * 4 + (open ? 1 : 2));
    }

    private static List<Slot> row(Level level, Line line, CoverConfig.Settings cfg, int row) {
        var slots = new ArrayList<Slot>();
        double length = line.to - line.from;
        int count = Math.max(1, Mth.floor((length + EPS) / cfg.spacing()));
        double start = (line.from + line.to - (count - 1) * cfg.spacing()) * .5;
        for (int i = 0; i < count; i++) {
            double at = Math.min(line.to - .05, start + i * cfg.spacing() + (row == 1 ? .5 : 0));
            slots.add(slotAt(level, line, cfg, row, at));
        }
        return slots;
    }

    private static Slot slotAt(Level level, Line line, CoverConfig.Settings cfg, int row, double at) {
        var s = line.nearest(at);
        var point = line.point(at, s.floor, s.edge + line.side * (row == 0 ? cfg.first() : cfg.second()));
        double y = markerGround(level, point);
        boolean valid = !s.bottomGap && Double.isFinite(y) && s.floor + s.height - y >= MIN_COVER - EPS;
        Vec3 feet = valid ? new Vec3(point.x, y, point.z) : point;
        double height = s.floor + s.height - feet.y;
        if (valid && CoverLean.frontSlit(level, line, feet, height)) {
            return new Slot(feet, at, row, true, height, UnitStance.SLIT_CROUCH, line.facing(false));
        }
        return coverSlot(line, feet, at, row, valid, height, cfg);
    }

    // 采样点离分界线正好四分之一格：腿在高墙内，眼睛侧移后越过分界线。
    private static Slot leanAt(Level level, Line line, Slot base, byte stance) {
        if (!base.terrain || !CoverLean.supports(base.height, stance)) return null;
        var slot = new Slot(base.at, base.along, 0, true, base.height, stance, line.facing(false));
        return CoverLean.opening(level, line, slot) == MarkerState.VALID ? slot : null;
    }

    // 同一双脚只分配一次。先按射界排除不可用的姿态，再用本次预览的随机数选姿。
    private static Slot edgePose(Level level, Line line, Slot base, Slot low, int dir, CommandableGunner observer,
                                 Vec3 enemy, long seed) {
        Slot high;
        if (base.backsToWall()) {
            high = leanAt(level, line, base, CoverLean.stance(line, dir, false));
        } else {
            if (low == null) return null; // 一格半墙没有接一格矮墙，按普通排位处理。
            high = base.stance == UnitStance.STAND ? base : null;
        }
        if (low != null && enemy != null && !clear(level, observer, CoverLean.muzzle(level, observer, low.at, low.yaw, low.stance), enemy))
            low = null;
        if (high != null) {
            Vec3 eye = high.leaning() ? CoverLean.muzzle(level, observer, high.at, high.yaw, high.stance)
                    : high.at.add(0, observer.getEyeHeight(Pose.STANDING), 0);
            Vec3 target = enemy != null ? enemy : line.point(high.along, eye.y, line.mid() - line.side * .501);
            if ((enemy != null || !high.leaning()) && !clear(level, observer, eye, target)) high = null;
        }
        if (low == null) return high;
        if (high == null) return low;
        return new SplittableRandom(seed ^ base.at.hashCode()).nextBoolean() ? low : high;
    }

    private static Slot proneAt(Level level, Line line, CoverConfig.Settings cfg, double at) {
        if (at < line.from || at >= line.to || Math.abs(at - Mth.floor(at) - .5) > EPS) return null;
        var s = line.nearest(at);
        if (!s.bottomGap) return null;
        var feet = line.point(at, s.floor, s.edge + line.side * cfg.first());
        double y = markerGround(level, feet);
        if (!Double.isFinite(y) || Math.abs(y - s.floor) > EPS) return null;
        var slot = new Slot(feet, at, 0, true, s.height, UnitStance.CRAWL, line.facing(false));
        return proneRoom(level, line, slot) == MarkerState.VALID ? slot : null;
    }

    private static Ranked slitRank(Level level, Line line, Slot slot, Vec3 eye, Vec3 enemy,
                                   CommandableGunner observer, Vec3 cursor, boolean single) {
        boolean pointed = Mth.floor(line.along(cursor)) == Mth.floor(line.along(eye))
                && Math.abs(line.across(cursor) - line.mid()) < .5;
        boolean blocked = enemy != null && !clear(level, observer, eye, enemy);
        int priority = pointed ? (blocked ? -290 : -300) : blocked ? -75 : enemy != null ? -225 : -125;
        // 点中射孔或只选一人时优先正蹲；多人点两旁的墙仍可从左右同时蹲探。
        if (!slot.leaning()) priority += pointed || single ? -2 : 3;
        return new Ranked(slot, priority + Mth.floor(Math.abs(line.along(cursor) - slot.along) * 2 + EPS));
    }

    private static List<Ranked> openings(Level level, Line line, CoverConfig.Settings cfg, Vec3 enemy,
                                         CommandableGunner observer, Vec3 cursor, long poseSeed, boolean single) {
        var result = new ArrayList<Ranked>();
        for (int i = 0; i < line.samples.size(); i++) {
            var s = line.samples.get(i);
            if (s.bottomGap) {
                // 每个洞只排一名，按方块中心定位，不受整排间距或奇偶格影响。
                double center = Mth.floor(s.along) + .5;
                if (line.nearest(center) != s) continue;
                var slot = proneAt(level, line, cfg, center);
                if (slot == null) continue;
                Vec3 eye = slot.at.add(0, UnitStance.CRAWL_EYE, 0);
                boolean seesEnemy = enemy != null && clear(level, observer, eye, enemy);
                double distance = Math.abs(line.along(cursor) - center);
                boolean pointed = distance < .5 && Math.abs(line.across(cursor) - line.mid()) < .5;
                int priority = pointed ? -300 : seesEnemy ? -200 : enemy == null ? -100 : 1;
                result.add(new Ranked(slot, priority + Mth.floor(distance * 2)));
                continue;
            }
            // 每格只试一次孔正中，不受普通队列间距影响。脚下无支撑时仍可尝试两侧探头。
            double center = Mth.floor(s.along) + .5;
            if (center >= line.from && center < line.to && line.nearest(center) == s
                    && s.height >= 1 - .77 - EPS && s.height <= 1 + .67 + EPS) {
                var front = slotAt(level, line, cfg, 0, center);
                if (front.stance == UnitStance.SLIT_CROUCH) {
                    var eye = front.at.add(0, UnitStance.CROUCH_EYE, 0);
                    result.add(slitRank(level, line, front, eye, enemy, observer, cursor, single));
                }
            }
            if (s.height < 1.5 - .77 - EPS) continue;
            for (int dir = -1; dir <= 1; dir += 2) {
                int j = i + dir;
                if (j >= 0 && j < line.samples.size()) {
                    var adjacent = line.samples.get(j);
                    if (adjacent.floor + adjacent.height >= s.floor + s.height - EPS) continue;
                }
                var base = slotAt(level, line, cfg, 0, s.along);
                if (!base.terrain) continue;
                var low = leanAt(level, line, base, CoverLean.stance(line, dir, true));
                int distance = Mth.floor(Math.abs(line.along(cursor) - s.along) * 2 + EPS);
                Vec3 eye = low == null ? null : CoverLean.muzzle(level, observer, low.at, low.yaw, low.stance);
                if (eye != null && CoverLean.slit(level, line, line.along(eye), low.at.y)) {
                    result.add(slitRank(level, line, low, eye, enemy, observer, cursor, single));
                    continue;
                }
                // 普通墙角仍按射界和本次预览的随机数选姿。
                var slot = edgePose(level, line, base, low, dir, observer, enemy, poseSeed);
                if (slot != null) result.add(new Ranked(slot, (enemy != null ? -200 : -100) + distance));
            }
        }
        return result;
    }

    // 先试原红标；贴墙时稍退，前后两人趴下会重叠时向外错开一格。
    private enum Adjustment {
        EXACT(0, 0), STEP_BACK(0, .5), SIDE(1, 0), SIDE_BACK(1, .5);
        final double along, depth;
        Adjustment(double along, double depth) { this.along = along; this.depth = depth; }
    }

    private static Vec3 standbyPoint(Line line, CoverConfig.Settings cfg, int i, Adjustment shift) {
        boolean left = (i & 1) == 0;
        var s = left ? line.samples.get(0) : line.samples.get(line.samples.size() - 1);
        int order = i / 2;
        double offset = 2 + order / 4 * cfg.spacing() + shift.along;
        double at = left ? line.from - offset : line.to + offset;
        double depth = cfg.first() + (order % 4) * cfg.spacing() + shift.depth;
        return line.point(at, s.floor, s.edge + line.side * depth);
    }

    private static Slot standby(Level level, Line line, boolean back, CoverConfig.Settings cfg, int i) {
        var p = standbyPoint(line, cfg, i, Adjustment.EXACT);
        double y = markerGround(level, p);
        Vec3 feet = Double.isFinite(y) ? new Vec3(p.x, y, p.z) : p;
        return new Slot(feet, line.along(p), 2, Double.isFinite(y), 0, UnitStance.STAND, line.facing(back));
    }

    private static Slot proneStandby(Level level, Line line, boolean back, Vec3 point) {
        // 壕底与地表常相差一格半。先保留原地面，红标埋在土里时才沿同一列找壕沿。
        double y = markerGround(level, point);
        // 浅层测量有时会量到下一层土块的顶面，数值有效但脚还在上一层土里。
        if (!Double.isFinite(y) || level.getBlockCollisions(null, new AABB(point.x - .01, y + EPS, point.z - .01,
                point.x + .01, y + .1, point.z + .01)).iterator().hasNext()) {
            y = ground(level, point, 1.5, 2);
        }
        if (!Double.isFinite(y)) return null;
        var slot = new Slot(new Vec3(point.x, y, point.z), line.along(point), 2, true, 0, UnitStance.CRAWL, line.facing(back));
        return standbyRoom(level, line, slot) == MarkerState.VALID ? slot : null;
    }

    static boolean allowed(Area area, Line line, Slot slot) {
        if (area.allows(slot.at)) return true;
        // 封闭战壕的平面范围只包含壕底。只放行同一面红标上方的壕沿，不跨到围墙外的同高地面。
        var edge = line.nearest(slot.along);
        return slot.proneStandby() && slot.at.y > edge.floor + .67 && slot.at.y <= edge.floor + edge.height + EPS;
    }

    static Slot requestedSlot(Level level, Line line, CoverConfig.Settings cfg, int squadSize, int row, Vec3 feet, byte stance, boolean back) {
        if (!Double.isFinite(feet.x) || !Double.isFinite(feet.y) || !Double.isFinite(feet.z)) return null;
        if (stance == UnitStance.CRAWL) {
            if (row == 2) {
                for (var shift : Adjustment.values()) for (int i = 0; i < squadSize; i++) {
                    var point = standbyPoint(line, cfg, i, shift);
                    if (point.subtract(feet).horizontalDistanceSqr() >= EPS * EPS) continue;
                    var slot = proneStandby(level, line, back, point);
                    if (slot != null && slot.at.distanceToSqr(feet) < EPS * EPS) return slot;
                }
                return null;
            }
            if (row != 0) return null;
            var slot = proneAt(level, line, cfg, Mth.floor(line.along(feet)) + .5);
            return slot != null && slot.at.distanceToSqr(feet) < EPS * EPS ? slot : null;
        }
        if (CoverLean.sign(stance) != 0) {
            if (row != 0) return null;
            var s = line.nearest(line.along(feet));
            if (Math.abs(s.along - line.along(feet)) > EPS) return null;
            var slot = leanAt(level, line, slotAt(level, line, cfg, 0, s.along), stance);
            return slot != null && slot.at.distanceToSqr(feet) < EPS * EPS ? slot : null;
        }
        if (row == 2) {
            for (int i = 0; i < squadSize; i++) {
                var slot = standby(level, line, back, cfg, i);
                if (slot.terrain && slot.at.distanceToSqr(feet) < EPS * EPS) return slot;
            }
            return null;
        }
        double at = line.along(feet);
        if (row < 0 || row > 1 || at < line.from || at >= line.to) return null;
        // 用预览的沿墙坐标测量真实地面与墙沿；不要因为整排重排而丢弃本来仍合法的点。
        var slot = slotAt(level, line, cfg, row, at);
        return slot.terrain && slot.at.distanceToSqr(feet) < EPS * EPS ? slot : null;
    }

    public static Plan plan(Level level, Line line, Vec3 enemy, Vec3 cursor, List<CommandableGunner> sorted,
                            CoverConfig.Settings cfg, long poseSeed, Predicate<AABB> reserved) {
        if (line.vehicleFace != null) return VehicleCover.plan(level, line, cursor, sorted, cfg, reserved);
        var area = area(level, line);
        var team = new Allocation(level, cfg, new HashSet<>(sorted), reserved, new ArrayList<>(sorted), cursor, poseSeed, area);
        team.fill(line, enemy, 0, false);
        if (team.remaining.isEmpty()) return new Plan(line, List.copyOf(team.output));

        var walls = new ArrayList<Line>();
        walls.add(line);
        walls.addAll(nearbyLines(level, line, area, cfg));
        for (int i = 1; i < walls.size(); i++) team.fill(walls.get(i), enemy, 0, false);
        for (var wall : walls) team.fill(wall, enemy, 1, false);
        // 没有任何能向外射击的位置才整队背靠高墙，不能在一排射手中夹入反向站位。
        boolean back = team.output.isEmpty();
        if (back) {
            for (int depth = 0; depth < 2; depth++) {
                for (var wall : walls) team.fill(wall, enemy, depth, true);
            }
        }
        if (!team.output.isEmpty()) {
            int overflow = team.remaining.size();
            for (int i = 0; i < overflow && !team.remaining.isEmpty(); i++) {
                team.assign(line, standby(level, line, back, cfg, i));
            }
        }
        // 先保留所有正常站位。即使一个正常站位也没有，剩下的人仍可去原红标卧倒。
        if (!team.remaining.isEmpty()) {
            var pending = new ArrayList<Integer>();
            for (int i = 0; i < sorted.size() && pending.size() < team.remaining.size(); i++) {
                var original = standby(level, line, back, cfg, i);
                var box = footprint(team.remaining.get(0), original.at);
                if (team.used.stream().noneMatch(box::intersects)) pending.add(i);
            }
            for (var shift : Adjustment.values()) {
                for (var iter = pending.iterator(); iter.hasNext() && !team.remaining.isEmpty();) {
                    var point = standbyPoint(line, cfg, iter.next(), shift);
                    var slot = proneStandby(level, line, back, point);
                    if (slot != null && team.assign(line, slot)) iter.remove();
                }
            }
        }
        // 每个未分配的士兵只画一个红标，不显示探测失败的候选点。
        int nextStandby = 0;
        for (var unit : team.remaining) {
            Slot slot;
            AABB box;
            do {
                slot = standby(level, line, back, cfg, nextStandby++);
                box = footprint(unit, slot.at);
            } while (team.used.stream().anyMatch(box::intersects));
            team.used.add(box);
            team.output.add(new Placement(line, slot, unit, null));
        }
        return new Plan(line, List.copyOf(team.output));
    }

    private static final class Allocation {
        final Level level;
        final CoverConfig.Settings cfg;
        final Set<Entity> squad;
        final Predicate<AABB> reserved;
        final List<CommandableGunner> remaining;
        final List<AABB> used = new ArrayList<>();
        final List<Placement> output = new ArrayList<>();

        final Vec3 cursor;
        final long poseSeed;
        final Area area;

        Allocation(Level level, CoverConfig.Settings cfg, Set<Entity> squad, Predicate<AABB> reserved,
                   List<CommandableGunner> remaining, Vec3 cursor, long poseSeed, Area area) {
            this.area = area;
            this.cursor = cursor;
            this.poseSeed = poseSeed;
            this.level = level;
            this.cfg = cfg;
            this.squad = squad;
            this.reserved = reserved;
            this.remaining = remaining;
        }

        void fill(Line line, Vec3 enemy, int depth, boolean back) {
            if (remaining.isEmpty()) return;
            var observer = remaining.get(0);
            var candidates = new ArrayList<Ranked>();
            if (depth == 0 && !back) {
                if (enemy != null && (line.across(enemy) - line.mid()) * line.side >= 0) enemy = null;
                var edges = openings(level, line, cfg, enemy, observer, cursor, poseSeed, remaining.size() == 1);
                edges.sort(Comparator.comparingInt(Ranked::priority));
                for (var edge : edges) {
                    if (edge.priority < 0) {
                        assign(line, edge.slot);
                        if (remaining.isEmpty()) return;
                    } else candidates.add(edge);
                }
            }
            for (var slot : row(level, line, cfg, depth)) {
                if (!slot.terrain || slot.backsToWall() != back || !area.allows(slot.at)
                        || used.stream().anyMatch(footprint(observer, slot.at)::intersects)) continue;
                candidates.add(rank(level, line, enemy, slot, observer));
            }
            candidates.sort(Comparator.comparingDouble(candidate -> candidate.slot.along));
            CoverSpacing.spread(candidates, remaining.size(), Ranked::priority, candidate -> assign(line, candidate.slot));
        }

        boolean assign(Line line, Slot slot) {
            if (!slot.terrain || !allowed(area, line, slot)) return false;
            int attempts = 0;
            for (int i = 0; i < remaining.size(); i++) {
                var unit = remaining.get(i);
                if (slot.at.distanceToSqr(unit.position()) > cfg.range() * cfg.range()) continue;
                var box = footprint(unit, slot);
                if (used.stream().anyMatch(box::intersects) || !fits(level, slot, unit, cfg, squad, reserved)) break;
                var route = route(level, unit, slot, cfg.range());
                if (route != null) {
                    output.add(new Placement(line, slot, unit, route));
                    used.add(box);
                    remaining.remove(i);
                    return true;
                }
                // 先头士兵被隔开时再试一人，避免不可达的墙段触发整队逐人寻路。
                if (++attempts == 2) break;
            }
            if (remaining.size() > 1) remaining.add(remaining.remove(0));
            return false;
        }
    }

    static AABB footprint(CommandableGunner unit, Slot slot) {
        return footprint(unit, slot.at, slot.stance, slot.yaw);
    }

    static AABB proneBox(Vec3 at, float yaw) {
        double sin = Math.abs(Math.sin(Math.toRadians(yaw))), cos = Math.abs(Math.cos(Math.toRadians(yaw)));
        double x = PRONE_REACH * sin + PRONE_HALF_WIDTH * cos;
        double z = PRONE_REACH * cos + PRONE_HALF_WIDTH * sin;
        return new AABB(at.x - x, at.y + EPS, at.z - z, at.x + x, at.y + .9, at.z + z);
    }

    static AABB footprint(CommandableGunner unit, Vec3 at, byte stance, float yaw) {
        if (stance == UnitStance.CRAWL) return proneBox(at, yaw);
        var box = footprint(unit, at);
        if (CoverLean.sign(stance) == 0) return box;
        var eye = CoverLean.offset(yaw, stance);
        // 头宽约半格，比预留的腿部占地窄；一格宽缺口可以容纳两侧各一人。
        return box.expandTowards(eye.x * .84, 0, eye.z * .84);
    }

    private static AABB footprint(CommandableGunner unit, Vec3 at) {
        var dim = unit.getDimensions(Pose.STANDING);
        double w = Math.max(MIN_SEPARATION, dim.width) * .5;
        return new AABB(at.x - w, at.y + EPS, at.z - w, at.x + w, at.y + dim.height, at.z + w);
    }

    static boolean fits(Level level, Slot slot, CommandableGunner unit, CoverConfig.Settings cfg, Set<Entity> ignored,
                        Predicate<AABB> reserved) {
        Vec3 at = slot.at;
        if (!slot.terrain || at.distanceToSqr(unit.position()) > cfg.range() * cfg.range() || !available(level, BlockPos.containing(at))) return false;
        var space = footprint(unit, slot);
        if (reserved.test(space) || !VehicleClearance.clear(level, space)) return false;
        if ((slot.leaning() || slot.prone()) && !level.getEntities(unit, space, other -> other.isAlive() && !ignored.contains(other)
                && (other.isPickable() || other.canBeCollidedWith())).isEmpty()) return false;
        // 卧倒点的整段碰撞已经在 standbyRoom 检查，不再要求这里能站直。
        return slot.proneStandby() || roomAt(level, unit, at, ignored::contains);
    }

    static boolean roomAt(Level level, CommandableGunner unit, Vec3 at, Predicate<Entity> ignored) {
        return bodyClear(level, unit, at) && level.getEntities(unit, body(unit, at),
                e -> e.isAlive() && !ignored.test(e) && (e.isPickable() || e.canBeCollidedWith())).isEmpty();
    }

    static boolean bodyClear(Level level, CommandableGunner unit, Vec3 at) {
        return available(level, BlockPos.containing(at)) && !level.getBlockCollisions(unit, body(unit, at)).iterator().hasNext();
    }

    private static AABB body(Entity unit, Vec3 at) {
        return unit.getDimensions(Pose.STANDING).makeBoundingBox(at).deflate(EPS);
    }

    static boolean near(CommandableGunner unit, Vec3 point) {
        Vec3 delta = unit.position().subtract(point);
        return delta.horizontalDistanceSqr() < .24 * .24 && Math.abs(delta.y) < .13;
    }

    static boolean straight(Level level, Entity unit, Vec3 start, Vec3 end, double limit) {
        return straight(level, unit, start, end, limit, false);
    }

    static boolean straight(Level level, Entity unit, Vec3 start, Vec3 end, double limit, boolean crawl) {
        if (Math.abs(end.y - start.y) > .25 || start.distanceToSqr(end) > limit * limit) return false;
        int steps = Math.max(1, Mth.ceil(start.distanceTo(end) / .32));
        for (int i = 1; i <= steps; i++) {
            Vec3 p = start.lerp(end, i / (double)steps);
            var box = body(unit, p);
            if (crawl) box = box.setMaxY(p.y + .70 - EPS);
            if (!available(level, BlockPos.containing(p)) || level.getBlockCollisions(unit, box).iterator().hasNext()) return false;
            double y = ground(level, p, .24, .06);
            if (!Double.isFinite(y) || Math.abs(y - p.y) > .24) return false;
        }
        return true;
    }

    static Route route(Level level, CommandableGunner unit, Slot slot, double range) {
        var at = slot.at;
        if (!slot.proneStandby()) return walkRoute(level, unit, at, range);
        var from = unit.position();
        // 开阔地跑到标记再趴；低顶只走逐步验过的短直线，不能用趴姿判定生成站立路径。
        if (bodyClear(level, unit, from) && bodyClear(level, unit, at)) {
            var walk = walkRoute(level, unit, at, range);
            if (walk != null) return walk;
        }
        if (straight(level, unit, from, at, 6, true)) return new Route(null, List.of(from, at), true);
        // 普通寻路不一定能识别半砖壕底的梯口，允许走已经核验的出壕路线。
        return at.y > from.y + .75 ? TrenchWork.coverExit(unit, at) : null;
    }

    private static Route walkRoute(Level level, CommandableGunner unit, Vec3 at, double range) {
        Vec3 from = unit.position();
        if (straight(level, unit, from, at, 18)) return new Route(null, List.of(from, at));
        var p = unit.blockPosition();
        var target = BlockPos.containing(at.add(0, EPS, 0));
        // Independent evaluator: reading a hover never assigns or clears a live navigation target.
        var min = new BlockPos(Math.min(p.getX(), target.getX()) - 10, level.getMinBuildHeight(), Math.min(p.getZ(), target.getZ()) - 10);
        var max = new BlockPos(Math.max(p.getX(), target.getX()) + 10, level.getMaxBuildHeight(), Math.max(p.getZ(), target.getZ()) + 10);
        var evaluator = new WalkNodeEvaluator();
        evaluator.setCanPassDoors(true);
        Set<BlockPos> goals = at.y - Math.floor(at.y) > EPS ? Set.of(target, target.above()) : Set.of(target);
        var path = new PathFinder(evaluator, 420).findPath(new PathNavigationRegion(level, min, max), unit, goals,
                (float)(range + 12), 0, 1);
        if (path == null || !path.canReach() || path.getNodeCount() == 0) return null;
        var points = new ArrayList<Vec3>();
        points.add(from);
        for (int i = 1; i < path.getNodeCount(); i++) {
            var node = path.getNode(i);
            var v = new Vec3(node.x + .5, node.y, node.z + .5);
            double y = ground(level, v, .57, .57);
            if (!Double.isFinite(y)) return null;
            points.add(new Vec3(v.x, y, v.z));
        }
        if (!straight(level, unit, points.get(points.size() - 1), at, 1.15)) return null;
        points.add(at);
        return new Route(path, List.copyOf(points));
    }
}

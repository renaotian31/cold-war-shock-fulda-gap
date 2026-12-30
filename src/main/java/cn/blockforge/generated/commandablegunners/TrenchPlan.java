package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** 唯一施工清单：每个预览格都对应原地表、挖方和台阶，不另算一套施工轨迹。 */
public final class TrenchPlan {
    public static final String LANG = "trench.commandable_gunners.";
    public static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK, new ResourceLocation(GeneratedMod.MOD_ID, "trench_protected"));
    public static final TagKey<Block> DIGGABLE = TagKey.create(Registries.BLOCK, new ResourceLocation(GeneratedMod.MOD_ID, "trench_diggable"));
    public static final BlockState SLAB = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    public static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    public enum Problem {
        WATER, LAVA, BEDROCK, PROTECTED, OBSTRUCTION, UNLOADED, GROUND, LADDER, STEP, TOO_SHORT, TOO_LONG,
        TOO_FAR, HAND_GAP, NO_AIM, TOO_CROWDED, NO_RESOURCES, BUSY, CHANGED;
        public String key() { return LANG + "reason." + name().toLowerCase(java.util.Locale.ROOT); }
    }

    public record Column(TrenchGeometry.Cell cell, BlockPos top, double surface, double depth, List<BlockState> original,
                         Direction ladder, Problem problem, boolean doubleLadder) {
        public Column(TrenchGeometry.Cell cell, BlockPos top, double surface, double depth, List<BlockState> original,
                      Direction ladder, Problem problem) {
            this(cell, top, surface, depth, original, ladder, problem, false);
        }
        public int cut() { return Mth.ceil(depth); }
        // 新梯口与壕底共用下半砖，只有扫描到旧式双梯时才保留两格梯子。
        public boolean slab() { return depth % 1 != 0 && !doubleLadder; }
        public BlockPos floor() { return top.below(slab() ? cut() - 1 : cut()); }
        public Vec3 stand() { return Vec3.atBottomCenterOf(floor()).add(0, slab() ? .5 : 1, 0); }
        public BlockPos exit() { return ladder == null ? null : top.relative(ladder).above(); }
        public long key() { return cell.key(); }
        public BlockState cap() { return original.isEmpty() ? null : original.get(0); }
        public BlockState result(int layer) {
            if (slab() && layer == cut() - 1) return SLAB;
            return ladder == null ? Blocks.AIR.defaultBlockState()
                    : Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladder.getOpposite());
        }
        public BlockState upperResult() { return result(0); }
        Column with(Problem issue) { return new Column(cell, top, surface, depth, original, ladder, issue); }
        Column ladder(Direction side) { return new Column(cell, top, surface, depth, original, side, problem); }
    }

    public record Plan(TrenchGeometry.Footprint footprint, List<Column> columns, Map<Long, Column> byCell,
                       List<Problem> problems, int signature) {
        public boolean valid() { return problems.isEmpty() && !columns.isEmpty(); }
        public Column at(double x, double z) { return byCell.get(TrenchGeometry.Cell.key(Mth.floor(x), Mth.floor(z))); }
        public List<Column> exits() { return columns.stream().filter(c -> c.ladder != null).toList(); }
    }

    private TrenchPlan() {}

    public static Plan inspect(Level level, TrenchGeometry.Footprint shape, Predicate<BlockPos> permits) {
        var map = new HashMap<Long, Column>();
        var problems = new LinkedHashSet<Problem>();
        if (shape.path().incomplete()) problems.add(Problem.HAND_GAP);
        if (shape.tooLong()) problems.add(Problem.TOO_LONG);
        if (shape.path().tooShort()) problems.add(Problem.TOO_SHORT);
        var buildings = buildings(level, shape.cells());
        for (var cell : shape.cells()) {
            Column tile = column(level, cell, shape.path().depth());
            if (tile.problem == null) {
                Problem issue = restriction(level, tile, permits, buildings);
                if (issue != null) tile = tile.with(issue);
            }
            map.put(cell.key(), tile);
        }
        var valid = map.values().stream().filter(c -> c.problem == null)
                .sorted(Comparator.comparingDouble((Column c) -> c.cell.along()).thenComparingLong(Column::key)).toList();
        var exits = new HashSet<Long>();
        var landings = new HashSet<BlockPos>();
        Direction preferred = null;
        for (var sample : shape.exits()) {
            var nearby = valid.stream().filter(c -> c.cell.trail() == sample.trail() && Math.abs(c.cell.along() - sample.along()) <= 1.55)
                    .sorted(Comparator.comparingDouble((Column c) -> Math.abs(c.cell.along() - sample.along()))
                            .thenComparingDouble(c -> c.cell.distance()).thenComparingLong(Column::key)).toList();
            Column installed = null;
            // 相邻梯口尽量分置两岸；拐角或某岸受阻时仍允许原来的安全落点。
            search: for (int pass = preferred == null ? 1 : 0; pass < 2; pass++) {
                for (var tile : nearby) {
                    if (exits.contains(tile.key())) continue;
                    for (Direction side : SIDES) {
                        if (pass == 0 && side != preferred) continue;
                        var landing = landing(level, tile.ladder(side), map, permits, buildings);
                        if (landing == null || !landings.add(landing)) continue;
                        installed = tile.ladder(side);
                        break search;
                    }
                }
            }
            if (installed != null) {
                preferred = installed.ladder.getOpposite();
                map.put(installed.key(), installed);
                exits.add(installed.key());
            }
            // 交叉点或紧邻拐角可能共享出口，只要求这一段附近确实有可用的梯子。
            else if (!nearby.isEmpty() && exits.stream().noneMatch(key -> {
                var exit = map.get(key);
                var center = nearby.get(0);
                return exit.stand().distanceToSqr(center.stand()) <= 3.2 * 3.2;
            })) {
                var tile = nearby.get(0);
                if (tile.ladder == null) map.put(tile.key(), tile.with(Problem.LADDER));
            }
        }
        if (!valid.isEmpty() && exits.isEmpty()) problems.add(Problem.LADDER);
        if (!valid.isEmpty() && valid.size() == map.size() && problems.isEmpty()) {
            var reached = walk(map, valid.get(0));
            if (reached.size() != map.size()) {
                for (var tile : valid) if (!reached.containsKey(tile.key())) {
                    var old = map.get(tile.key());
                    if (old.problem == null) map.put(tile.key(), old.with(Problem.STEP));
                }
            }
        }
        var ordered = new ArrayList<Column>(map.size());
        int signature = 31 * shape.path().width() + Double.hashCode(shape.path().depth());
        for (var cell : shape.cells()) {
            var tile = map.get(cell.key());
            ordered.add(tile);
            if (tile.problem != null) problems.add(tile.problem);
            signature = 31 * signature + tile.top.hashCode();
            signature = 31 * signature + (tile.ladder == null ? 0 : 1 + tile.ladder.ordinal());
            for (var state : tile.original()) signature = 31 * signature + Block.getId(state);
        }
        return new Plan(shape, List.copyOf(ordered), Map.copyOf(map), List.copyOf(problems), signature);
    }

    private static Column column(Level level, TrenchGeometry.Cell cell, double depth) {
        var fallback = new BlockPos(cell.x(), Mth.floor(cell.guideY()), cell.z());
        if (!level.hasChunkAt(fallback)) return new Column(cell, fallback, cell.guideY(), depth, List.of(), null, Problem.UNLOADED);
        int peak = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cell.x(), cell.z());
        for (int y = peak - 1; y >= level.getMinBuildHeight(); y--) {
            var pos = new BlockPos(cell.x(), y, cell.z());
            var state = level.getBlockState(pos);
            var collision = state.getCollisionShape(level, pos);
            var fluid = state.getFluidState();
            if (collision.isEmpty() && fluid.isEmpty()) continue;
            double height = collision.isEmpty() ? 0 : collision.max(Direction.Axis.Y);
            if (!fluid.isEmpty()) height = Math.max(height, fluid.getHeight(level, pos));
            var original = new ArrayList<BlockState>(Mth.ceil(depth));
            for (int i = 0; i < Mth.ceil(depth); i++) original.add(level.getBlockState(pos.below(i)));
            return new Column(cell, pos, y + height, depth, List.copyOf(original), null, null);
        }
        return new Column(cell, fallback, cell.guideY(), depth, List.of(), null, Problem.GROUND);
    }

    public static double ground(Level level, Vec3 point) {
        var c = column(level, new TrenchGeometry.Cell(Mth.floor(point.x), Mth.floor(point.z), point.y, 0, 0, 0), 1);
        return c.cap() == null ? Double.NaN : c.surface();
    }

    public static Problem controlProblem(Level level, Vec3 point, Predicate<BlockPos> permits) {
        var c = column(level, new TrenchGeometry.Cell(Mth.floor(point.x), Mth.floor(point.z), point.y, 0, 0, 0), TrenchShapeGenerator.DEPTH);
        if (c.problem != null) return c.problem;
        var problem = restriction(level, c, permits, buildings(level, List.of(c.cell)));
        if (problem != null) return problem;
        return Math.abs(c.surface - point.y) > .12 ? Problem.GROUND : null;
    }

    static Problem restriction(Level level, Column c, Predicate<BlockPos> permits, List<AABB> buildings) {
        BlockPos top = c.top, floor = c.floor();
        if (!level.hasChunkAt(top)) return Problem.UNLOADED;
        BlockPos support = c.slab() ? floor.below() : floor;
        if (support.getY() < level.getMinBuildHeight() || top.getY() + 2 >= level.getMaxBuildHeight()) return Problem.GROUND;
        AABB volume = new AABB(top.below(c.cut() - 1)).expandTowards(0, c.cut() - 1, 0);
        if (buildings.stream().anyMatch(box -> box.intersects(volume)) || !level.getWorldBorder().isWithinBounds(top)) return Problem.PROTECTED;
        for (int i = -1; i <= c.cut(); i++) {
            BlockPos p = top.below(i);
            var state = level.getBlockState(p);
            var fluid = liquid(state);
            if (fluid != null) return fluid;
            if (state.is(Blocks.BEDROCK)) return Problem.BEDROCK;
            if (state.is(PROTECTED) || state.hasBlockEntity() || state.getDestroySpeed(level, p) < 0
                    || i >= 0 && i < c.cut() && !permits.test(p)) return Problem.PROTECTED;
            if (i >= 0 && i < c.cut() && (!diggable(state) || !state.isCollisionShapeFullBlock(level, p))) return Problem.OBSTRUCTION;
        }
        if (!level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)
                || !level.getBlockState(top.above()).getCollisionShape(level, top.above()).isEmpty()) return Problem.GROUND;
        for (Direction side : SIDES) {
            var neighbor = top.relative(side);
            if (!level.hasChunkAt(neighbor)) return Problem.UNLOADED;
            for (int i = 0; i < c.cut(); i++) {
                var fluid = liquid(level.getBlockState(neighbor.below(i)));
                if (fluid != null) return fluid;
            }
        }
        return null;
    }

    static BlockPos landing(Level level, Column tile, Map<Long, Column> footprint, Predicate<BlockPos> permits, List<AABB> buildings) {
        BlockPos landing = tile.exit();
        if (landing == null || !level.hasChunkAt(landing) || footprint.containsKey(TrenchGeometry.Cell.key(landing.getX(), landing.getZ()))) return null;
        var support = landing.below();
        if (!level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)
                || !level.getBlockState(support).isFaceSturdy(level, support, tile.ladder.getOpposite())
                || !permits.test(landing) || level.getBlockState(support).is(PROTECTED)
                || buildings.stream().anyMatch(box -> box.intersects(new AABB(landing).expandTowards(0, 1, 0)))) return null;
        for (int i = 0; i < tile.cut() - (tile.slab() ? 1 : 0); i++) {
            var back = support.below(i);
            if (!level.getBlockState(back).isFaceSturdy(level, back, tile.ladder.getOpposite())) return null;
        }
        for (var p : List.of(landing, landing.above(), tile.top.above(), tile.top.above(2))) {
            var state = level.getBlockState(p);
            if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, p).isEmpty()) return null;
        }
        return landing;
    }

    static Map<Long, Long> walk(Map<Long, Column> tiles, Column from) {
        return walk(tiles, from, null);
    }

    static Map<Long, Long> walk(Map<Long, Column> tiles, Column from, Map<Long, Integer> steps) {
        if (steps != null) steps.put(from.key(), 0);
        var parents = new HashMap<Long, Long>();
        var queue = new ArrayDeque<Column>();
        queue.add(from);
        parents.put(from.key(), from.key());
        while (!queue.isEmpty()) {
            Column current = queue.removeFirst();
            for (Direction d : SIDES) {
                Column next = tiles.get(TrenchGeometry.Cell.key(current.cell.x() + d.getStepX(), current.cell.z() + d.getStepZ()));
                if (next != null && Math.abs(next.top.getY() - current.top.getY()) <= 1 && !parents.containsKey(next.key())) {
                    parents.put(next.key(), current.key());
                    if (steps != null) steps.put(next.key(), steps.get(current.key()) + 1);
                    queue.addLast(next);
                }
            }
        }
        return parents;
    }

    static List<AABB> buildings(Level level, List<TrenchGeometry.Cell> cells) {
        if (cells.isEmpty()) return List.of();
        var first = cells.get(0);
        double x0 = first.x(), x1 = x0, z0 = first.z(), z1 = z0, y0 = first.guideY(), y1 = y0;
        for (var c : cells) {
            x0 = Math.min(x0, c.x()); x1 = Math.max(x1, c.x());
            z0 = Math.min(z0, c.z()); z1 = Math.max(z1, c.z());
            y0 = Math.min(y0, c.guideY()); y1 = Math.max(y1, c.guideY());
        }
        AABB bounds = new AABB(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1).inflate(24, 16, 24);
        return level.getEntitiesOfClass(WallEntity.class, bounds, WallEntity::isAlive).stream()
                .map(WallEntity::placementFootprintBox).toList();
    }

    private static Problem liquid(BlockState state) {
        var fluid = state.getFluidState();
        return fluid.isEmpty() ? null : fluid.is(FluidTags.LAVA) ? Problem.LAVA : Problem.WATER;
    }

    private static boolean diggable(BlockState state) {
        return state.is(DIGGABLE) || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY)
                || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL);
    }
}

package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** 同一条轴向折线在预览和下单时使用同样的铺格规则。 */
public final class BarbedWireLine {
    public static final String LANG = "gui.commandable_gunners.barbed_wire.";
    public static final int LIMIT = 64, MAX_ANCHORS = 17, MAX_CREW = 256, POINTS_PER_CELL = 2;
    private static final ResourceLocation ID = new ResourceLocation("superbwarfare", "barbed_wire");

    public enum Problem {
        OK, AIM, HEIGHT, LONG, UNLOADED, BLOCKED, FLOATING, MISSING, NO_POINTS,
        SELECTION, BUSY, FAR, PROTECTED, ACCESS, OVERLAP, CORNERS, VACANT, CREW_EXCESS, REVIEW_MISSING;
        public String key() {
            String prefix = switch (this) {
                case CREW_EXCESS, REVIEW_MISSING -> DragonTeethLayout.LANG;
                default -> LANG;
            };
            return prefix + name().toLowerCase(Locale.ROOT);
        }
    }

    public record Cell(BlockPos pos, Direction before, Direction after) {
        public Direction along() { return after != null ? after : before != null ? before.getOpposite() : Direction.EAST; }
        public boolean corner() { return before != null && after != null && before.getAxis() != after.getAxis(); }
        BlockState state(Block wire) {
            BlockState state = (corner() ? GeneratedMod.WIRE_CORNER.get() : wire).defaultBlockState();
            var facing = BlockStateProperties.HORIZONTAL_FACING;
            return state.hasProperty(facing) ? state.setValue(facing, along().getClockWise()) : state;
        }
    }

    public record Plan(List<Cell> cells, List<Problem> problems, Problem overall) {
        public int length() { return cells.size(); }
        public int cost(boolean dragon) { return length() * (dragon ? DragonTeethLayout.POINTS : POINTS_PER_CELL); }
        public Problem problem() {
            if (overall != Problem.OK) return overall;
            return problems.stream().filter(p -> p != Problem.OK).findFirst().orElse(Problem.OK);
        }
        public AABB bounds() {
            AABB box = new AABB(cells.get(0).pos());
            for (int i = 1; i < length(); i++) box = box.minmax(new AABB(cells.get(i).pos()));
            return box;
        }
    }

    private BarbedWireLine() {}

    public static Block block() { return ForgeRegistries.BLOCKS.containsKey(ID) ? ForgeRegistries.BLOCKS.getValue(ID) : null; }
    public static Item item() { return ForgeRegistries.ITEMS.containsKey(ID) ? ForgeRegistries.ITEMS.getValue(ID) : null; }

    public static BlockPos snap(BlockPos start, BlockPos end) {
        int dx = end.getX() - start.getX(), dz = end.getZ() - start.getZ();
        if (dx == 0 && dz == 0) return start;
        return Math.abs(dx) >= Math.abs(dz) ? new BlockPos(end.getX(), end.getY(), start.getZ())
                : new BlockPos(start.getX(), end.getY(), end.getZ());
    }

    public static Plan plan(Level level, List<BlockPos> anchors) {
        var points = new ArrayList<BlockPos>();
        Problem overall = block() == null || item() == null ? Problem.MISSING : Problem.OK;
        if (anchors.isEmpty() || anchors.size() > MAX_ANCHORS) return new Plan(List.of(), List.of(), Problem.CORNERS);
        for (var anchor : anchors) if (!level.isInWorldBounds(anchor)) return new Plan(List.of(), List.of(), Problem.UNLOADED);
        points.add(anchors.get(0));
        outer: for (int k = 1; k < anchors.size(); k++) {
            var a = anchors.get(k - 1);
            var b = anchors.get(k);
            int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ();
            int n = Math.abs(dx) + Math.abs(dz);
            if (dx != 0 && dz != 0 || n == 0) { overall = Problem.AIM; break; }
            Direction forward = toward(a, b);
            for (int i = 1; i <= n; i++) {
                if (points.size() >= LIMIT) { overall = Problem.LONG; break outer; }
                var p = points.get(points.size() - 1).relative(forward);
                points.add(p.atY(DefenseTerrain.step(level, p, forward, 1)));
            }
        }
        var cells = new ArrayList<Cell>(points.size());
        var errors = new ArrayList<Problem>(points.size());
        var seen = new HashMap<Long, Integer>();
        AABB box = new AABB(points.get(0));
        for (var p : points) box = box.minmax(new AABB(p));
        var houses = SandbagWall.buildings(level, box);
        for (int i = 0; i < points.size(); i++) {
            var p = points.get(i);
            var before = i == 0 ? null : toward(p, points.get(i - 1));
            var after = i + 1 == points.size() ? null : toward(p, points.get(i + 1));
            cells.add(new Cell(p, before, after));
            var clearance = DefenseTerrain.wireBox(level, p);
            Problem problem = DefenseTerrain.inspect(level, p, (int)clearance.getYsize());
            if (i > 0 && Math.abs(p.getY() - points.get(i - 1).getY()) > 1) problem = Problem.HEIGHT;
            if (problem == Problem.OK && houses.stream().anyMatch(h -> h.intersects(clearance))) problem = Problem.BLOCKED;
            long column = ((long)p.getX() << 32) ^ (p.getZ() & 0xffffffffL);
            var earlier = seen.putIfAbsent(column, i);
            if (earlier != null) { errors.set(earlier, Problem.OVERLAP); problem = Problem.OVERLAP; }
            errors.add(problem);
        }
        return new Plan(List.copyOf(cells), List.copyOf(errors), overall);
    }

    private static Direction toward(BlockPos from, BlockPos to) {
        if (from.getX() != to.getX()) return to.getX() > from.getX() ? Direction.EAST : Direction.WEST;
        return to.getZ() > from.getZ() ? Direction.SOUTH : Direction.NORTH;
    }
    static Problem terrain(Level level, BlockPos pos) {
        if (!SandbagWall.loaded(level, pos) || !SandbagWall.loaded(level, pos.below())) return Problem.UNLOADED;
        if (!level.isEmptyBlock(pos)) return Problem.BLOCKED;
        return SandbagWall.support(level, pos.below()) ? Problem.OK : Problem.FLOATING;
    }
}

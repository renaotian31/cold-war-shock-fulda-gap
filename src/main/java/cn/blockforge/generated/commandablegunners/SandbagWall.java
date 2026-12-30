package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** 客户端和服务端使用同一套吸附、占格和价格规则。 */
public final class SandbagWall {
    public static final String LANG = "gui.commandable_gunners.sandbag_wall.";
    public static final int LIMIT = 64, MAX_CREW = 256, POINTS_PER_CELL = 4;
    private static final ResourceLocation BLOCK_ID = new ResourceLocation("superbwarfare", "sandbag");

    public enum Problem {
        OK, AIM, HEIGHT, LONG, UNLOADED, BLOCKED, FLOATING, MISSING, NO_POINTS, SELECTION, BUSY, FAR, PROTECTED, ACCESS;
        public String key() { return LANG + name().toLowerCase(java.util.Locale.ROOT); }
    }

    public record Layout(BlockPos start, Direction along, int length, List<Integer> heights, AABB bounds) {
        public Direction across() { return along.getClockWise(); }
        public int shownLength() { return Math.min(length, LIMIT); }
        public int cost() { return length * POINTS_PER_CELL; }
        public BlockPos cell(int index, int row, int layer) {
            return start.relative(along, index).relative(across(), row).atY(heights.get(index) + layer);
        }
        public AABB slice(int i) {
            return new AABB(cell(i, 0, 0)).minmax(new AABB(cell(i, 1, 1)));
        }
    }

    private SandbagWall() {}

    public static Block block() {
        return ForgeRegistries.BLOCKS.containsKey(BLOCK_ID) ? ForgeRegistries.BLOCKS.getValue(BLOCK_ID) : null;
    }

    public static Layout layout(Level level, BlockPos start, BlockPos end) {
        int dx = end.getX() - start.getX(), dz = end.getZ() - start.getZ();
        Direction along = Math.abs(dx) >= Math.abs(dz) ? dx < 0 ? Direction.WEST : Direction.EAST
                : dz < 0 ? Direction.NORTH : Direction.SOUTH;
        int length = Math.max(Math.abs(dx), Math.abs(dz)) + 1;
        var heights = new java.util.ArrayList<Integer>();
        var bounds = new AABB(start);
        int y = start.getY();
        for (int i = 0; i < Math.min(length, LIMIT); i++) {
            var p = start.relative(along, i).atY(y);
            if (i > 0) y = DefenseTerrain.step(level, p, along, 2);
            heights.add(y);
            bounds = bounds.minmax(new AABB(p.atY(y))).minmax(new AABB(p.atY(y + 1).relative(along.getClockWise())));
        }
        return new Layout(start, along, length, List.copyOf(heights), bounds);
    }

    public static boolean loaded(Level level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }

    public static boolean support(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.isFaceSturdy(level, pos, Direction.UP);
    }

    static List<AABB> buildings(Level level, AABB bounds) {
        return level.getEntitiesOfClass(WallEntity.class, bounds.inflate(24, 16, 24), WallEntity::isAlive)
                .stream().map(WallEntity::placementFootprintBox).toList();
    }

    public static Problem inspect(Level level, Layout layout) {
        if (block() == null) return Problem.MISSING;
        if (layout.length() > LIMIT) return Problem.LONG;
        var houses = buildings(level, layout.bounds());
        for (int i = 0; i < layout.length(); i++) {
            var slice = layout.slice(i);
            for (var house : houses) if (house.intersects(slice)) return Problem.BLOCKED;
            for (int row = 0; row < 2; row++) {
                var issue = DefenseTerrain.inspect(level, layout.cell(i, row, 0), 2);
                if (issue != BarbedWireLine.Problem.OK) return Problem.valueOf(issue.name());
            }
        }
        return Problem.OK;
    }
}

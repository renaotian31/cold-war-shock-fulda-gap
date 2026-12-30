package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** 华约模型横向占地与碰撞分片共用一套坐标，不再受旧建筑模板尺寸限制。 */
public final class WarsawSite {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Map<String, Layout> LAYOUTS = new HashMap<>();

    private WarsawSite() {}

    private record Layout(List<BlockPos> cells, AABB local) {
        Layout(List<BlockPos> cells) { this(cells, bounds(cells)); }
    }

    private static AABB bounds(List<BlockPos> cells) {
        BlockPos first = cells.get(0);
        int x0 = first.getX(), x1 = x0, y1 = 0, z0 = first.getZ(), z1 = z0;
        for (var p : cells) {
            x0 = Math.min(x0, p.getX()); x1 = Math.max(x1, p.getX());
            z0 = Math.min(z0, p.getZ()); z1 = Math.max(z1, p.getZ());
            y1 = Math.max(y1, p.getY());
        }
        return new AABB(x0, -1, z0, x1 + 1, y1 + 1, z1 + 1);
    }

    public static String layoutKey(String path) {
        if (path.startsWith("unfinished_")) path = path.substring("unfinished_".length());
        return switch (path) {
            case "town_center", "barracks", "stable", "monastery" -> path;
            default -> "";
        };
    }

    private static synchronized Layout layout(String key) {
        if (key.isEmpty()) return null;
        return LAYOUTS.computeIfAbsent(key, path -> new Layout(switch (path) {
            case "town_center" -> NatoCommandSite.offsets(true);
            case "barracks" -> NatoBuildingCollision.Kind.BARRACKS.offsets(true);
            case "stable" -> NatoBuildingCollision.Kind.FACTORY.offsets(true);
            case "monastery" -> NatoBuildingCollision.Kind.POWER.offsets(true);
            default -> throw new IllegalArgumentException(path);
        }));
    }

    public static AABB footprint(String path, BlockPos anchor, AABB fallback) {
        var l = layout(layoutKey(path));
        return l == null ? fallback : l.local.move(anchor);
    }

    /** 先检查整片模型所需的格子，任何一个被占用都不写入半座建筑。 */
    public static boolean canPlace(Level level, BlockPos anchor, String path, Entity ignore, BlockPos extraCell) {
        var l = layout(layoutKey(path));
        if (l == null) return true;
        AABB box = l.local.move(anchor);
        var first = BlockPos.containing(box.minX, box.minY, box.minZ);
        var last = BlockPos.containing(box.maxX - 1, box.maxY - 1, box.maxZ - 1);
        if (!level.isInWorldBounds(first) || !level.isInWorldBounds(last) || !level.hasChunksAt(first, last)
                || !level.getWorldBorder().isWithinBounds(first) || !level.getWorldBorder().isWithinBounds(last)
                || WallEntity.hasPlacementFootprintConflict(level, ignore, box)) return false;
        for (var offset : l.cells) if (!replaceable(level, anchor.offset(offset))) return false;
        return extraCell == null || replaceable(level, anchor.offset(extraCell));
    }

    private static boolean replaceable(Level level, BlockPos p) {
        return level.getBlockEntity(p) == null && level.getBlockState(p).canBeReplaced();
    }

    public static boolean place(Entity site, Entity construction, List<BlockPos> cells,
                                Function<BlockPos, BlockState> states, BlockPos extraCell) {
        var level = site.level();
        var anchor = site.blockPosition();
        if (site.getPersistentData().getBoolean(WarsawBuilding.COLLISION_VERSION)) return true;
        if (!canPlace(level, anchor, NatoBuildingCollision.path(site), construction, extraCell)) return false;
        for (var offset : cells) {
            var pos = anchor.offset(offset);
            var ground = pos.below();
            if (offset.getY() == 0 && level.getBlockState(ground).isAir()) {
                level.setBlock(ground, Blocks.DIRT.defaultBlockState(), FLAGS);
            }
            var next = states.apply(offset);
            if (next != null) level.setBlock(pos, next, FLAGS);
        }
        if (extraCell != null) level.setBlock(anchor.offset(extraCell), states.apply(extraCell), FLAGS);
        site.getPersistentData().putBoolean(WarsawBuilding.COLLISION_VERSION, true);
        return true;
    }
}

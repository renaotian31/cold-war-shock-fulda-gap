package cn.blockforge.generated.commandablegunners;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static cn.blockforge.generated.commandablegunners.NatoBuildingCollision.*;

/** 仅铺设锚点下方的一整层。按地表种类存一份方块状态表，避免拆掉机场留下大坑。 */
public final class AirportFoundation {
    private static final String GROUND = "commandable_gunners_airport_ground";
    private static final int WIDTH = AIRPORT_MAX_X - AIRPORT_MIN_X;
    private static final int AREA = WIDTH * (AIRPORT_NORTH + AIRPORT_SOUTH);
    private static final int LEGACY_WIDTH = 50;
    private static final int LEGACY_NORTH = 67;
    private static final int LEGACY_AREA = LEGACY_WIDTH * (LEGACY_NORTH + 36);

    private AirportFoundation() {}

    static boolean installed(Entity site) {
        return site.getPersistentData().contains(GROUND);
    }

    public static boolean included(Entity site, BlockPos offset) {
        if (offset.getY() != -1 || !installed(site)) return true;
        var cells = site.getPersistentData().getCompound(GROUND).getIntArray("Cells");
        if (cells.length == AREA) return cells[index(offset)] != 0;
        if (cells.length == LEGACY_AREA && offset.getX() >= -25 && offset.getX() < 25
                && offset.getZ() < 36) return cells[legacyIndex(offset)] != 0;
        return false;
    }

    private static int index(BlockPos offset) {
        return (offset.getZ() + AIRPORT_NORTH) * WIDTH + offset.getX() - AIRPORT_MIN_X;
    }

    private static int legacyIndex(BlockPos offset) {
        return (offset.getZ() + LEGACY_NORTH) * LEGACY_WIDTH + offset.getX() + 25;
    }

    public static boolean replaceable(Level level, BlockPos pos, Entity builder) {
        var state = level.getBlockState(pos);
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
                && !state.hasBlockEntity() && level.getBlockEntity(pos) == null && state.getFluidState().isEmpty()
                && !isCell(state) && !NatoCommandSite.isCell(state) && state.getDestroySpeed(level, pos) >= 0
                && (!(builder instanceof Player player) || player.mayBuild() && level.mayInteract(player, pos));
    }

    /** 新建时全部检查完再替换；升级旧机场时，遇到保护方块原样保留。 */
    public static boolean pave(Entity site, Entity builder, boolean fresh) {
        var data = site.getPersistentData();
        if (data.contains(GROUND)) return true;
        Level level = site.level();
        BlockPos origin = site.blockPosition();
        var palette = new ListTag();
        Map<BlockState, Integer> ids = new HashMap<>();
        int[] cells = new int[AREA];
        for (BlockPos offset : Kind.AIRPORT.offsets()) {
            if (offset.getY() != -1) continue;
            BlockPos pos = origin.offset(offset);
            if (!replaceable(level, pos, builder)) {
                if (fresh) return false;
                continue;
            }
            var surface = level.getBlockState(pos);
            // 老存档自动加载时没有玩家确认；不擅自替换人工铺面或机器，原有实体地面仍可承重。
            if (!fresh && !surface.isAir() && !surface.is(BlockTags.DIRT) && !surface.is(BlockTags.SAND)
                    && !surface.is(BlockTags.BASE_STONE_OVERWORLD) && !surface.is(Blocks.GRAVEL)
                    && !surface.is(Blocks.SNOW_BLOCK) && !surface.is(Blocks.CLAY)) continue;
            cells[index(offset)] = ids.computeIfAbsent(surface, state -> {
                palette.add(NbtUtils.writeBlockState(state));
                return palette.size(); // 零表示跳过，不能在拆除时覆盖该格。
            });
        }
        CompoundTag snapshot = new CompoundTag();
        snapshot.put("Palette", palette);
        snapshot.putIntArray("Cells", cells);
        data.put(GROUND, snapshot);
        for (BlockPos offset : Kind.AIRPORT.offsets()) {
            if (offset.getY() == -1 && cells[index(offset)] != 0) {
                level.setBlock(origin.offset(offset), Kind.AIRPORT.stateAt(offset), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        return true;
    }

    public static BlockState original(Entity site, BlockPos pos) {
        var offset = pos.subtract(site.blockPosition());
        if (offset.getY() != -1) return null;
        var saved = site.getPersistentData().getCompound(GROUND);
        var cells = saved.getIntArray("Cells");
        int slot;
        if (cells.length == AREA && offset.getX() >= AIRPORT_MIN_X && offset.getX() < AIRPORT_MAX_X
                && offset.getZ() >= -AIRPORT_NORTH && offset.getZ() < AIRPORT_SOUTH) slot = index(offset);
        else if (cells.length == LEGACY_AREA && offset.getX() >= -25 && offset.getX() < 25
                && offset.getZ() >= -LEGACY_NORTH && offset.getZ() < 36) slot = legacyIndex(offset);
        else return null;
        int id = cells[slot] - 1;
        var palette = saved.getList("Palette", Tag.TAG_COMPOUND);
        if (id < 0 || id >= palette.size()) return null;
        return NbtUtils.readBlockState(site.level().holderLookup(Registries.BLOCK), palette.getCompound(id));
    }

    /** 直接拆除路径不像分批拆除那样调用 structureRemovalReplacement。 */
    public static void restore(Entity site) {
        if (!site.getPersistentData().contains(GROUND)) return;
        for (var offset : Kind.AIRPORT.offsets()) {
            if (offset.getY() != -1) continue;
            var pos = site.blockPosition().offset(offset);
            if (site.level().getBlockState(pos) != Kind.AIRPORT.stateAt(offset)) continue;
            var state = original(site, pos);
            if (state != null) site.level().setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}

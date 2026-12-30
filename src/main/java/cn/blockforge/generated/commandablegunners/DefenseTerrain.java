package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.BarbedWireLine.Problem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;

import java.util.ArrayList;

/** 一格一格取样，坑底不影响后续高度。施工只替换防线本身和其下的空隙。 */
final class DefenseTerrain {
    private static final int QUIET = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private DefenseTerrain() {}

    private static boolean solid(Level level, BlockPos p) {
        return SandbagWall.loaded(level, p) && SandbagWall.support(level, p);
    }
    private static boolean slope(Level level, BlockPos p, Direction forward) {
        if (!solid(level, p) || solid(level, p.above()) || level.getBlockState(p).hasBlockEntity()) return false;
        // 沿行进方向延续的台阶才是坡；孤立方块、横穿路线的薄墙当作障碍。
        return solid(level, p.relative(forward));
    }
    static int step(Level level, BlockPos at, Direction forward, int width) {
        boolean down = true;
        for (int row = 0; row < width; row++) {
            var p = at.relative(forward.getClockWise(), row);
            if (slope(level, p, forward)) return at.getY() + 1;
            if (solid(level, p.below()) || !solid(level, p.below(2))) down = false;
            // 一格深的浅沟也要填平，只有持续降低的地面才下台阶。
            for (int i = 1; down && i <= 4; i++) {
                if (solid(level, p.relative(forward, i).below())) down = false;
            }
        }
        return down ? at.getY() - 1 : at.getY();
    }

    private static boolean replaceable(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0;
    }
    // 返回地基最底部的填充格。直接有支撑时返回施工格本身，不向实心地面以下开挖。
    private static BlockPos bottom(Level level, BlockPos base) {
        var p = base;
        while (p.getY() > level.getMinBuildHeight()) {
            var below = p.below();
            if (SandbagWall.support(level, below)) return p;
            if (!replaceable(level, below) || !level.getBlockState(below).canBeReplaced()) return null;
            p = below;
        }
        return null;
    }
    // 网格与普通双层墙相交时，一起移除其上紧连的一格，避免只挖掉底层。
    static AABB wireBox(Level level, BlockPos base) {
        var box = new AABB(base);
        if (SandbagWall.loaded(level, base) && SandbagWall.loaded(level, base.above())
                && !level.getBlockState(base).canBeReplaced() && !level.isEmptyBlock(base.above())) {
            return box.expandTowards(0, 1, 0);
        }
        return box;
    }
    static Problem inspect(Level level, BlockPos base, int height) {
        if (!SandbagWall.loaded(level, base.below()) || !SandbagWall.loaded(level, base.above(height - 1))) return Problem.UNLOADED;
        for (int i = 0; i < height; i++) if (!replaceable(level, base.above(i))) return Problem.BLOCKED;
        return bottom(level, base) == null ? Problem.FLOATING : Problem.OK;
    }
    private static boolean permitted(ServerPlayer player, BlockPos p, boolean breaking) {
        var level = player.serverLevel();
        if (!level.mayInteract(player, p) || MinecraftForge.EVENT_BUS.post(new TrenchPermissionEvent(player, p))) return false;
        var state = level.getBlockState(p);
        return !breaking || state.isAir() || !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, p, state, player));
    }
    static boolean permittedColumn(ServerPlayer player, BlockPos base, int height, boolean commit) {
        var level = player.serverLevel();
        var low = bottom(level, base);
        if (low == null) return false;
        for (var p = low; p.getY() < base.getY() + height; p = p.above()) {
            if (!permitted(player, p, commit)) return false;
        }
        return true;
    }

    static Problem place(ServerPlayer player, BlockPos pos, BlockState state, boolean upper, boolean wire) {
        var level = player.serverLevel();
        if (!SandbagWall.loaded(level, pos) || !SandbagWall.loaded(level, pos.below())) return Problem.UNLOADED;
        if (!replaceable(level, pos)) return Problem.BLOCKED;
        if (upper && !level.getBlockState(pos.below()).is(state.getBlock())) return Problem.FLOATING;
        var low = upper ? pos : bottom(level, pos);
        if (low == null) return Problem.FLOATING;
        var top = wire && wireBox(level, pos).getYsize() > 1 ? pos.above() : pos;
        if (!replaceable(level, top)) return Problem.BLOCKED;
        var box = new AABB(low).minmax(new AABB(top));
        if (SandbagWall.buildings(level, box).stream().anyMatch(b -> b.intersects(box))) return Problem.BLOCKED;
        if (!level.getEntities((Entity)null, box, e -> e.isAlive() && !e.isSpectator()
                && (e.blocksBuilding || e instanceof LivingEntity)).isEmpty()) return Problem.BUSY;
        for (var p = low; p.getY() <= top.getY(); p = p.above()) {
            if (!permitted(player, p, true)) return Problem.PROTECTED;
        }
        // 填土和上面的设施作为一笔放置操作；事件取消时连同原障碍一起还原。
        var changes = new ArrayList<BlockSnapshot>();
        boolean success = false;
        try {
            for (var p = low; p.getY() <= top.getY(); p = p.above()) {
                var replacement = p.equals(pos) ? state : p.getY() > pos.getY()
                        ? Blocks.AIR.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                if (level.getBlockState(p) == replacement) continue;
                if (!replaceable(level, p)) return Problem.BLOCKED;
                changes.add(BlockSnapshot.create(level.dimension(), level, p, QUIET));
                if (!level.setBlock(p, replacement, QUIET)) return Problem.BLOCKED;
            }
            if (changes.size() == 1 ? ForgeEventFactory.onBlockPlace(player, changes.get(0), Direction.UP)
                    : !changes.isEmpty() && ForgeEventFactory.onMultiBlockPlace(player, changes, Direction.UP)) return Problem.PROTECTED;
            if (level.getBlockState(pos) != state) return Problem.BLOCKED;
            success = true;
        } finally {
            if (!success) for (int i = changes.size() - 1; i >= 0; i--) {
                var s = changes.get(i);
                level.setBlock(s.getPos(), s.getReplacedBlock(), QUIET);
            }
        }
        for (var s : changes) {
            var p = s.getPos();
            level.markAndNotifyBlock(p, level.getChunkAt(p), s.getReplacedBlock(), level.getBlockState(p), Block.UPDATE_ALL, 512);
        }
        return Problem.OK;
    }
}

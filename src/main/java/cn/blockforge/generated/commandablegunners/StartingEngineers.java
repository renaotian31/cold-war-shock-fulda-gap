package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 开局工程兵以玩家本体为中心，不跟随 RTS 镜头或指挥所。 */
final class StartingEngineers {
    private StartingEngineers() {}

    static boolean deployOne(ServerPlayer player, RtsFaction side, int slot) {
        if (side == RtsFaction.NONE) return false;
        EntityType<EngineerUnit> type = (side == RtsFaction.WARSAW
                ? GeneratedMod.SOVIET_ENGINEER : GeneratedMod.US_ENGINEER).get();
        ServerLevel level = player.serverLevel();
        BlockPos origin = player.blockPosition();
        Direction forward = player.getDirection();
        BlockPos preferred = origin.relative(forward, 2).relative(forward.getClockWise(), slot == 0 ? -1 : 1);
        Vec3 pos = safePosition(level, type, preferred);
        if (pos == null) {
            // 平地优先站在玩家前方左右两侧，受阻时从近到远找可站立的空位。
            for (BlockPos feet : BlockPos.withinManhattan(origin, 6, 4, 6)) {
                if (feet.getX() == origin.getX() && feet.getZ() == origin.getZ()) continue;
                pos = safePosition(level, type, feet);
                if (pos != null) break;
            }
        }
        if (pos == null) return false;
        EngineerUnit unit = type.create(level);
        if (unit == null) return false;
        unit.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0F);
        SquadRecruitment.enlistProduced(unit, player.getUUID(), unit.blockPosition(), player.getYRot());
        return level.addFreshEntity(unit);
    }

    private static Vec3 safePosition(ServerLevel level, EntityType<EngineerUnit> type, BlockPos feet) {
        if (!level.hasChunkAt(feet) || level.isOutsideBuildHeight(feet.below())
                || level.isOutsideBuildHeight(feet.above())) return null;
        var ground = level.getBlockState(feet.below());
        if (ground.isAir() || !ground.getFluidState().isEmpty() || NatoCommandSite.isCell(ground)) return null;
        // 使用原版安全下车判定，检查落脚高度、危险方块和头顶空间。
        Vec3 pos = DismountHelper.findSafeDismountLocation(type, level, feet, true);
        if (pos == null) return null;
        AABB space = type.getDimensions().makeBoundingBox(pos);
        if (!level.getWorldBorder().isWithinBounds(space) || level.containsAnyLiquid(space)
                || !level.getEntitiesOfClass(Entity.class, space.inflate(0.35, 0, 0.35),
                        e -> e.isAlive() && e.isPickable()).isEmpty()) {
            return null;
        }
        return pos;
    }
}

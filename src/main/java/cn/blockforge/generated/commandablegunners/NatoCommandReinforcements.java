package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.GeneratedMod.WarsawInfantry;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

/** 两个阵营只在指挥所完工时登记一次，每个没有安全空地的名额留到下次检查。 */
public final class NatoCommandReinforcements {
    // 旧版七个名额含载具，不能把旧存档的进度当作新小队继续发放。
    private static final String LEGACY = "commandable_gunners_nato_command_reinforcements";
    private static final String OWNER = "commandable_gunners:command_squad_owner";
    private static final String DEPLOYED = "commandable_gunners:command_squad_deployed";
    private static final int SIZE = 6;
    private static final int ALL = (1 << SIZE) - 1;

    private NatoCommandReinforcements() {}

    public static void queue(TownCenterEntity site, UUID owner) {
        if (owner == null || !(site.level() instanceof ServerLevel) || !NatoCommandSite.matches(site)) return;
        var data = site.getPersistentData();
        if (data.contains(LEGACY) || data.contains(DEPLOYED)) return;
        data.putInt(DEPLOYED, 0);
        data.putUUID(OWNER, owner);
        deployPending(site);
    }

    static void tick(Entity entity) {
        if (entity instanceof TownCenterEntity site && entity.tickCount % 40 == 0
                && site.getPersistentData().hasUUID(OWNER)) deployPending(site);
    }

    private static List<EntityType<? extends Rifleman>> squad(boolean warsaw) {
        return warsaw ? List.of(GeneratedMod.SOVIET.get(), GeneratedMod.SOVIET.get(),
                WarsawInfantry.AIR_DEFENSE.unit.get(), WarsawInfantry.ANTI_TANK.unit.get(),
                WarsawInfantry.SNIPER.unit.get(), GeneratedMod.SOVIET_MEDIC.get())
                : List.of(GeneratedMod.RIFLEMAN.get(), GeneratedMod.RIFLEMAN.get(),
                GeneratedMod.US_AIR_DEFENSE.get(), GeneratedMod.US_ANTI_TANK.get(),
                GeneratedMod.US_SNIPER.get(), GeneratedMod.US_MEDIC.get());
    }

    private static void deployPending(TownCenterEntity site) {
        var data = site.getPersistentData();
        int deployed = data.getInt(DEPLOYED);
        if (!data.hasUUID(OWNER) || !(site.level() instanceof ServerLevel level)) return;
        UUID owner = data.getUUID(OWNER);
        var squad = squad(WarsawBuilding.isWarsaw(site));
        for (int slot = 0; slot < squad.size(); slot++) {
            int bit = 1 << slot;
            if ((deployed & bit) != 0) continue;
            Rifleman unit = squad.get(slot).create(level);
            if (unit == null || !findPlacement(level, site.blockPosition(), unit, slot)) continue;
            SquadRecruitment.enlistProduced(unit, owner, unit.blockPosition(), unit.getYRot());
            if (level.addFreshEntity(unit)) {
                deployed |= bit;
                data.putInt(DEPLOYED, deployed);
            }
        }
        if (deployed == ALL) data.remove(OWNER);
    }

    private static boolean findPlacement(ServerLevel level, BlockPos anchor, Entity unit, int slot) {
        // 入口外每隔两格站一人，留出正中通道。受阻时沿外墙找空地。
        if (tryColumn(level, anchor, unit, 2 * slot - (SIZE - 1), -13, 180F)) return true;
        for (int radius = 12; radius <= 28; radius++) {
            for (int step = 0; step <= 2 * radius; step++) {
                int along = centeredOffset(step);
                if (tryColumn(level, anchor, unit, along, -radius, 180F)
                        || tryColumn(level, anchor, unit, along, radius, 0F)
                        || (Math.abs(along) < radius && (tryColumn(level, anchor, unit, -radius, along, 90F)
                        || tryColumn(level, anchor, unit, radius, along, -90F)))) return true;
            }
        }
        return false;
    }

    private static int centeredOffset(int step) {
        return ((step + 1) / 2) * (step % 2 == 0 ? -1 : 1);
    }

    private static boolean tryColumn(ServerLevel level, BlockPos anchor, Entity unit, int dx, int dz, float yaw) {
        if (!level.hasChunkAt(anchor.offset(dx, 0, dz))) return false;
        for (int step = 0; step <= 12; step++) {
            BlockPos feet = anchor.offset(dx, centeredOffset(step), dz);
            if (level.isOutsideBuildHeight(feet.below()) || level.isOutsideBuildHeight(feet)) continue;
            var ground = level.getBlockState(feet.below());
            if (!ground.getFluidState().isEmpty() || NatoCommandSite.isCell(ground)
                    || !ground.isFaceSturdy(level, feet.below(), Direction.UP)) continue;
            unit.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, 0F);
            AABB space = unit.getBoundingBox().deflate(0.001);
            if (space.maxY < level.getMaxBuildHeight() && level.getWorldBorder().isWithinBounds(space)
                    && level.noCollision(unit, space) && !level.containsAnyLiquid(space)
                    && level.getEntities(unit, space.inflate(0.35, 0, 0.35), e -> e.isAlive() && e.isPickable()).isEmpty()) return true;
        }
        return false;
    }
}

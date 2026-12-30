package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.pathing.PathNodeSurfaceHelper;

/** 用士兵的身体宽高检查指挥所薄墙，不把门洞或半格地板当成整块墙。 */
final class NatoFootClearance {
    private NatoFootClearance() {}

    static boolean structure(net.minecraft.world.level.block.state.BlockState state) {
        return NatoCommandSite.isCell(state) || NatoBuildingCollision.isCell(state);
    }

    static Vec3 feetOnSurface(Entity unit, Vec3 point) {
        Level level = unit.level();
        BlockPos pos = BlockPos.containing(point);
        if (!level.hasChunkAt(pos) || (!structure(level.getBlockState(pos))
                && !structure(level.getBlockState(pos.below())))) return point;
        double floor = PathNodeSurfaceHelper.getFloorLevel(level, pos, 1);
        return floor >= point.y && floor - pos.getY() <= 0.6D ? new Vec3(point.x, floor, point.z) : point;
    }

    static boolean blocked(Entity unit, Vec3 from, Vec3 to) {
        Level level = unit.level();
        double radius = unit.getBbWidth() * 0.5D;
        double step = Math.min(unit.maxUpStep(), 0.6D);
        double low = Math.min(from.y, to.y);
        double high = Math.max(from.y, to.y);
        // 按台阶行走时先迈上再向前，不能用斜线把低矮的地板边沿判成墙。
        double travelY = high - low <= step + 1.0E-4D ? high : Double.NaN;
        Vec3 a = Double.isNaN(travelY) ? from : new Vec3(from.x, travelY, from.z);
        Vec3 b = Double.isNaN(travelY) ? to : new Vec3(to.x, travelY, to.z);
        int minX = Mth.floor(Math.min(a.x, b.x) - radius), maxX = Mth.floor(Math.max(a.x, b.x) + radius);
        int minZ = Mth.floor(Math.min(a.z, b.z) - radius), maxZ = Mth.floor(Math.max(a.z, b.z) + radius);
        int minY = Mth.floor(low), maxY = Mth.floor(high + unit.getBbHeight());
        var pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            if (!level.hasChunkAt(pos.set(x, minY, z))) continue;
            for (int y = minY; y <= maxY; y++) {
                var state = level.getBlockState(pos.set(x, y, z));
                if (!structure(state)) continue;
                var boxes = NatoCommandSite.isCell(state) ? NatoCommandSite.cellBoxes(state)
                        : NatoBuildingCollision.cellBoxes(state, level, pos);
                for (AABB part : boxes) {
                    double top = y + part.maxY;
                    if (top <= low + step + 1.0E-4D) continue;
                    var wall = new AABB(x + part.minX - radius + 1.0E-4D,
                            y + part.minY - unit.getBbHeight() + 1.0E-4D,
                            z + part.minZ - radius + 1.0E-4D,
                            x + part.maxX + radius - 1.0E-4D, top - 1.0E-4D,
                            z + part.maxZ + radius - 1.0E-4D);
                    if (SquadCombat.intersectsLine(wall, a, b)) return true;
                }
            }
        }
        return false;
    }
}

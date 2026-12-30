package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.block.BarbedWireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 铁丝网没有实体碰撞箱，但整个方块都会伤人。只约束接到施工任务的工兵。 */
final class WireClearance {
    private WireClearance() {}

    // 普通建筑在派工时就记录地基，isBuilding 则要等到工兵站定挥锤后才为真。
    // 重发集合指令不换地基；挖壕换施工列时则会更换 approach。防线由 DefenseWork 自己管理路线。
    static Object approachKey(BaseCombatEntity unit) {
        if (!(unit instanceof EngineerUnit engineer) || unit.level().isClientSide) return null;
        var trench = TrenchWork.constructionApproach(engineer);
        return trench != null ? trench : engineer.buildingSiteKey();
    }

    static boolean active(BaseCombatEntity unit) {
        return unit instanceof EngineerUnit && (DefenseWork.controls(unit) || approachKey(unit) != null);
    }

    static boolean blocked(BaseCombatEntity unit, Vec3 from, Vec3 to) {
        if (!(unit.level() instanceof ServerLevel level) || !active(unit)) return false;
        double r = unit.getBbWidth() * .5 + .06;
        double height = unit.getBbHeight();
        // 向上多留半格，防止跳跃时把网当作可跨过的矮台阶。
        int minY = Mth.floor(Math.min(from.y, to.y) - .5), maxY = Mth.floor(Math.max(from.y, to.y) + height);
        int minX = Mth.floor(Math.min(from.x, to.x) - r), maxX = Mth.floor(Math.max(from.x, to.x) + r);
        int minZ = Mth.floor(Math.min(from.z, to.z) - r), maxZ = Mth.floor(Math.max(from.z, to.z) + r);
        var pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            if (!level.hasChunkAt(pos.set(x, minY, z))) continue;
            for (int y = minY; y <= maxY; y++) {
                pos.set(x, y, z);
                // 直段和本模组的转角都使用 BarbedWireBlock，完工撤单后仍能识别。
                if (!(level.getBlockState(pos).getBlock() instanceof BarbedWireBlock)
                        && !DefenseWork.plannedWire(level, pos)) continue;
                var box = new AABB(x - r, y - height, z - r, x + 1 + r, y + 1.5, z + 1 + r);
                if (box.contains(from)) {
                    // 下单时可能正站在蓝图上。允许从所在格向外退出，但不能沿途钻进下一格。
                    if (!leaving(from, to, x, z, unit.getBbWidth() * .5)) return true;
                } else if (SquadCombat.intersectsLine(box, from, to)) return true;
            }
        }
        return false;
    }

    private static boolean leaving(Vec3 from, Vec3 to, int x, int z, double halfWidth) {
        double dx = to.x - from.x, dz = to.z - from.z;
        if (dx == 0 && dz == 0) return false;
        double ox = from.x - x - .5, oz = from.z - z - .5;
        // 只进入了安全余量时，必须保持至少一个轴的身体仍在网外，不能从角上斜切进去。
        double edge = .5 + halfWidth;
        if (Math.max(Math.abs(ox), Math.abs(oz)) >= edge) {
            return Math.abs(ox) >= edge && ox * dx >= 0 || Math.abs(oz) >= edge && oz * dz >= 0;
        }
        return dx != 0 && ox * dx >= 0 || dz != 0 && oz * dz >= 0;
    }

    static boolean crosses(EngineerUnit unit, Path path) {
        Vec3 from = unit.position();
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Vec3 to = path.getEntityPosAtNode(unit, i);
            if (blocked(unit, from, to)) return true;
            from = to;
        }
        return false;
    }

    // 长途分步导航的临时目标可能恰好落在防线上。先试同侧的平行路线，再交给绕行寻路。
    static BlockPos waypoint(EngineerUnit unit, BlockPos target, BlockPos destination) {
        Vec3 from = unit.position(), goal = Vec3.atBottomCenterOf(destination);
        if (!blocked(unit, from, Vec3.atBottomCenterOf(target))) return target;
        BlockPos best = null;
        double score = Double.POSITIVE_INFINITY;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            var pos = target.offset(x, 0, z);
            Vec3 at = Vec3.atBottomCenterOf(pos);
            if (from.distanceToSqr(at) > 7 * 7 || !unit.level().hasChunkAt(pos) || blocked(unit, at, at)) continue;
            double cost = at.distanceToSqr(goal) + 2 * pos.distSqr(target);
            if (blocked(unit, from, at)) cost += 1000;
            if (cost < score) { best = pos; score = cost; }
        }
        return best;
    }

    // 导航可能抄近路，实际移动还有惯性。危险时只保留安全的横向分量和原来的重力。
    static Vec3 guard(EngineerUnit unit, MoverType type, Vec3 delta) {
        if (type != MoverType.SELF || unit.isPassenger() || delta.horizontalDistanceSqr() < 1.0E-10) return delta;
        Vec3 from = unit.position();
        if (!blocked(unit, from, from.add(delta))) return delta;
        if (delta.x != 0 && !blocked(unit, from, from.add(delta.x, delta.y, 0))) return new Vec3(delta.x, delta.y, 0);
        if (delta.z != 0 && !blocked(unit, from, from.add(0, delta.y, delta.z))) return new Vec3(0, delta.y, delta.z);
        return new Vec3(0, delta.y, 0);
    }
}

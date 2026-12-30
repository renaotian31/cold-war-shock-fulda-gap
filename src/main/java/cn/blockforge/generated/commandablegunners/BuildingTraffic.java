package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 只约束本模组步兵，不改变玩家、车辆和卷帘门的实际碰撞。 */
final class BuildingTraffic {
    private static final AABB COMMAND = bounds(NatoCommandSite.offsets());
    private static final EnumMap<NatoBuildingCollision.Kind, AABB> MODELS = new EnumMap<>(NatoBuildingCollision.Kind.class);
    static {
        for (var kind : NatoBuildingCollision.Kind.values()) MODELS.put(kind, bounds(kind.offsets()));
    }

    private static AABB bounds(List<BlockPos> cells) {
        AABB box = new AABB(cells.get(0));
        for (BlockPos pos : cells) box = box.minmax(new AABB(pos));
        return box;
    }

    private static AABB footprint(WallEntity wall) {
        if (NatoCommandSite.matches(wall)) return COMMAND.move(wall.blockPosition());
        var kind = NatoBuildingCollision.kind(wall);
        if (kind != null) return MODELS.get(kind).move(wall.blockPosition());
        // 城门是道路的一部分，不把城门、城墙、地雷等当作房屋。
        var size = wall.getWallSize();
        if (size.isProductionBuilding() || size.isProductionScaffold() || size.isMysteryShop()
                || size.isTowerFamily() || size.isMine() || size.isMineScaffold() || size.isCrucible()
                || size == WallSize.BUNKER || size == WallSize.MEDIC_TENT || size == WallSize.TENT
                || (size.isUnfinishedBuilding() && !size.isCastleWallScaffold())) {
            return wall.placementFootprintBox();
        }
        return null;
    }

    static void collect(BaseCombatEntity unit, AABB area, List<AABB> result) {
        // 模型可能伸出建筑实体的选取框，按锚点周边查询，再按真实模型范围筛选。
        double radius = unit.getBbWidth() * 0.5D + 0.06D;
        for (WallEntity wall : unit.level().getEntitiesOfClass(WallEntity.class, area.inflate(12), WallEntity::isAlive)) {
            AABB model = footprint(wall);
            if (model == null) continue;
            AABB box = new AABB(model.minX - radius, model.minY - unit.getBbHeight(), model.minZ - radius,
                    model.maxX + radius, model.maxY + 0.1D, model.maxZ + radius);
            if (!box.intersects(area)) continue;
            if (NatoBuildingCollision.kind(wall) != NatoBuildingCollision.Kind.FACTORY) {
                result.add(box);
                continue;
            }
            // 从厂区禁行框的正面留出维修台，侧墙、厂房和后院仍然不能抄近路。
            AABB pad = NatoFactory.SERVICE.move(wall.blockPosition());
            result.add(new AABB(box.minX, box.minY, box.minZ, pad.minX, box.maxY, box.maxZ));
            result.add(new AABB(pad.maxX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
            result.add(new AABB(pad.minX, box.minY, pad.maxZ, pad.maxX, box.maxY, box.maxZ));
        }
    }

    private final BaseCombatEntity unit;
    private final List<AABB> nearby = new ArrayList<>();
    private Vec3 center;
    private long refreshAt;

    BuildingTraffic(BaseCombatEntity unit) { this.unit = unit; }

    private void refresh() {
        long now = unit.level().getGameTime();
        if (center != null && now < refreshAt && center.distanceToSqr(unit.position()) < 9) return;
        center = unit.position();
        refreshAt = now + 8;
        nearby.clear();
        collect(unit, unit.getBoundingBox().inflate(9), nearby);
    }

    AABB current() {
        refresh();
        for (AABB box : nearby) if (box.contains(unit.position())) return box;
        return null;
    }

    boolean enters(Vec3 target) {
        refresh();
        Vec3 from = unit.position();
        for (AABB box : nearby) {
            if (!box.contains(from) && SquadCombat.intersectsLine(box, from, target)) return true;
        }
        return false;
    }

    static boolean preventJump(BaseCombatEntity unit) {
        if (unit.isPassenger() || unit.isInWater() || unit.onClimbable()
                || !(unit.getMoveControl() instanceof FootMoveControl control)) return false;
        if (control.buildings.current() != null) return true;
        BlockPos feet = unit.blockPosition();
        return NatoFootClearance.structure(unit.level().getBlockState(feet))
                || NatoFootClearance.structure(unit.level().getBlockState(feet.below()));
    }

    /** 最后一道检查覆盖转弯惯性、编队挤动和侧移，不截断重力，也不封死出门方向。 */
    static Vec3 guard(BaseCombatEntity unit, MoverType type, Vec3 delta) {
        if (type != MoverType.SELF || unit.level().isClientSide || unit.isPassenger()
                || !(unit.getMoveControl() instanceof FootMoveControl control)) return delta;
        if (control.barracksStep != null) {
            Vec3 step = control.barracksStep;
            return new Vec3(step.x, delta.y, step.z);
        }
        if (unit.isInWater() || unit.onClimbable() || delta.horizontalDistanceSqr() < 1.0E-10D) return delta;
        BuildingTraffic traffic = control.buildings;
        Vec3 from = unit.position();
        if (!traffic.enters(from.add(delta))) return delta;
        if (delta.x != 0 && !traffic.enters(from.add(delta.x, delta.y, 0))) return new Vec3(delta.x, delta.y, 0);
        if (delta.z != 0 && !traffic.enters(from.add(0, delta.y, delta.z))) return new Vec3(0, delta.y, delta.z);
        return new Vec3(0, delta.y, 0);
    }
}

package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 工厂和部署箱用同一套检查：外框只负责找障碍，是否挡车由各部位的碰撞体决定。 */
final class VehiclePlacement {
    private static final double EPS = 0.001;

    enum Problem {
        BOUNDARY("boundary"), GROUND("ground"), BLOCKS("blocks"), LIQUID("liquid"),
        UNIT("unit"), VEHICLE("vehicle"), TYPE("type"), SPAWN("spawn"), CREW("crew");

        final String key;
        Problem(String name) { key = "message.commandable_gunners.vehicle_placement." + name; }
    }

    private VehiclePlacement() {}

    static AABB position(VehicleEntity vehicle, Vec3 surface, float yaw) {
        vehicle.moveTo(surface.x, surface.y, surface.z, yaw, 0);
        AABB bounds = VehicleDeployItem.placementBounds(vehicle);
        if (bounds.minY < surface.y - EPS) {
            vehicle.moveTo(surface.x, surface.y + surface.y - bounds.minY, surface.z, yaw, 0);
            bounds = VehicleDeployItem.placementBounds(vehicle);
        }
        return bounds;
    }

    /** 使用碰撞面的实际高度，允许平整的薄地板、道路和台阶，不把水或细栅栏当作地面。 */
    static double surfaceAt(Level level, BlockPos pos, double x, double z) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return Double.NaN;
        var state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) return Double.NaN;
        double top = Double.NEGATIVE_INFINITY;
        for (AABB local : state.getCollisionShape(level, pos).toAabbs()) {
            AABB solid = local.move(pos);
            if (x - 0.24 >= solid.minX && x + 0.24 <= solid.maxX
                    && z - 0.24 >= solid.minZ && z + 0.24 <= solid.maxZ) {
                top = Math.max(top, solid.maxY);
            }
        }
        return Double.isFinite(top) ? top : Double.NaN;
    }

    static double groundNear(Level level, Vec3 expected) {
        var feet = BlockPos.containing(expected);
        for (BlockPos pos : new BlockPos[] {feet, feet.below()}) {
            double top = surfaceAt(level, pos, expected.x, expected.z);
            if (top >= expected.y - 0.55 && top <= expected.y + 0.25) return top;
        }
        return Double.NaN;
    }

    static Problem obstruction(ServerLevel level, Entity source, VehicleEntity vehicle, AABB bounds,
                               boolean allowOwnFactoryTemplate) {
        var border = level.getWorldBorder();
        if (bounds.minY < level.getMinBuildHeight() || bounds.maxY > level.getMaxBuildHeight()
                || bounds.minX < border.getMinX() || bounds.maxX > border.getMaxX()
                || bounds.minZ < border.getMinZ() || bounds.maxZ > border.getMaxZ()
                || !level.hasChunksAt(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                        BlockPos.containing(bounds.maxX - EPS, bounds.maxY - EPS, bounds.maxZ - EPS))) {
            return Problem.BOUNDARY;
        }
        AABB area = bounds.deflate(EPS);
        if (allowOwnFactoryTemplate && source instanceof WallEntity factory) {
            // 保留原有的超长车型兼容，只豁免本厂模板；外部方块仍正常检查。
            AABB scan = area.inflate(1);
            for (BlockPos pos : cells(scan)) {
                if (!level.hasChunkAt(pos)) continue;
                var state = level.getBlockState(pos);
                if (state.isAir() || NatoBuildingCollision.ownFactoryCell(factory, pos, state)) continue;
                for (AABB local : state.getCollisionShape(level, pos).toAabbs()) {
                    AABB solid = local.move(pos);
                    if (solid.intersects(area) && touches(vehicle, solid)) return Problem.BLOCKS;
                }
            }
        } else {
            for (var shape : level.getBlockCollisions(vehicle, area)) {
                for (AABB solid : shape.toAabbs()) {
                    if (solid.intersects(area) && touches(vehicle, solid)) return Problem.BLOCKS;
                }
            }
        }
        if (level.containsAnyLiquid(area)) {
            for (BlockPos pos : cells(area)) {
                var fluid = level.getFluidState(pos);
                if (!fluid.isEmpty() && touches(vehicle, new AABB(pos).setMaxY(pos.getY() + fluid.getHeight(level, pos)))) {
                    return Problem.LIQUID;
                }
            }
        }
        for (Entity e : level.getEntities(vehicle, area, e -> e != source && e.isAlive() && !e.isSpectator()
                && !(e instanceof VehicleEntity) && (e instanceof LivingEntity || e.canBeCollidedWith() || e.isPickable()))) {
            if (touches(vehicle, e.getBoundingBox())) return Problem.UNIT;
        }
        // 不能只找原版小实体框：附近车辆的车头、车尾或旋翼可能伸进待部署位置。
        for (VehicleEntity other : level.getEntitiesOfClass(VehicleEntity.class, area.inflate(12, 6, 12),
                e -> e != vehicle && !e.isRemoved())) {
            if (VehicleDeployItem.placementBounds(other).intersects(area) && overlap(vehicle, other)) {
                return Problem.VEHICLE;
            }
        }
        return null;
    }

    private static Iterable<BlockPos> cells(AABB area) {
        return BlockPos.betweenClosed(BlockPos.containing(area.minX, area.minY, area.minZ),
                BlockPos.containing(area.maxX, area.maxY, area.maxZ));
    }

    private static boolean touches(VehicleEntity vehicle, AABB obstacle) {
        if (vehicle.getBoundingBox().intersects(obstacle.deflate(EPS))) return true;
        for (var part : vehicle.getOBBs()) {
            if (solid(part) && OBB.isColliding(part.inflate(-EPS), obstacle)) return true;
        }
        return false;
    }

    private static boolean overlap(VehicleEntity vehicle, VehicleEntity other) {
        if (touches(vehicle, other.getBoundingBox()) || touches(other, vehicle.getBoundingBox())) return true;
        for (var part : vehicle.getOBBs()) {
            if (!solid(part)) continue;
            var inset = part.inflate(-EPS);
            for (var otherPart : other.getOBBs()) {
                if (solid(otherPart) && OBB.isColliding(inset, otherPart)) return true;
            }
        }
        return false;
    }

    private static boolean solid(OBB part) {
        var size = part.extents();
        return size.x > EPS && size.y > EPS && size.z > EPS;
    }
}

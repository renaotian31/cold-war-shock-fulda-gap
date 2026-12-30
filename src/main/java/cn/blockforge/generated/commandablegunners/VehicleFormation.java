package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import ydmsama.hundred_years_war.main.entity.utils.MultiSeatVehicle;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.network.packets.MoveCommandPacket;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import ydmsama.hundred_years_war.main.utils.FreecamStateManager;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 预览和实际移动用同一套车位计算。只传锚点和方向，不接受客户端指定的驾驶员名单。 */
public record VehicleFormation(BlockPos anchor, float yaw, boolean queue) {
    public static final int SPACING = 1;

    private static int columns(int count) { return (int) Math.ceil(Math.sqrt(count)); }

    public record Slot(BlockPos block, Vec3 position, Vec3 marker) {
        static Slot at(BlockPos block) {
            Vec3 center = Vec3.atBottomCenterOf(block);
            return new Slot(block, center, center);
        }
    }

    public record FootSlot(Vec3 position, double lateral, double trail, boolean usable) {}
    public record Layout(Map<BaseCombatEntity, Slot> slots, Map<BaseCombatEntity, FootSlot> infantry) {}
    private record VehicleStart(BaseCombatEntity driver, Vec3 position, GroundVehicleRoute.Hull hull) {}
    static final double FOOT_GAP = 1.4;

    public static boolean foot(Entity entity) {
        return entity instanceof BaseCombatEntity unit && unit.isAlive() && !unit.isPassenger()
                && !(unit instanceof MultiSeatVehicle) && !unit.isArmyRecallFrozen();
    }
    private record Row(List<VehicleStart> drivers, double width, double along) {}

    static void register(SimpleChannel channel) {
        channel.messageBuilder(VehicleFormation.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder((cmd, buf) -> buf.writeBlockPos(cmd.anchor).writeFloat(cmd.yaw).writeBoolean(cmd.queue))
                .decoder(buf -> new VehicleFormation(buf.readBlockPos(), buf.readFloat(), buf.readBoolean()))
                .consumerMainThread((cmd, ctx) -> cmd.apply(ctx.get().getSender())).add();
    }

    public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }

    public static boolean groundDriver(Entity unit) {
        var vehicle = GroundVehicleOperator.vehicleOf(unit);
        return vehicle != null && GroundVehicleOperator.isDriverGroundVehicle(vehicle) && unit.isAlive();
    }

    private static Vec3 startOf(BaseCombatEntity driver, boolean queue) {
        if (queue) {
            GroundWaypoint last = null;
            var current = driver.getCurrentCommandedGoal();
            if (current != null && current.goal instanceof GroundWaypoint leg && leg.driving()) last = leg;
            for (var order : driver.getGoalQueue()) {
                if (order.goal instanceof GroundWaypoint leg && leg.driving()) last = leg;
            }
            if (last != null) return last.center();
            if (current != null && GroundVehicleOperator.isGroundMoveOrder(current.goal)) {
                Vec3 point = GroundVehicleOperator.commandedDrivePoint(driver, () -> false);
                if (point != null) return point;
            }
        }
        var vehicle = GroundVehicleOperator.vehicleOf(driver);
        return SableEntityRotationCompat.getEntityWorldPosition(vehicle == null ? driver : vehicle);
    }

    public static float defaultYaw(List<BaseCombatEntity> drivers, Level level, BlockPos anchor, boolean queue) {
        if (drivers.isEmpty()) return 0;
        Vec3 start = Vec3.ZERO;
        for (var driver : drivers) start = start.add(startOf(driver, queue));
        Vec3 end = SableEntityRotationCompat.projectCommandPositionToWorld(level, Vec3.atBottomCenterOf(anchor));
        Vec3 travel = end.subtract(start.scale(1.0 / drivers.size()));
        if (travel.horizontalDistanceSqr() >= 0.25) return SableEntityRotationCompat.horizontalDirectionToYaw(travel);
        var first = drivers.stream().min(Comparator.comparing(BaseCombatEntity::getUUID)).orElseThrow();
        var vehicle = GroundVehicleOperator.vehicleOf(first);
        return vehicle == null ? first.getYRot() : vehicle.getYRot();
    }

    public static Layout layout(List<BaseCombatEntity> units, Level level, BlockPos anchor, float yaw, boolean queue) {
        var drivers = new ArrayList<VehicleStart>();
        for (var unit : units.stream().distinct().toList()) {
            if (!groundDriver(unit)) continue;
            var vehicle = GroundVehicleOperator.vehicleOf(unit);
            drivers.add(new VehicleStart(unit, startOf(unit, queue), VehicleClearance.hull(vehicle)));
        }
        int count = drivers.size();
        if (count == 0) return new Layout(Map.of(), Map.of());
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        var leftToRight = Comparator.comparingDouble((VehicleStart v) -> v.position.dot(side))
                .thenComparing(v -> v.driver.getUUID());
        // 同一排按出发位置从左到右分配，减少车辆交叉换位。
        drivers.sort(Comparator.comparingDouble((VehicleStart v) -> v.position.dot(forward)).reversed()
                .thenComparing(leftToRight));
        int columns = columns(count);
        var rows = new ArrayList<Row>();
        double front = 0, sum = 0;
        for (int first = 0; first < count; first += columns) {
            var row = drivers.subList(first, Math.min(first + columns, count));
            row.sort(leftToRight);
            double width = 0, depth = 0;
            for (var driver : row) {
                width += driver.hull.halfW() * 2;
                depth = Math.max(depth, driver.hull.halfL() * 2);
            }
            double along = front - depth * 0.5;
            rows.add(new Row(row, width + SPACING * (row.size() - 1), along));
            sum += along * row.size();
            front -= depth + SPACING;
        }

        Vec3 center = Vec3.atBottomCenterOf(anchor);
        float localYaw = SableEntityRotationCompat.projectWorldYawToLocal(level, center, yaw);
        Vec3 localForward = Vec3.directionFromRotation(0, localYaw);
        Vec3 localSide = new Vec3(localForward.z, 0, -localForward.x);
        // 用所有车位中心的平均位置对准目的地，末排少车时也不偏向一侧。
        double middle = sum / count;
        var result = new LinkedHashMap<BaseCombatEntity, Slot>();
        var parking = new ArrayList<GroundVehicleRoute.Footprint>();
        for (var row : rows) {
            Vec3 rowCenter = center.add(localForward.scale(row.along - middle));
            double left = -row.width * 0.5;
            for (var driver : row.drivers) {
                var hull = driver.hull;
                Vec3 marker = rowCenter.add(localSide.scale(left + hull.halfW()));
                // 落点给驾驶系统用车身原点，箭头则画在实际碰撞箱的中心。
                Vec3 position = marker.subtract(localSide.scale(hull.side())).subtract(localForward.scale(hull.length()));
                Slot slot = surface(level, position, marker);
                if (slot != null) {
                    result.put(driver.driver, slot);
                    parking.add(new GroundVehicleRoute.Footprint(marker.x, marker.z, slot.marker.y + hull.bottom(),
                            slot.marker.y + hull.top(), localForward.x, localForward.z, hull.halfW(), hull.halfL()));
                }
                left += hull.halfW() * 2 + SPACING;
            }
        }
        Vec3 back = center.add(localForward.scale(front + SPACING - middle));
        var infantry = new ArrayList<>(units.stream().filter(VehicleFormation::foot).distinct().toList());
        infantry.sort(Comparator.comparingDouble((BaseCombatEntity u) -> u.position().dot(localForward)).reversed()
                .thenComparing(BaseCombatEntity::getUUID));
        var footSlots = new LinkedHashMap<BaseCombatEntity, FootSlot>();
        var reserved = new ArrayList<AABB>();
        int width = Math.max(2, columns(infantry.size()));
        // 一次采样，整片预览使用同一份实车碰撞数据。空地时按人分配，受阻则尝试向外和向后调整。
        double reach = 10 + width * FOOT_GAP + infantry.size() / width * FOOT_GAP;
        var live = infantry.isEmpty() ? List.<GroundVehicleRoute.Footprint>of()
                : VehicleClearance.around(level, new AABB(back, back).inflate(reach, 7, reach), null);
        for (int first = 0; first < infantry.size(); first += width) {
            var row = infantry.subList(first, Math.min(first + width, infantry.size()));
            row.sort(Comparator.comparingDouble((BaseCombatEntity u) -> u.position().dot(localSide))
                    .thenComparing(BaseCombatEntity::getUUID));
            for (int i = 0; i < row.size(); i++) {
                var unit = row.get(i);
                double lateral = (i - (row.size() - 1) * .5) * FOOT_GAP;
                double trail = 1.35 + first / width * FOOT_GAP;
                Vec3 nominal = back.add(localSide.scale(lateral)).subtract(localForward.scale(trail));
                FootSlot found = null;
                if (!result.isEmpty()) for (int j = 0; j <= 2 && found == null; j++) {
                    for (double shift : new double[]{0, FOOT_GAP, -FOOT_GAP, 2 * FOOT_GAP, -2 * FOOT_GAP}) {
                        Vec3 probe = nominal.add(localSide.scale(shift)).subtract(localForward.scale(j * FOOT_GAP));
                        Vec3 at = footSurface(unit, probe, 2, live);
                        if (at == null) continue;
                        AABB body = footBody(unit, at);
                        if (!VehicleClearance.clear(parking, body, .4) || reserved.stream().anyMatch(body::intersects)) continue;
                        reserved.add(body.inflate(.20, 0, .20));
                        found = new FootSlot(at, lateral + shift, trail + j * FOOT_GAP, true);
                        break;
                    }
                }
                footSlots.put(unit, found == null ? new FootSlot(nominal, lateral, trail, false) : found);
            }
        }
        return new Layout(result, footSlots);
    }

    static AABB footBody(BaseCombatEntity unit, Vec3 at) {
        return unit.getDimensions(Pose.STANDING).makeBoundingBox(at).deflate(.002);
    }

    static Vec3 footSurface(BaseCombatEntity unit, Vec3 probe, double vertical, List<GroundVehicleRoute.Footprint> live) {
        var level = unit.level();
        var slot = surface(level, probe, probe);
        if (slot == null || Math.abs(slot.position.y - probe.y) > vertical) return null;
        AABB body = footBody(unit, slot.position);
        if (!level.getWorldBorder().isWithinBounds(body)
                || level.getBlockCollisions(unit, body).iterator().hasNext()
                || !VehicleClearance.clear(live, body, .24)) return null;
        return slot.position;
    }

    private static Slot surface(Level level, Vec3 position, Vec3 marker) {
        BlockPos point = BlockPos.containing(position);
        BlockPos center = BlockPos.containing(marker);
        if (!level.hasChunkAt(point) || !level.hasChunkAt(center) || !level.getWorldBorder().isWithinBounds(point)
                || !level.getWorldBorder().isWithinBounds(center)) return null;
        // 半砖、楼梯在本格内可站立；普通整方块的顶面在上一格。
        for (int i = 0; i <= 8; i++) {
            int dy = i % 2 == 0 ? i / 2 : -(i + 1) / 2;
            BlockPos support = center.offset(0, dy, 0);
            BlockPos above = support.above();
            if (!level.isInWorldBounds(support) || !level.isInWorldBounds(above)
                    || !level.getBlockState(above).getCollisionShape(level, above).isEmpty()) continue;
            double x = marker.x - support.getX(), z = marker.z - support.getZ();
            double top = 0;
            for (var box : level.getBlockState(support).getCollisionShape(level, support).toAabbs()) {
                if (x >= box.minX && x < box.maxX && z >= box.minZ && z < box.maxZ) top = Math.max(top, box.maxY);
            }
            if (top <= 0 || top > 1 || !level.getFluidState(above).isEmpty()) continue;
            double y = support.getY() + top;
            var block = point.atY(Mth.floor(y));
            return new Slot(block, new Vec3(position.x, y, position.z), new Vec3(marker.x, y, marker.z));
        }
        return null;
    }

    private void apply(ServerPlayer player) {
        if (player == null || player.isSpectator() || !player.isAlive() || !Float.isFinite(yaw)
                || !FreecamStateManager.isPlayerInFreecam(player)) return;
        var level = player.serverLevel();
        if (!level.isInWorldBounds(anchor) || !level.hasChunkAt(anchor) || !level.getWorldBorder().isWithinBounds(anchor)) return;
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        var units = selection.getEntities().stream().filter(unit -> RtsOrders.allowed(player, unit)).distinct().toList();
        if (units.stream().noneMatch(VehicleFormation::groundDriver)) return;
        RtsOrders.formation(player, units, anchor, Mth.wrapDegrees(yaw), queue, () -> moveFoot(player, anchor, queue));
    }

    static void moveFoot(ServerPlayer player, BlockPos point, boolean queue) {
        // 用目标格直接下令，不能把半砖所在格再次向上偏移。
        var hit = BlockHitResult.miss(Vec3.atBottomCenterOf(point), Direction.UP, point);
        MoveCommandPacket.handlePacket(player, new MoveCommandPacket(hit, queue, false, "loose"));
    }
}

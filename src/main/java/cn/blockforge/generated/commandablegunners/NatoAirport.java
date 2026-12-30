package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** 复用固定翼部署箱的实体和图标，队列只接受北约机场的三个机型。 */
public final class NatoAirport {
    public static final String SOURCE = "archery_range";
    private record Order(NatoFactoryRoster.Vehicle vehicle, int research) {
        Order(NatoJet jet, int research, int seconds, int cost) {
            this(new NatoFactoryRoster.Vehicle(jet.itemPath, jet.type.toString(), seconds, cost), research);
        }
    }
    private static final List<Order> ORDERS = List.of(
            new Order(NatoJet.A10, 0, 60, 18),
            new Order(NatoJet.F14, 1, 75, 22),
            new Order(NatoJet.F16C, 2, 90, 26));

    private NatoAirport() {}

    public static boolean matches(WallEntity site) {
        return NatoBuildingCollision.kind(site) == NatoBuildingCollision.Kind.AIRPORT && !WarsawBuilding.isWarsaw(site);
    }

    public static void appendRows(List<ModBalance.UnitRow> rows) {
        NatoFactoryRoster.appendRows(rows, ORDERS.stream().map(Order::vehicle).toList(), SOURCE);
    }

    private static Order order(String id) {
        for (var order : ORDERS) if (order.vehicle.entityId().equals(id)) return order;
        return null;
    }

    public static boolean isJetRow(String id) { return order(id) != null; }

    private static Order order(UnitProduction entry) {
        return entry != null && entry.building() == UnitProduction.Building.ARCHERY_RANGE ? order(entry.entityId()) : null;
    }

    static NatoFactoryRoster.Vehicle vehicle(UnitProduction entry) {
        var order = order(entry);
        return order == null ? null : order.vehicle;
    }

    public static UnitProduction[] menu(UnitProduction[] source) {
        // 保留旧目录编号，但不显示旧靶场兵种。
        return Arrays.stream(source).filter(entry -> vehicle(entry) != null).toArray(UnitProduction[]::new);
    }

    public static boolean accepts(WallEntity site, UnitProduction entry) {
        return vehicle(entry) != null && matches(site);
    }

    public static String lockHint(WallEntity site, UnitProduction entry) {
        var order = order(entry);
        if (order == null || !matches(site)) return null;
        return lockHint(site, entry, order);
    }

    private static String lockHint(WallEntity site, UnitProduction entry, Order order) {
        int required = order.research;
        if (required > 0 && RtsCapacity.completedResearchLevel(site) < required) {
            return RtsResearch.KEY + ".requires_" + required;
        }
        if (entry.entityType().isEmpty()) return "message.commandable_gunners.vehicle_placement.type";
        return null;
    }

    public static boolean unlocked(WallEntity site, UnitProduction entry) {
        var order = order(entry);
        return order != null && matches(site) && lockHint(site, entry, order) == null
                && !HelipadBindings.occupied(site) && !RtsCapacity.vehicleLocked(site);
    }

    /** 36R 入口横线中心。机场模型和铺装都沿世界负 Z 轴，不随放置者转向。 */
    public static Vec3 spawn(BlockPos anchor) {
        double middle = (NatoBuildingCollision.AIRPORT_MIN_X + NatoBuildingCollision.AIRPORT_MAX_X) * 0.5;
        return new Vec3(anchor.getX() + middle, anchor.getY(), anchor.getZ() - 5.98);
    }

    public static boolean produce(WallEntity site, UnitProduction entry) {
        if (!(site.level() instanceof ServerLevel level) || !site.isAlive() || !unlocked(site, entry)) return false;
        var pos = spawn(site.blockPosition());
        // 偶数格宽的跑道中心正好是两块地板的接缝，检查两侧，不取整到某一格中心。
        var floor = BlockPos.containing(pos).below();
        for (var cell : new BlockPos[]{floor.west(), floor}) {
            if (!level.hasChunkAt(cell) || level.getBlockState(cell) != NatoBuildingCollision.Kind.AIRPORT.stateAt(cell.subtract(site.blockPosition()))) {
                return NatoFactory.blocked(level, site, VehiclePlacement.Problem.GROUND);
            }
        }
        var type = entry.entityType().orElse(null);
        if (type == null || !(type.create(level) instanceof VehicleEntity aircraft)) {
            return NatoFactory.blocked(level, site, VehiclePlacement.Problem.TYPE);
        }
        var bounds = VehiclePlacement.position(aircraft, pos, 180F);
        var problem = VehiclePlacement.obstruction(level, site, aircraft, bounds, false);
        if (problem != null) return NatoFactory.blocked(level, site, problem);

        VehicleDeployItem.applyFactionAppearance(aircraft);
        FactionTags.copyData(site, aircraft);
        var owner = FactionTags.ownerUuidOf(site);
        if (owner != null) aircraft.setLastDriverUUID(owner.toString());
        if (!VehicleCrew.deliverNatoJet(level, aircraft, unit -> {
            SquadRecruitment.enlistProduced(unit, owner, aircraft.blockPosition(), aircraft.getYRot());
            FactionTags.copyData(site, unit);
        })) return NatoFactory.blocked(level, site, VehiclePlacement.Problem.CREW);
        if (aircraft.hasEnergyStorage() && aircraft.getEnergy() <= 0) aircraft.setEnergy(aircraft.getMaxEnergy());
        RtsCapacity.registerVehicle(site, aircraft);
        // 只绑定成功交付的飞机，跑道阻塞或机组生成失败时可继续重试。
        HelipadBindings.bind(level, site, aircraft);
        return true;
    }
}

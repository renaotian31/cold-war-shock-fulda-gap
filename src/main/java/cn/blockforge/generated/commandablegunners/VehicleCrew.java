package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/** 只对卓越前线实际部署的新车配员，不在每次读档或驾驶员离开时补人。 */
public final class VehicleCrew {
    private static final String OPERATOR = "commandable_gunners:deployed_by";
    static final String DEPLOYMENT_OWNER = "commandable_gunners:deployment_owner";
    private static final String WARSAW = "commandable_gunners:warsaw_crew";
    private static final String ISSUED = "commandable_gunners:crew_issued";

    private VehicleCrew() {}

    static boolean crewIssued(VehicleEntity vehicle) { return vehicle.getPersistentData().getBoolean(ISSUED); }

    public static void remember(BlockEntity source, Player player) {
        if (source == null || player.isSpectator()) return;
        source.getPersistentData().putUUID(OPERATOR, player.getUUID());
        source.setChanged();
    }

    static void markDirectDeployment(VehicleEntity vehicle, Player player, boolean warsaw) {
        vehicle.getPersistentData().putUUID(OPERATOR, player.getUUID());
        // OPERATOR 首次配员后会清除；空车也要能核实原部署者，不能依赖临时的上任驾驶员。
        vehicle.getPersistentData().putUUID(DEPLOYMENT_OWNER, player.getUUID());
        if (warsaw) vehicle.getPersistentData().putBoolean(WARSAW, true);
    }

    static void onDeployment(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof VehicleEntity vehicle)
                || vehicle.getPersistentData().getBoolean(ISSUED) || vehicle.getPersistentData().hasUUID(OPERATOR)
                || !level.hasChunkAt(vehicle.blockPosition())) return;
        // 两种箱子在移除方块前生成载具；红石部署器则在自己的上一格出车。
        var pos = vehicle.blockPosition();
        BlockEntity source = level.getBlockEntity(pos);
        boolean container = source != null && source.getPersistentData().hasUUID(OPERATOR);
        if (!container) {
            if (!level.getBlockState(pos.below()).getOptionalValue(BlockStateProperties.TRIGGERED).orElse(false)) return;
            source = level.getBlockEntity(pos.below());
            if (source == null || !source.getPersistentData().hasUUID(OPERATOR)) return;
        }
        // 读取箱子实际写出的数据，不依赖不同版本的方块实体字段；幸运箱不预设型号。
        var saved = source.saveWithoutMetadata();
        if (container && !saved.getBoolean("Opened")) return;
        String model = saved.getString("EntityType");
        if ((!container || !model.isEmpty()) && !model.equals(EntityType.getKey(vehicle.getType()).toString())) return;
        vehicle.getPersistentData().putUUID(OPERATOR, source.getPersistentData().getUUID(OPERATOR));
    }

    /** 首次 travel 后地面载具才有发动机对象，此时再沿用正常的上车及补给流程。 */
    public static void onFirstTick(VehicleEntity vehicle) {
        var data = vehicle.getPersistentData();
        if (!data.hasUUID(OPERATOR) || !(vehicle.level() instanceof ServerLevel level)) return;
        Player owner = level.getPlayerByUUID(data.getUUID(OPERATOR));
        data.remove(OPERATOR);
        if (data.getBoolean(ISSUED) || owner == null || owner.isSpectator() || !vehicle.isAlive()
                || vehicle.getMaxPassengers() < 1 || !GroundVehicleOperator.canAccessVehicle(owner.getUUID(), vehicle)) return;

        EntityType<VehicleDriver> type;
        boolean helicopter = PilotAircraftControl.isHelicopter(vehicle);
        boolean warsaw = data.getBoolean(WARSAW);
        if (helicopter) type = (warsaw ? GeneratedMod.Pilot.SOVIET_HELICOPTER : GeneratedMod.Pilot.US_HELICOPTER).unit.get();
        else if (PilotAircraftControl.isFixedWing(vehicle)) type = (warsaw ? GeneratedMod.Pilot.SOVIET_FIXED_WING : GeneratedMod.Pilot.US_FIXED_WING).unit.get();
        else if (GroundVehicleOperator.isDriverGroundVehicle(vehicle)) type = (warsaw ? GeneratedMod.SOVIET_DRIVER : GeneratedMod.VEHICLE_DRIVER).get();
        else return;

        data.putBoolean(ISSUED, true);
        crew(vehicle, type, helicopter, unit -> unit.enlist(owner, vehicle.blockPosition()), true);
    }

    /** 复用部署配员，等驾驶员和应配的炮手坐好后才交付工厂订单。 */
    static boolean deliverGroundVehicle(ServerLevel level, VehicleEntity vehicle, Consumer<VehicleDriver> enlist) {
        return deliverGroundVehicle(level, vehicle, false, enlist);
    }

    static boolean deliverGroundVehicle(ServerLevel level, VehicleEntity vehicle, boolean warsaw, Consumer<VehicleDriver> enlist) {
        var driver = warsaw ? GeneratedMod.SOVIET_DRIVER.get() : GeneratedMod.VEHICLE_DRIVER.get();
        return GroundVehicleOperator.isDriverGroundVehicle(vehicle) && deliver(level, vehicle, driver, false, enlist);
    }

    static boolean deliverNatoJet(ServerLevel level, VehicleEntity vehicle, Consumer<VehicleDriver> enlist) {
        return deliver(level, vehicle, GeneratedMod.Pilot.US_FIXED_WING.unit.get(), false, enlist);
    }

    static boolean deliverHelicopter(ServerLevel level, VehicleEntity vehicle, boolean warsaw, Consumer<VehicleDriver> enlist) {
        var pilot = warsaw ? GeneratedMod.Pilot.SOVIET_HELICOPTER : GeneratedMod.Pilot.US_HELICOPTER;
        return deliver(level, vehicle, pilot.unit.get(), true, enlist);
    }

    private static boolean deliver(ServerLevel level, VehicleEntity vehicle, EntityType<VehicleDriver> driver,
                                   boolean helicopter, Consumer<VehicleDriver> enlist) {
        if (!crew(vehicle, driver, helicopter, enlist, false)) return false;
        vehicle.getPersistentData().putBoolean(ISSUED, true);
        if (!level.addFreshEntity(vehicle)) return false;
        for (Entity unit : vehicle.getPassengers()) {
            if (!level.addFreshEntity(unit)) {
                for (Entity passenger : vehicle.getPassengers()) passenger.discard();
                vehicle.discard();
                return false;
            }
        }
        return true;
    }

    private static boolean crew(VehicleEntity vehicle, EntityType<VehicleDriver> type, boolean helicopter,
                                Consumer<VehicleDriver> enlist, boolean alreadySpawned) {
        if (vehicle.getNthEntity(0) == null && !board(vehicle, type, 0, enlist, alreadySpawned)) return false;
        if (!(vehicle.getNthEntity(0) instanceof VehicleDriver captain) || captain.getType() != type) return false;
        int copilot = helicopter ? copilotSeat(vehicle) : -1;
        int gunner = gunnerSeat(vehicle, copilot);
        if (copilot > 0) board(vehicle, type, copilot, enlist, alreadySpawned);
        return gunner <= 0 || vehicle.getNthEntity(gunner) != null || board(vehicle, type, gunner, enlist, alreadySpawned);
    }

    /** 卸客时按实际座位和机组身份判断，不依赖乘员列表里的先后顺序。 */
    public static boolean isRotorCrew(VehicleEntity vehicle, Entity rider) {
        if (!PilotAircraftControl.isHelicopter(vehicle) || rider.getVehicle() != vehicle) return false;
        int seat = vehicle.getSeatIndex(rider);
        return rider instanceof VehicleDriver || seat == 0 || seat > 0 && seat == copilotSeat(vehicle);
    }

    private static int copilotSeat(VehicleEntity vehicle) {
        var primary = vehicle.getSeat(0);
        if (primary == null) return -1;
        for (int i = 1; i < vehicle.getMaxPassengers(); i++) {
            var seat = vehicle.getSeat(i);
            if (seat == null) continue;
            if ("Pilot".equalsIgnoreCase(seat.pose) || "Copilot".equalsIgnoreCase(seat.pose)) return i;
        }
        // 原版 AH-6 的并排前座和米-28 的前舱都没标 Pilot，后排与侧向载员座不算副驾。
        if (vehicle.getMaxPassengers() < 2) return -1;
        var second = vehicle.getSeat(1);
        if (second == null || Math.abs(second.getOrientation()) > 15) return -1;
        var delta = second.getPosition().subtract(primary.getPosition());
        boolean sideBySide = Math.abs(delta.x) > 0.15 && Math.abs(delta.x) <= 1.8
                && Math.abs(delta.z) <= 0.4 && Math.abs(delta.y) <= 0.45;
        boolean tandem = Math.abs(delta.x) <= 0.45 && delta.z > 0.4 && delta.z <= 2.5 && Math.abs(delta.y) <= 1;
        return sideBySide || tandem ? 1 : -1;
    }

    private static int gunnerSeat(VehicleEntity vehicle, int copilot) {
        int turret = vehicle.hasTurret() ? vehicle.getTurretControllerIndex() : -1;
        int station = vehicle.hasPassengerWeaponStation() ? vehicle.getPassengerWeaponStationControllerIndex() : -1;
        if (turret > 0 && turret != copilot && MountedHands.hasSeatWeapon(vehicle, turret)) return turret;
        if (station > 0 && station != copilot && MountedHands.hasSeatWeapon(vehicle, station)) return station;
        // 炮艇机等没有旋转炮塔，但有独立的机载武器席。地面载员舱的射击孔不算炮手座。
        if (PilotAircraftControl.isAircraft(vehicle)) {
            for (int i = 1; i < vehicle.getMaxPassengers(); i++) {
                if (i != copilot && MountedHands.hasSeatWeapon(vehicle, i)) return i;
            }
        }
        return -1;
    }

    private static boolean board(VehicleEntity vehicle, EntityType<VehicleDriver> type, int seat,
                                 Consumer<VehicleDriver> enlist, boolean alreadySpawned) {
        if (vehicle.getNthEntity(seat) != null) return false;
        ServerLevel level = (ServerLevel) vehicle.level();
        VehicleDriver unit = type.create(level);
        if (unit == null) return false;
        unit.moveTo(vehicle.getX(), vehicle.getY(), vehicle.getZ(), vehicle.getYRot(), 0);
        enlist.accept(unit);
        if (seat > 0 && (!(vehicle.getNthEntity(0) instanceof VehicleDriver captain)
                || !Objects.equals(unit.getOwnerUUID(), captain.getOwnerUUID()))) return false;
        if (alreadySpawned && !level.addFreshEntity(unit)) return false;
        if (unit.mountCrewSeat(vehicle, seat)) return true;
        if (alreadySpawned) unit.discard();
        return false;
    }
}

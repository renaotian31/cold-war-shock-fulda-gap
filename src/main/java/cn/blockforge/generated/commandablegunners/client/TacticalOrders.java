package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.EnemyUnitPacket;
import cn.blockforge.generated.commandablegunners.GroundVehicleOperator;
import cn.blockforge.generated.commandablegunners.PilotAircraftControl;
import cn.blockforge.generated.commandablegunners.RtsOrders;
import cn.blockforge.generated.commandablegunners.VehicleAttackCommandPacket;
import cn.blockforge.generated.commandablegunners.VehicleDriver;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.network.ClientPacketHandler;
import ydmsama.hundred_years_war.client.utils.ClientRelationHelper;
import ydmsama.hundred_years_war.client.freecam.RtsHorseModeClientState;
import ydmsama.hundred_years_war.main.entity.entities.ArcherEntity;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.entities.DualFormArcherEntity;
import ydmsama.hundred_years_war.main.entity.entities.UseShield;
import ydmsama.hundred_years_war.main.entity.entities.siege.SiegeMode;
import ydmsama.hundred_years_war.main.entity.utils.CombatFormMode;
import ydmsama.hundred_years_war.main.entity.utils.RangedAttackMode;
import ydmsama.hundred_years_war.main.entity.utils.ShieldUseMode;
import ydmsama.hundred_years_war.main.network.ServerPacketHandler;
import ydmsama.hundred_years_war.main.network.packets.MoveAttackCommandPacket;
import ydmsama.hundred_years_war.main.network.packets.MoveCommandPacket;
import ydmsama.hundred_years_war.main.network.packets.PatrolPointPacket;
import ydmsama.hundred_years_war.main.utils.RelationSystem.RelationType;

import java.util.*;

/** 右键松开时固定地图坐标与目标。不要用自由镜头的准星重新射线拾取。 */
final class TacticalOrders {
    enum Order {
        MOVE, ADVANCE, PATROL, FIRE, UNLOAD, FOLLOW, ATTACK, HOLD, STOP, BOARD, EXIT, POSE, ROUTE, GO, LOADSTOP, DROPSTOP,
        FACE, SHIELD, ARCHERY, FORM, SIEGE, HORSE, BOARD_AIRCRAFT;
        String label() { return I18n.get("map.commandable_gunners." + name().toLowerCase(Locale.ROOT)); }
    }

    final int x, z;
    final Entity target;
    final Set<Entity> group;
    final List<Order> options = new ArrayList<>();
    final boolean loaded;
    private final Map<ShieldUseMode, Integer> shields = new EnumMap<>(ShieldUseMode.class);
    private final Map<RangedAttackMode, Integer> ranged = new EnumMap<>(RangedAttackMode.class);
    private final Map<CombatFormMode, Integer> forms = new EnumMap<>(CombatFormMode.class);
    private int siegeTotal, deployed;

    private static <T> T majority(Map<T, Integer> counts) {
        return Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey();
    }

    TacticalOrders(TacticalTerrain map, TacticalUnits units, int x, int z, Entity target) {
        this.x = x;
        this.z = z;
        this.target = target;
        group = new LinkedHashSet<>(units.selected);
        loaded = map.ground(x, z) != null;
        if (group.isEmpty()) return;
        Set<String> keys = new HashSet<>();
        for (Entity entity : group) if (entity instanceof BaseCombatEntity unit) {
            for (var action : unit.getActions()) keys.add(action.getKeyBindingId());
            if (unit instanceof UseShield) shields.merge(unit.getShieldUseMode(), 1, Integer::sum);
            if (unit instanceof DualFormArcherEntity archer) {
                ranged.merge(archer.getAttackMode(), 1, Integer::sum);
                forms.merge(archer.getCombatFormMode(), 1, Integer::sum);
            } else if (unit instanceof ArcherEntity archer) ranged.merge(archer.getAttackMode(), 1, Integer::sum);
            if (unit instanceof SiegeMode siege) {
                siegeTotal++;
                if (siege.isSiegeModeEnabled()) deployed++;
            }
        }
        boolean attack = keys.contains("key.hyw.attackCommand");
        boolean recording = RouteOverlay.recording();
        if (target != null && !group.contains(target)) {
            if (target instanceof VehicleEntity && group.stream().anyMatch(VehicleDriver.class::isInstance)
                    && group.stream().noneMatch(e -> e.getVehicle() == target)) options.add(Order.ATTACK);
            if (aircraftTarget(target) != null && group.stream().anyMatch(e -> !e.isPassenger())) {
                options.add(Order.BOARD_AIRCRAFT);
            }
            if (target instanceof LivingEntity) {
                var relation = ClientRelationHelper.getInstance().getRelationWithPlayer(target);
                if (attack && target != Minecraft.getInstance().player && !TacticalUnits.controlled(target)
                        && relation != RelationType.FRIENDLY && relation != RelationType.CONTROL)
                    options.add(Order.ATTACK);
                if (aircraftTarget(target) == null) options.add(Order.FOLLOW);
            }
        }
        if (loaded) {
            options.add(Order.MOVE);
            if (attack) options.add(Order.ADVANCE);
            if (keys.contains("key.hyw.patrolToggle")) options.add(Order.PATROL);
            if (!recording && keys.contains("key.hyw.bombardPosition")) options.add(Order.FIRE);
            if (!recording && keys.contains("key.hyw.unloadPassengers")) options.add(Order.UNLOAD);
        }
        if (keys.contains("key.hyw.holdToggle")) options.add(Order.HOLD);
        if (keys.contains("key.hyw.cancelCommand")) options.add(Order.STOP);
        if (group.stream().anyMatch(e -> EnemyUnitPacket.supports(e) && !e.isPassenger())) options.add(Order.BOARD);
        if (group.stream().anyMatch(Entity::isPassenger)) options.add(Order.EXIT);
        if (group.stream().anyMatch(EnemyUnitPacket::supports)) options.add(Order.POSE);
        if (!recording) {
            if (loaded) options.add(Order.FACE);
            if (keys.contains("key.hyw.shieldModeToggle") && !shields.isEmpty()) options.add(Order.SHIELD);
            if (keys.contains("key.hyw.archerAttackModeToggle") && !ranged.isEmpty()) options.add(Order.ARCHERY);
            if (keys.contains("key.hyw.combatFormToggle") && !forms.isEmpty()) options.add(Order.FORM);
            if (keys.contains("key.hyw.siegeModeToggle") && siegeTotal > 0) options.add(Order.SIEGE);
            if (keys.contains("key.hyw.horseToggle")) options.add(Order.HORSE);
        }
        options.add(recording ? Order.GO : Order.ROUTE);
        if (recording && RouteOverlay.mapPlan().orders() > 0 && group.stream().anyMatch(e -> GroundVehicleOperator.vehicleOf(e) != null)) {
            options.add(Order.LOADSTOP);
            options.add(Order.DROPSTOP);
        }
    }

    private static VehicleEntity aircraftTarget(Entity target) {
        if (target == null) return null;
        var vehicle = target instanceof VehicleEntity ? target : target.getVehicle();
        return vehicle instanceof VehicleEntity aircraft && PilotAircraftControl.isAircraft(aircraft) ? aircraft : null;
    }

    boolean send(Order order, TacticalTerrain map, TacticalUnits units) {
        if (!group.equals(units.selected) || !group.stream().allMatch(TacticalUnits::controlled)) return false;
        if ((order == Order.ATTACK || order == Order.FOLLOW || order == Order.BOARD_AIRCRAFT) && (target == null || !target.isAlive()
                || target.isRemoved() || Minecraft.getInstance().level.getEntity(target.getId()) != target)) return false;
        BlockHitResult hit = map.ground(x, z);
        TacticalOrders current = new TacticalOrders(map, units, x, z, target);
        if (!current.options.contains(order)) return false;
        if (!group.equals(new HashSet<>(SelectionHandler.getInstance().getSelectedEntities()))) units.sync();
        switch (order) {
            case MOVE, ADVANCE, PATROL -> {
                // 使用原命令包，让服务器照常验证权限、编队、驾驶员与录制状态。
                var channel = ServerPacketHandler.INSTANCE;
                if (order == Order.MOVE) channel.sendToServer(new MoveCommandPacket(hit, false, false, "loose"));
                else if (order == Order.ADVANCE) channel.sendToServer(new MoveAttackCommandPacket(hit, false, false, "loose"));
                else channel.sendToServer(new PatrolPointPacket(hit, false));
                var selection = SelectionHandler.getInstance();
                selection.awaitCommandMarkers(group);
                selection.flushMarkerChanges();
            }
            case ATTACK -> {
                if (target instanceof VehicleEntity) new VehicleAttackCommandPacket(target.getUUID(), false, null).send();
                else ClientPacketHandler.sendTargetUpdatePacket(new EntityHitResult(target), false);
            }
            case FOLLOW -> ClientPacketHandler.sendFollowTargetPacket(new EntityHitResult(target), false);
            case BOARD_AIRCRAFT -> ClientPacketHandler.sendFollowTargetPacket(new EntityHitResult(aircraftTarget(target)), false);
            case HOLD -> ClientPacketHandler.sendCommandPacket("hold", false);
            case STOP -> ClientPacketHandler.sendCommandPacket("cancel", false);
            case FIRE -> ClientPacketHandler.sendBombardPositionPacket(hit.getLocation());
            case UNLOAD -> ClientPacketHandler.sendUnloadPassengersPacket(hit.getLocation());
            case BOARD -> group.stream().filter(e -> EnemyUnitPacket.supports(e) && !e.isPassenger())
                    .forEach(e -> ClientPacketHandler.sendEntityMountRequestPacket(e.getId()));
            case EXIT -> ClientPacketHandler.sendDismountSelectedPacket();
            case FACE -> ClientPacketHandler.sendFormationFacingUpdatePacket(hit.getLocation(), false);
            case SHIELD -> ClientPacketHandler.sendShieldModeUpdatePacket(majority(current.shields).next());
            case ARCHERY -> ClientPacketHandler.sendArcherAttackModeUpdatePacket(majority(current.ranged).next());
            case FORM -> ClientPacketHandler.sendCombatFormUpdatePacket(majority(current.forms).next());
            case SIEGE -> ClientPacketHandler.sendSiegeModeTogglePacket(current.deployed * 2 < current.siegeTotal);
            case HORSE -> ClientPacketHandler.sendHorseModeTogglePacket(RtsHorseModeClientState.toggleTargetState(List.copyOf(group)));
            case POSE -> RtsOrders.Key.POSTURE.send();
            case ROUTE, GO -> RtsOrders.Key.ROUTE.send();
            case LOADSTOP -> RtsOrders.Key.LOAD.send();
            case DROPSTOP -> RtsOrders.Key.UNLOAD.send();
        }
        return true;
    }
}

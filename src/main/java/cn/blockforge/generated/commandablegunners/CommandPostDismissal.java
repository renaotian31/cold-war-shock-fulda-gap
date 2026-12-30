package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import cn.blockforge.generated.entity_walls.TownCenterEntity.SkillResult;
import cn.blockforge.generated.entity_walls.UnitProduction;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.ArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 只接受两阵营生产目录中的实体，价格、归属、同车人员全部由服务端确定。 */
public final class CommandPostDismissal {
    private CommandPostDismissal() {}

    public static SkillResult dismiss(TownCenterEntity site, ServerPlayer player, int targetId) {
        if (player.isSpectator() || !player.isAlive() || player.level() != site.level() || !site.isAlive()) {
            return SkillResult.REJECTED;
        }
        Entity target = site.level().getEntity(targetId);
        if (target == null || !target.isAlive() || target.isRemoved()) return SkillResult.BAD_TARGET;
        // 无论点中车体还是驾驶员，都只处理一次整车，不把乘客当作独立退款目标。
        if (target.getVehicle() instanceof VehicleEntity hull) {
            if (!(target instanceof VehicleDriver) && hull.getNthEntity(0) != target) return SkillResult.BAD_TARGET;
            target = hull;
        }

        int cost = productionCost(target);
        if (cost <= 0) return SkillResult.BAD_TARGET;
        var crew = new ArrayList<BaseCombatEntity>();
        if (target instanceof VehicleEntity vehicle) {
            if (!vehicle.isAlive() || vehicle.isRemoved() || vehicle.isWreck() || vehicle.getHealth() <= 0
                    || !ownsVehicle(player, vehicle)) return SkillResult.BAD_TARGET;
            for (Entity rider : vehicle.getPassengers()) {
                if (!(rider instanceof BaseCombatEntity unit) || !ownsUnit(player, unit)) return SkillResult.BAD_TARGET;
                if (!(unit instanceof VehicleDriver) && vehicle.getNthEntity(0) != unit) {
                    // 运输舱里的步兵只下车。空中不能直接撤掉其脚下的飞机。
                    if (PilotAircraftControl.isAircraft(vehicle) && !PilotAircraftControl.isSettledOnLand(vehicle)) {
                        return SkillResult.BAD_TARGET;
                    }
                    continue;
                }
                int training = productionCost(unit);
                if (training <= 0) return SkillResult.BAD_TARGET;
                // 出厂车组已包含在车价中，另外从兵营训练的驾驶员才有第二笔费用。
                if (RtsCapacity.trainedAtBarracks(unit)) cost += training;
                crew.add(unit);
            }
            // 整车通过校验后才能动任何一个座位，避免只撤掉半个车组。
            vehicle.ejectPassengers();
        } else if (target instanceof BaseCombatEntity unit && ownsUnit(player, unit)) {
            crew.add(unit);
        } else return SkillResult.BAD_TARGET;

        for (var unit : crew) {
            RtsCapacity.dismissTrainee(unit);
            unit.discard();
        }
        if (target instanceof VehicleEntity vehicle) vehicle.discard();

        RtsResources.credit(player, cost * 2 / 3);
        return SkillResult.CASTED;
    }

    private static boolean ownsUnit(ServerPlayer player, BaseCombatEntity unit) {
        return unit.isAlive() && !unit.isRemoved() && !unit.isArmyRecallFrozen()
                && player.getUUID().equals(unit.getOwnerUUID());
    }

    private static boolean ownsVehicle(ServerPlayer player, VehicleEntity vehicle) {
        if (RtsCapacity.isTrackedVehicle(vehicle)) return RtsCapacity.trackedOwnerMatches(vehicle, player);
        var data = vehicle.getPersistentData();
        if (data.hasUUID(VehicleCrew.DEPLOYMENT_OWNER)) {
            return player.getUUID().equals(data.getUUID(VehicleCrew.DEPLOYMENT_OWNER));
        }
        String owner = FactionTags.dataOf(vehicle).owner;
        if (!owner.isEmpty()) return owner.equals(player.getGameProfile().getName());
        // 旧部署箱没有永久归属。必须有己方驾驶员或可核实的上任驾驶员，不能认领无主空车。
        if (vehicle.getNthEntity(0) instanceof BaseCombatEntity driver) return ownsUnit(player, driver);
        return player.getStringUUID().equals(vehicle.getLastDriverUUID())
                || vehicle.getLastDriver() instanceof BaseCombatEntity former && ownsUnit(player, former);
    }

    private static int productionCost(Entity target) {
        var key = EntityType.getKey(target.getType());
        String id = key.toString();
        UnitProduction.Building building;
        if (target instanceof VehicleEntity) {
            if (NatoFactoryRoster.contains(id)) building = UnitProduction.Building.STABLE;
            else if (HelipadRoster.isHelicopterRow(id)) building = UnitProduction.Building.SIEGE_WORKSHOP;
            else if (NatoAirport.isJetRow(id)) building = UnitProduction.Building.ARCHERY_RANGE;
            else return 0;
        } else if (target instanceof BaseCombatEntity && GeneratedMod.MOD_ID.equals(key.getNamespace())
                && BarracksRoster.contains(key.getPath())) {
            building = UnitProduction.Building.BARRACKS;
        } else return 0;
        var entry = UnitProduction.byEntityId(id, building);
        if (entry == null || !id.equals(entry.entityId())) return 0;
        return entry.costs().getOrDefault(BuildCost.Material.valueOf("NATO_SUPPLY"), 0);
    }
}

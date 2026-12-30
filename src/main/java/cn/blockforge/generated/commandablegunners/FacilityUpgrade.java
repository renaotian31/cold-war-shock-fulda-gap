package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 订单使用原生产队列的计时、扣费、取消和存档，但没有对应的单位实体。 */
public interface FacilityUpgrade {
    String POWER = GeneratedMod.MOD_ID + ":power_capacity_upgrade";
    String FUEL = GeneratedMod.MOD_ID + ":fuel_capacity_upgrade";
    String NAME = "production.commandable_gunners.upgrade";
    ResourceLocation LABEL = new ResourceLocation(GeneratedMod.MOD_ID, "facility_upgrade_label");

    boolean cg$upgraded();
    void cg$setUpgraded(boolean value);

    static boolean upgraded(Entity site) {
        return site instanceof FacilityUpgrade state && state.cg$upgraded();
    }

    static String order(WallEntity site) {
        if (NatoFuelDepot.finished(site)) return FUEL;
        if (site.getWallSize() != WallSize.MONASTERY) return null;
        return WarsawBuilding.usesWarsawLayout(site) ? FUEL : POWER;
    }

    static boolean isEntry(UnitProduction entry) {
        return entry != null && (POWER.equals(entry.entityId()) || FUEL.equals(entry.entityId()));
    }

    static void appendRows(List<ModBalance.UnitRow> rows) {
        for (String id : List.of(POWER, FUEL)) {
            rows.add(new ModBalance.UnitRow(id, "none", "monastery", 0, 20, null,
                    List.of(), 0D, 0, 0, 1D, false, Map.of(BuildCost.Material.valueOf("NATO_SUPPLY"), 10), null, ""));
        }
    }

    static UnitProduction[] menu(WallEntity site) {
        String id = order(site);
        if (id == null) return new UnitProduction[0];
        UnitProduction entry = UnitProduction.byEntityId(id, UnitProduction.Building.MONASTERY);
        return entry == null ? new UnitProduction[0] : new UnitProduction[]{entry};
    }

    static boolean available(WallEntity site, UnitProduction entry) {
        if (!site.isAlive() || upgraded(site) || !entry.entityId().equals(order(site))) return false;
        if (site.level().isClientSide) return cn.blockforge.generated.entity_walls.UnitProductionQueue
                .parse(site.productionSync()).count(entry) == 0;
        var queue = site.productionQueue();
        return queue != null && queue.isEmpty();
    }
}

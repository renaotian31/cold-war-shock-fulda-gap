package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** 共用指挥所实体以建筑阵营选择训练菜单，不跟随玩家当前切换的阵营。 */
public final class CommandPostProduction {
    private static final UnitProduction.Building BUILDING = UnitProduction.Building.TOWN_CENTER;

    private CommandPostProduction() {}

    public static void appendRows(List<ModBalance.UnitRow> rows) {
        BarracksRoster.appendCommandRows(rows);
        for (boolean warsaw : new boolean[] {false, true}) {
            NatoFactoryRoster.appendRows(rows, NatoFactoryRoster.commandVehicles(warsaw), "town_center");
        }
    }

    public static UnitProduction[] menu(WallEntity site) {
        boolean warsaw = WarsawBuilding.isWarsaw(site);
        var entries = new ArrayList<UnitProduction>(3);
        add(entries, BarracksRoster.engineerId(warsaw));
        for (var vehicle : NatoFactoryRoster.commandVehicles(warsaw)) add(entries, vehicle.entityId());
        return entries.toArray(UnitProduction[]::new);
    }

    private static void add(List<UnitProduction> entries, String id) {
        var entry = UnitProduction.byEntityId(id, BUILDING);
        if (entry != null && id.equals(entry.entityId()) && entry.entityType().isPresent()) entries.add(entry);
    }

    public static boolean isEntry(UnitProduction entry) {
        if (entry.building() != BUILDING) return false;
        String id = entry.entityId();
        return id.equals(BarracksRoster.engineerId(false)) || id.equals(BarracksRoster.engineerId(true))
                || vehicle(entry) != null;
    }

    public static boolean accepts(WallEntity site, UnitProduction entry) {
        if (entry.building() != BUILDING) return false;
        boolean warsaw = WarsawBuilding.isWarsaw(site);
        return entry.entityId().equals(BarracksRoster.engineerId(warsaw))
                || findVehicle(entry, warsaw) != null;
    }

    public static boolean isVehicle(UnitProduction entry) { return vehicle(entry) != null; }

    private static NatoFactoryRoster.Vehicle vehicle(UnitProduction entry) {
        if (entry.building() != BUILDING) return null;
        var nato = findVehicle(entry, false);
        return nato == null ? findVehicle(entry, true) : nato;
    }

    private static NatoFactoryRoster.Vehicle findVehicle(UnitProduction entry, boolean warsaw) {
        for (var vehicle : NatoFactoryRoster.commandVehicles(warsaw)) {
            if (entry.entityId().equals(vehicle.entityId())) return vehicle;
        }
        return null;
    }

    public static ResourceLocation icon(UnitProduction entry) {
        var vehicle = vehicle(entry);
        return vehicle == null ? null : vehicle.icon();
    }

    public static String nameKey(UnitProduction entry) {
        var vehicle = vehicle(entry);
        return vehicle == null ? null : vehicle.nameKey();
    }

    public static Vec3 spawn(WallEntity site) {
        var anchor = site.blockPosition();
        // 华约：地图绿框，在帐篷外通道。北约：在门外空地交付，不让车卡在室内。
        return WarsawBuilding.isWarsaw(site) ? Vec3.atBottomCenterOf(anchor.north(5)).add(0, 15D / 64, 0)
                : Vec3.atBottomCenterOf(anchor.north(11));
    }

    public static BlockPos rally(WallEntity site) {
        // 华约红框位于通道延长线上，越过地基最北一排（北 11 格）再走两格。
        return site.blockPosition().north(WarsawBuilding.isWarsaw(site) ? 13 : 17);
    }
}

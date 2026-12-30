package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.CapitalFaction;
import cn.blockforge.generated.entity_walls.FactionProgress;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import net.minecraft.world.item.Item;

/** 两阵营的专属建筑与共用的防御、资源设施。 */
public enum RtsFaction {
    NONE, NATO, WARSAW;

    public static RtsFaction ofId(int id) {
        return id == 1 ? NATO : id == 2 ? WARSAW : NONE;
    }

    public static RtsFaction buildingSide(RtsBuildEntry entry) {
        if (entry == null) return NONE;
        return switch (entry.name()) {
            case "TOWN_CENTER", "BARRACKS", "MONASTERY", "STABLE", "RESEARCH_CENTER", "ARCHERY_RANGE", "NATO_HELIPAD", "NATO_FUEL_DEPOT",
                    "NATO_RESOURCE_GENERATOR" -> NATO;
            case "WARSAW_COMMAND_POST", "WARSAW_OIL_FIELD", "WARSAW_BARRACKS", "WARSAW_VEHICLE_FACTORY",
                    "WARSAW_RESEARCH_CENTER", "WARSAW_AIRPORT", "WARSAW_HELIPAD", "WARSAW_POWER_STATION", "WARSAW_RESOURCE_GENERATOR" -> WARSAW;
            default -> NONE;
        };
    }

    public static boolean allows(RtsFaction choice, RtsBuildEntry entry) {
        if (choice == NONE) return false;
        RtsFaction side = buildingSide(entry);
        if (side != NONE) return choice == side;
        if (entry == null) return true;
        // 两阵营都能使用原来的通用设施，而不是其它国家的独有建筑。
        var owners = FactionProgress.ownersOf(entry);
        return owners.contains(CapitalFaction.MERCENARY) || switch (entry.name()) {
            case "BUNKER", "CASTLE_WALL_15X5", "CITY_GATE", "WALL_PORT", "LANDMINE" -> true;
            default -> false;
        };
    }

    public static RtsBuildEntry entryFor(Item item, RtsBuildEntry fallback) {
        // 以真正放置的物品为准，不能用菜单条目冒充另一个阵营的建筑。
        if (fallback != null && fallback.item() == item) return fallback;
        for (var entry : RtsBuildEntry.values()) if (entry.item() == item) return entry;
        return fallback;
    }
}

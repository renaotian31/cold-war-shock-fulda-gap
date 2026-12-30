package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.mixin.NatoWarCrewAccess;
import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/** 工厂和创造物品栏共用地面载具名单，飞行载具由各自设施登记。 */
public final class NatoFactoryRoster {
    record Vehicle(String itemPath, String entityId, int seconds, int supply) {
        String nameKey() { return "item." + GeneratedMod.MOD_ID + ".deploy_" + itemPath; }
        ResourceLocation icon() {
            return new ResourceLocation(GeneratedMod.MOD_ID, "textures/item/deploy/" + itemPath + ".png");
        }
    }

    private static final Vehicle HMMWV = ReplacementVehicles.HMMWV.order(30, 8);
    private static final Vehicle HMMWV_M2 = ReplacementVehicles.HMMWV_M2.order(30, 8);
    private static final Vehicle UAZ = WarsawGroundVehicles.UAZ.order(30, 8);
    private static final Vehicle UAZ_DSHKA = WarsawGroundVehicles.UAZ_DSHKA.order(30, 8);
    private static final List<Vehicle> NATO_COMMAND = List.of(HMMWV, HMMWV_M2);
    private static final List<Vehicle> WARSAW_COMMAND = List.of(UAZ, UAZ_DSHKA);

    static List<Vehicle> commandVehicles(boolean warsaw) { return warsaw ? WARSAW_COMMAND : NATO_COMMAND; }

    static final List<Vehicle> VEHICLES = List.of(
            new Vehicle("nato_m60a3", "commandable_gunners:m60a3", 60, 18),
            new Vehicle("nato_m1a2", "commandable_gunners:nato_m1a2", 60, 18),
            new Vehicle("nato_m113", "commandable_gunners:m113", 45, 12),
            HMMWV,
            HMMWV_M2,
            ReplacementVehicles.HMMWV_TOW.order(30, 8),
            ReplacementVehicles.AAVP.order(45, 12),
            new Vehicle("nato_lav25", "superbwarfare:lav_25", 45, 12),
            ReplacementVehicles.M3A3.order(45, 12));

    static final List<Vehicle> WARSAW = List.of(
            UAZ,
            UAZ_DSHKA,
            WarsawGroundVehicles.UAZ_SPG9.order(30, 8),
            WarsawGroundVehicles.BTR80.order(45, 12),
            WarsawGroundVehicles.BMP1P.order(45, 12),
            WarsawGroundVehicles.BMP2.order(45, 12),
            WarsawGroundVehicles.T72B3M.order(60, 18),
            new Vehicle(WarsawT80bvmIds.PATH, WarsawT80bvmIds.ID, 60, 18),
            WarsawGroundVehicles.BMP3.order(45, 12));
    private static final List<Vehicle> ALL = Stream.concat(VEHICLES.stream(), WARSAW.stream()).toList();

    private enum Gate {
        FACTORY, CENTER, TECH_1, TECH_2;

        boolean met(int state) {
            int level = state & RtsResearch.LEVEL_MASK;
            return switch (this) {
                case FACTORY -> true;
                case CENTER -> (state & RtsResearch.CENTER) != 0 || level > 0;
                case TECH_1 -> level >= 1;
                case TECH_2 -> level >= 2;
            };
        }
    }

    // 每组的顺序就是工厂菜单的顺序，不改现有生产条目和部署箱的登记编号。
    private static final List<List<String>> NATO_STAGES = List.of(
            List.of("nato_hmmwv", "nato_hmmwv_m2", "nato_hmmwv_tow", "nato_m113"),
            List.of("nato_aavp", "nato_lav25"),
            List.of("nato_m3a3", "nato_m60a3"),
            List.of("nato_m1a2"));
    private static final List<List<String>> WARSAW_STAGES = List.of(
            List.of("warsaw_uaz_spg9", "warsaw_btr80"),
            List.of("warsaw_bmp2", "warsaw_bmp1p"),
            List.of("warsaw_bmp3", "warsaw_t72b3m"),
            List.of(WarsawT80bvmIds.PATH));

    private NatoFactoryRoster() {}

    public static void appendRows(List<ModBalance.UnitRow> rows) {
        appendRows(rows, ALL, "stable");
    }

    static void appendRows(List<ModBalance.UnitRow> rows, List<Vehicle> vehicles, String building) {
        var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
        for (var vehicle : vehicles) {
            rows.add(new ModBalance.UnitRow(vehicle.entityId(), "none", building, 0,
                    vehicle.seconds(), null, List.of(), 0D, 0, 0, 1D, false,
                    Map.of(supply, vehicle.supply()), null, ""));
        }
    }

    public static boolean contains(String entityId) {
        return ALL.stream().anyMatch(vehicle -> vehicle.entityId().equals(entityId));
    }

    private static Vehicle vehicle(UnitProduction entry) {
        if (entry == null || entry.building() != UnitProduction.Building.STABLE) return null;
        for (var vehicle : ALL) if (vehicle.entityId().equals(entry.entityId())) return vehicle;
        return null;
    }

    public static boolean contains(UnitProduction entry) { return vehicle(entry) != null; }

    private static Vehicle displayVehicle(UnitProduction entry) {
        return switch (entry.building()) {
            case SIEGE_WORKSHOP -> HelipadRoster.vehicle(entry);
            case ARCHERY_RANGE -> NatoAirport.vehicle(entry);
            default -> vehicle(entry);
        };
    }

    public static ResourceLocation icon(UnitProduction entry) {
        var vehicle = displayVehicle(entry);
        return vehicle == null ? null : vehicle.icon();
    }

    public static String nameKey(UnitProduction entry) {
        var vehicle = displayVehicle(entry);
        return vehicle == null ? null : vehicle.nameKey();
    }

    public static boolean accepts(WallEntity factory, UnitProduction entry) {
        var vehicle = vehicle(entry);
        if (vehicle == null || NatoBuildingCollision.kind(factory) != NatoBuildingCollision.Kind.FACTORY) return false;
        return (WarsawBuilding.isWarsaw(factory) ? WARSAW : VEHICLES).contains(vehicle);
    }

    public static String lockHint(WallEntity factory, UnitProduction entry) {
        if (!accepts(factory, entry) || automated(factory)) return null;
        boolean warsaw = WarsawBuilding.isWarsaw(factory);
        var stages = warsaw ? WARSAW_STAGES : NATO_STAGES;
        String path = vehicle(entry).itemPath();
        for (int i = 0; i < stages.size(); i++) {
            if (!stages.get(i).contains(path)) continue;
            if (i == 0 || Gate.values()[i].met(RtsCapacity.researchState(factory))) return null;
            return switch (Gate.values()[i]) {
                case CENTER -> "message.commandable_gunners." + (warsaw ? "warsaw" : "nato") + "_build.research";
                case TECH_1 -> RtsResearch.KEY + ".requires_1";
                case TECH_2 -> RtsResearch.KEY + ".requires_2";
                default -> null;
            };
        }
        return null;
    }

    private static boolean automated(WallEntity factory) {
        return !factory.level().isClientSide && NatoWarCrewAccess.cg$isManaged(factory);
    }

    public static UnitProduction[] menu(UnitProduction[] original, WallEntity factory) {
        boolean warsaw = WarsawBuilding.isWarsaw(factory);
        var paths = new ArrayList<String>();
        // 这两种华约吉普留在玩家指挥所；脚本控制的敌方基地保留原来的生产名单。
        if (warsaw && automated(factory)) WARSAW_COMMAND.forEach(vehicle -> paths.add(vehicle.itemPath()));
        (warsaw ? WARSAW_STAGES : NATO_STAGES).forEach(paths::addAll);
        var menu = new ArrayList<UnitProduction>();
        for (String path : paths) for (var entry : original) {
            var vehicle = vehicle(entry);
            if (vehicle != null && path.equals(vehicle.itemPath()) && entry.entityType().isPresent()) {
                menu.add(entry);
                break;
            }
        }
        return menu.toArray(UnitProduction[]::new);
    }
}

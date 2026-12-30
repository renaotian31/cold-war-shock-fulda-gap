package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.SiegeWorkshopEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public final class HelipadRoster {
    private record Aircraft(NatoFactoryRoster.Vehicle vehicle, int requiredResearch) {
        boolean matches(String id) { return vehicle.entityId().equals(id); }
    }

    // 登记顺序保持不变；生产栏另外按解锁等级排序。
    private static final List<Aircraft> NATO = List.of(
            new Aircraft(ReplacementVehicles.LITTLEBIRD.order(35, 10), 0),
            new Aircraft(ReplacementVehicles.HUEY.order(45, 12), 0),
            new Aircraft(ReplacementVehicles.AH1F.order(55, 16), 1),
            new Aircraft(ReplacementVehicles.AH64.order(60, 18), 2));
    private static final List<Aircraft> WARSAW = List.of(
            new Aircraft(ReplacementVehicles.MI24.order(55, 16), 1),
            new Aircraft(new NatoFactoryRoster.Vehicle("warsaw_mi28", "superbwarfare:mi_28", 60, 18), 1),
            new Aircraft(ReplacementVehicles.MI8.order(45, 12), 0));
    public static final String SOURCE = "siege_workshop";
    private static final List<Aircraft> ALL = Stream.concat(NATO.stream(), WARSAW.stream()).toList();

    private HelipadRoster() {}
    static List<NatoFactoryRoster.Vehicle> vehicles(boolean warsaw) {
        return (warsaw ? WARSAW : NATO).stream().map(Aircraft::vehicle).toList();
    }
    static boolean isWarsawHelicopter(String id) { return WARSAW.stream().anyMatch(v -> v.matches(id)); }
    public static boolean isHelicopterRow(String id) { return ALL.stream().anyMatch(v -> v.matches(id)); }
    public static void appendRows(List<ModBalance.UnitRow> rows) {
        // 旧工厂条目不迁入直升机菜单，也不能被旧队列重新解析为可生产订单。
        rows.removeIf(row -> SOURCE.equals(row.sourceBuilding()) || isHelicopterRow(row.id()));
        NatoFactoryRoster.appendRows(rows, ALL.stream().map(Aircraft::vehicle).toList(), SOURCE);
    }
    static NatoFactoryRoster.Vehicle vehicle(UnitProduction entry) {
        var aircraft = aircraft(ALL, entry);
        return aircraft == null ? null : aircraft.vehicle();
    }
    private static Aircraft aircraft(List<Aircraft> list, UnitProduction entry) {
        if (entry == null || entry.building() != UnitProduction.Building.SIEGE_WORKSHOP) return null;
        return list.stream().filter(v -> v.matches(entry.entityId())).findFirst().orElse(null);
    }
    private static List<Aircraft> forSide(int side) {
        return switch (side) {
            case Helipad.WARSAW -> WARSAW;
            case Helipad.NATO -> NATO;
            default -> List.of();
        };
    }

    public static boolean accepts(int side, UnitProduction entry) {
        return aircraft(forSide(side), entry) != null;
    }

    public static String lockHint(WallEntity site, UnitProduction entry) {
        if (!(site instanceof SiegeWorkshopEntity)) return null;
        var aircraft = aircraft(forSide(Helipad.side(site)), entry);
        if (aircraft == null || aircraft.requiredResearch() == 0) return null;
        int required = aircraft.requiredResearch();
        return RtsCapacity.completedResearchLevel(site) < required ? RtsResearch.KEY + ".requires_" + required : null;
    }

    public static UnitProduction[] menu(int side, UnitProduction[] source) {
        return forSide(side).stream().sorted(Comparator.comparingInt(Aircraft::requiredResearch))
                .map(v -> Arrays.stream(source)
                        .filter(e -> v.matches(e.entityId()) && e.entityType().isPresent())
                        .findFirst().orElse(null)).filter(Objects::nonNull).toArray(UnitProduction[]::new);
    }
}

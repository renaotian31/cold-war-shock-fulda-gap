package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.SiegeWorkshopEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** 同一岗位沿用相同的训练时间和物资消耗；华约另有 TTSKOO 迷彩兵种。 */
public final class BarracksRoster {
    private static final String PREFIX = GeneratedMod.MOD_ID + ":";
    private record Role(String nato, String warsaw, int seconds, int cost, String gate) {
        String path(boolean soviet) { return soviet ? warsaw : nato; }
    }
    private static final Role ENGINEER = new Role("us_engineer", "soviet_engineer", 24, 3, "");
    private static final List<Role> ROLES = List.of(
            new Role("rifleman", "soviet", 24, 2, ""),
            new Role("machine_gunner", "soviet_machine_gunner", 24, 4, ""),
            new Role("desert_rifleman", "soviet_summer_rifleman", 24, 2, ""),
            new Role("desert_machine_gunner", "soviet_summer_machine_gunner", 24, 4, ""),
            new Role("us_medic", "soviet_medic", 24, 3, ""),
            new Role("us_desert_medic", "soviet_summer_medic", 24, 3, ""),
            new Role(null, "soviet_ttskoo_rifleman", 24, 2, ""),
            new Role(null, "soviet_ttskoo_machine_gunner", 24, 4, ""),
            new Role("us_sniper", "soviet_sniper", 30, 4, ""),
            new Role("us_desert_sniper", "soviet_summer_sniper", 30, 4, ""),
            new Role(null, "soviet_ttskoo_sniper", 30, 4, ""),
            new Role("us_anti_tank", "soviet_anti_tank", 30, 4, ""),
            new Role("us_desert_anti_tank", "soviet_summer_anti_tank", 30, 4, ""),
            new Role(null, "soviet_ttskoo_anti_tank", 30, 4, ""),
            new Role("us_air_defense", "soviet_air_defense", 30, 4, ""),
            new Role("us_desert_air_defense", "soviet_summer_air_defense", 30, 4, ""),
            new Role(null, "soviet_ttskoo_air_defense", 30, 4, ""),
            new Role("vehicle_driver", "soviet_driver", 30, 6, "vehicle_factory"),
            new Role("us_helicopter_pilot", "soviet_helicopter_pilot", 40, 8, ""),
            new Role("us_fixed_wing_pilot", "soviet_fixed_wing_pilot", 40, 8, ""), ENGINEER);

    /** 飞行员由同一玩家、同一阵营的完工建筑解锁，和通用科技条件分开检查。 */
    public enum PilotFacility {
        NATO_HELIPAD(1, "nato_build.helipad"), WARSAW_HELIPAD(2, "warsaw_build.helipad"),
        NATO_AIRPORT(4, "nato_build.airport"), WARSAW_AIRPORT(8, "warsaw_build.airport");

        private final int bit;
        private final String hint;

        PilotFacility(int bit, String hint) {
            this.bit = bit;
            this.hint = "message.commandable_gunners." + hint;
        }

        public String hint() { return hint; }
        int bit() { return bit; }

        public static PilotFacility required(UnitProduction entry) {
            if (entry == null || entry.building() != UnitProduction.Building.BARRACKS
                    || !GeneratedMod.MOD_ID.equals(entry.namespace())) return null;
            return switch (entry.unitPath()) {
                case "us_helicopter_pilot" -> NATO_HELIPAD;
                case "soviet_helicopter_pilot" -> WARSAW_HELIPAD;
                case "us_fixed_wing_pilot" -> NATO_AIRPORT;
                case "soviet_fixed_wing_pilot" -> WARSAW_AIRPORT;
                default -> null;
            };
        }

        static int completedBit(WallEntity site) {
            // 旧停机坪仍用工坊类型；工地不是 SiegeWorkshopEntity，不能用来解锁。
            if (site instanceof SiegeWorkshopEntity) return switch (Helipad.side(site)) {
                case Helipad.NATO -> NATO_HELIPAD.bit;
                case Helipad.WARSAW -> WARSAW_HELIPAD.bit;
                default -> 0;
            };
            if ("archery_range".equals(NatoBuildingCollision.path(site))) {
                return WarsawBuilding.isWarsaw(site) ? WARSAW_AIRPORT.bit : NATO_AIRPORT.bit;
            }
            return 0;
        }
    }

    private BarracksRoster() {}

    public static boolean contains(String path) {
        for (Role role : ROLES) if (path.equals(role.nato) || path.equals(role.warsaw)) return true;
        return false;
    }

    public static List<ModBalance.UnitRow> catalog() {
        List<ModBalance.UnitRow> rows = new ArrayList<>(ModBalance.units());
        rows.removeIf(row -> row.id().startsWith(PREFIX) && contains(row.id().substring(PREFIX.length())));
        var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
        // 两种工程兵最后注册，保留已有训练条目的顺序。
        for (boolean warsaw : new boolean[]{false, true}) for (Role role : ROLES) {
            if (role != ENGINEER) addRow(rows, supply, role, warsaw);
        }
        addRow(rows, supply, ENGINEER, false);
        addRow(rows, supply, ENGINEER, true);
        return rows;
    }

    static void appendCommandRows(List<ModBalance.UnitRow> rows) {
        var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
        addRow(rows, supply, ENGINEER, false, "town_center");
        addRow(rows, supply, ENGINEER, true, "town_center");
    }

    static String engineerId(boolean warsaw) { return PREFIX + ENGINEER.path(warsaw); }

    private static void addRow(List<ModBalance.UnitRow> rows, BuildCost.Material supply, Role role, boolean warsaw) {
        addRow(rows, supply, role, warsaw, "barracks");
    }

    private static void addRow(List<ModBalance.UnitRow> rows, BuildCost.Material supply, Role role, boolean warsaw, String building) {
        if (role.path(warsaw) == null) return;
        String prerequisite = role.gate.isEmpty() ? "" : PREFIX + (warsaw ? "warsaw_" : "nato_") + role.gate;
        rows.add(new ModBalance.UnitRow(PREFIX + role.path(warsaw), "none", building, 0,
                role.seconds, null, List.of(), 0D, 0, 0, 1D, false,
                Map.of(supply, role.cost), null, prerequisite));
    }

    public static UnitProduction[] menu(UnitProduction[] all, boolean warsaw) {
        UnitProduction[] selected = new UnitProduction[ROLES.size()];
        int count = 0;
        for (Role role : ROLES) for (UnitProduction entry : all) {
            if (role.path(warsaw) != null && role.path(warsaw).equals(entry.unitPath())
                    && GeneratedMod.MOD_ID.equals(entry.namespace())) {
                selected[count++] = entry;
                break;
            }
        }
        return count == selected.length ? selected : Arrays.copyOf(selected, count);
    }

    /** 仅在读取旧华约订单时替换兵种，原订单号、付款和剩余时间不变。 */
    public static String warsawOrder(String key) {
        UnitProduction old = UnitProduction.byKey(key);
        if (old != null && old.building() == UnitProduction.Building.BARRACKS && GeneratedMod.MOD_ID.equals(old.namespace())) {
            for (Role role : ROLES) if (old.unitPath().equals(role.nato)) {
                UnitProduction replacement = UnitProduction.byEntityId(PREFIX + role.warsaw, old.building());
                if (replacement != null) return replacement.key();
            }
        }
        return key;
    }
}

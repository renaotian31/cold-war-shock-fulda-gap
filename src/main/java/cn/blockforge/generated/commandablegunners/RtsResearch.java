package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.ResearchCenterEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** 科技订单复用设施队列；完成时只更新所属玩家和阵营的解锁进度。 */
public final class RtsResearch {
    public static final UnitProduction.Building QUEUE = UnitProduction.Building.MONASTERY;
    public static final int LEVEL_MASK = 3, BUSY = 4, CENTER = 8;
    public static final String KEY = "production.commandable_gunners.research";
    private static final String ONE = GeneratedMod.MOD_ID + ":tech_upgrade_1";
    private static final String TWO = GeneratedMod.MOD_ID + ":tech_upgrade_2";
    private static final ResourceLocation LABEL_ONE = new ResourceLocation(GeneratedMod.MOD_ID, "tech_upgrade_1_label");
    private static final ResourceLocation LABEL_TWO = new ResourceLocation(GeneratedMod.MOD_ID, "tech_upgrade_2_label");

    private RtsResearch() {}

    public static boolean isCenter(WallEntity site) {
        return site instanceof ResearchCenterEntity && site.getWallSize() == WallSize.RESEARCH_CENTER;
    }

    public static boolean replacesTierUpgrade(WallEntity site) {
        return site.getWallSize() == WallSize.BARRACKS || site.getWallSize() == WallSize.STABLE
                || Helipad.matches(site) || NatoAirport.matches(site);
    }

    public static int levelOf(String id) { return ONE.equals(id) ? 1 : TWO.equals(id) ? 2 : 0; }
    public static int levelOf(UnitProduction entry) {
        return entry == null || entry.building() != QUEUE ? 0 : levelOf(entry.entityId());
    }
    public static ResourceLocation label(int level) { return level == 1 ? LABEL_ONE : LABEL_TWO; }
    public static int labelLevel(ResourceLocation icon) { return LABEL_ONE.equals(icon) ? 1 : LABEL_TWO.equals(icon) ? 2 : 0; }

    public static void appendRows(List<ModBalance.UnitRow> rows) {
        var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
        rows.add(row(ONE, 30, supply, 25));
        rows.add(row(TWO, 60, supply, 50));
    }

    private static ModBalance.UnitRow row(String id, int seconds, BuildCost.Material supply, int cost) {
        return new ModBalance.UnitRow(id, "none", "monastery", 0, seconds, null, List.of(),
                0D, 0, 0, 1D, false, Map.of(supply, cost), null, "");
    }

    public static UnitProduction[] menu() {
        var first = UnitProduction.byEntityId(ONE, QUEUE);
        var second = UnitProduction.byEntityId(TWO, QUEUE);
        return first == null || second == null ? new UnitProduction[0] : new UnitProduction[]{first, second};
    }

    public static String lockHint(WallEntity site, int requested) {
        int state = RtsCapacity.researchState(site);
        int done = state & LEVEL_MASK;
        if (done >= requested) return KEY + ".completed";
        if (done + 1 < requested) return KEY + ".requires_1";
        if ((state & BUSY) != 0) return KEY + ".busy";
        return null;
    }

    public static boolean available(WallEntity site, int requested) {
        return isCenter(site) && site.isAlive() && lockHint(site, requested) == null
                && (site.level().isClientSide || RtsCapacity.researchOwnerKnown(site));
    }
}

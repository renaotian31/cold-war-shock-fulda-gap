package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.ModEntities;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import java.util.function.Supplier;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** 华约建筑有独立的物品和名称，沿用对应建筑的占地、施工和完工实体。 */
public final class WarsawBuildingItem extends WallItem {
    public static final String POWER_STATION = "warsaw_power_station";
    private final String modelPath;

    // 与菜单枚举的名称及注册顺序对应；供应器要等物品注册完成后才取物品。
    public static Supplier<? extends RegistryObject<? extends WallItem>> menuItem(String entry) {
        if (entry.equals("NATO_HELIPAD")) return () -> GeneratedMod.NATO_HELIPAD;
        if (entry.equals("WARSAW_HELIPAD")) return () -> GeneratedMod.WARSAW_HELIPAD;
        if (entry.equals("NATO_FUEL_DEPOT")) return () -> GeneratedMod.NATO_FUEL_DEPOT;
        if (entry.equals("NATO_RESOURCE_GENERATOR")) return () -> GeneratedMod.NATO_RESOURCE_GENERATOR;
        if (entry.equals("WARSAW_RESOURCE_GENERATOR")) return () -> GeneratedMod.WARSAW_RESOURCE_GENERATOR;
        int index = switch (entry) {
            case "WARSAW_COMMAND_POST" -> 0;
            case "WARSAW_OIL_FIELD" -> 1;
            case "WARSAW_BARRACKS" -> 2;
            case "WARSAW_VEHICLE_FACTORY" -> 3;
            case "WARSAW_RESEARCH_CENTER" -> 4;
            case "WARSAW_AIRPORT" -> 5;
            case "WARSAW_POWER_STATION" -> 6;
            default -> throw new IllegalArgumentException(entry);
        };
        return () -> GeneratedMod.WARSAW_BUILDINGS.get(index);
    }

    public static RtsBuildEntry baseEntry(RtsBuildEntry entry) {
        if (entry == null) return null;
        return switch (entry.name()) {
            case "WARSAW_COMMAND_POST" -> RtsBuildEntry.TOWN_CENTER;
            case "WARSAW_OIL_FIELD", "WARSAW_POWER_STATION" -> RtsBuildEntry.MONASTERY;
            case "WARSAW_BARRACKS" -> RtsBuildEntry.BARRACKS;
            case "WARSAW_VEHICLE_FACTORY" -> RtsBuildEntry.STABLE;
            case "WARSAW_RESEARCH_CENTER" -> RtsBuildEntry.RESEARCH_CENTER;
            case "WARSAW_AIRPORT" -> RtsBuildEntry.ARCHERY_RANGE;
            case "NATO_HELIPAD", "WARSAW_HELIPAD" -> RtsBuildEntry.SIEGE_WORKSHOP;
            default -> entry;
        };
    }

    public static boolean isMenuEntry(RtsBuildEntry entry) { return baseEntry(entry) != entry; }

    private WarsawBuildingItem(WallSize size, RegistryObject<? extends EntityType<? extends WallEntity>> building,
                               String modelPath) {
        super(new Item.Properties(), size, building);
        this.modelPath = modelPath;
    }

    static List<RegistryObject<WarsawBuildingItem>> register(DeferredRegister<Item> items) {
        return List.of(
                items.register("warsaw_command_post", () -> new WarsawBuildingItem(WallSize.TOWN_CENTER, ModEntities.TOWN_CENTER,
                        "warsaw_command_post")),
                // 保留注册名，避免旧存档和旧配方失效；显示名称改为“储油田”。
                items.register("warsaw_power_plant", () -> new WarsawBuildingItem(WallSize.MONASTERY, ModEntities.MONASTERY,
                        "warsaw_oil_field")),
                items.register("warsaw_barracks", () -> new WarsawBuildingItem(WallSize.BARRACKS, ModEntities.BARRACKS,
                        "warsaw_barracks")),
                items.register("warsaw_vehicle_factory", () -> new WarsawBuildingItem(WallSize.STABLE, ModEntities.STABLE,
                        "warsaw_vehicle_factory")),
                items.register("warsaw_research_center", () -> new WarsawBuildingItem(WallSize.RESEARCH_CENTER, ModEntities.RESEARCH_CENTER,
                        ModEntities.RESEARCH_CENTER.getId().getPath())),
                items.register("warsaw_airport", () -> new WarsawBuildingItem(WallSize.ARCHERY_RANGE, ModEntities.ARCHERY_RANGE,
                        ModEntities.ARCHERY_RANGE.getId().getPath())),
                items.register(POWER_STATION, () -> new WarsawBuildingItem(WallSize.MONASTERY, ModEntities.MONASTERY,
                        "monastery")));
    }

    public String modelPath() { return modelPath; }
    public boolean isPowerStation() { return getWallSize() == WallSize.MONASTERY && modelPath.equals("monastery"); }
    public boolean isOilField() { return getWallSize() == WallSize.MONASTERY && !isPowerStation(); }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}

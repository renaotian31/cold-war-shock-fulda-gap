package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 总览按建筑实体种类分组；共用实体模板的华约建筑需要单独的分组编号。 */
public final class BuildingRoster {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GeneratedMod.MOD_ID);

    private enum WarsawGroup {
        WARSAW_COMMAND_POST("town_center", "command_post"),
        WARSAW_OIL_FIELD("monastery", "oil_field"),
        WARSAW_BARRACKS("barracks", "barracks"),
        WARSAW_VEHICLE_FACTORY("stable", "vehicle_factory"),
        WARSAW_RESEARCH_CENTER("research_center", "research_center"),
        WARSAW_AIRPORT("archery_range", "airport"),
        WARSAW_POWER_STATION("monastery", "power_station");

        final ResourceLocation template;
        final RegistryObject<EntityType<?>> type;

        WarsawGroup(String templatePath, String aliasPath) {
            template = new ResourceLocation("entity_walls", templatePath);
            String path = "roster_warsaw_" + aliasPath;
            // 仅用来给总览分组和传输编号，不能生成实体，也不替换存档中的建筑。
            type = TYPES.register(path, () -> EntityType.Builder.createNothing(MobCategory.MISC)
                    .noSave().noSummon().build(GeneratedMod.MOD_ID + ":" + path));
        }
    }

    private static final WarsawGroup[] WARSAW_GROUPS = WarsawGroup.values();

    private BuildingRoster() {}

    static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    public static EntityType<?> type(WallEntity building) {
        if (WarsawBuilding.powerStation(building)) return WarsawGroup.WARSAW_POWER_STATION.type.get();
        if (WarsawBuilding.isWarsaw(building)) {
            ResourceLocation template = EntityType.getKey(building.getType());
            for (WarsawGroup group : WARSAW_GROUPS) {
                if (group.template.equals(template)) return group.type.get();
            }
        }
        return Helipad.rosterType(building);
    }

    public static String idForEntry(RtsBuildEntry entry) {
        for (WarsawGroup group : WARSAW_GROUPS) {
            if (group.name().equals(entry.name())) return group.type.getId().toString();
        }
        return entry.entityId();
    }

    public static boolean isWarsawCapital(Object id) {
        return WarsawGroup.WARSAW_COMMAND_POST.type.getId().equals(id);
    }
}

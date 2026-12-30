package cn.blockforge.generated.commandablegunners;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 阵营部署箱按已注册的车型工作，不替换来源载具的物品。 */
final class VehicleDeployItems {
    private static final Map<ResourceLocation, RegistryObject<VehicleDeployItem>> BY_VEHICLE = new HashMap<>();

    private VehicleDeployItems() {}

    static List<RegistryObject<VehicleDeployItem>> register(DeferredRegister<Item> items, boolean warsaw) {
        List<RegistryObject<VehicleDeployItem>> entries = new ArrayList<>();
        if (warsaw) {
            // 旧箱子不再展示，但仍能还原旧车；不能把 T-80U 的存档数据加载到 BVM 上。
            registerItem(items, "warsaw_t80u", "mcsp:t80u_kantemir", true);
        }
        for (var vehicle : warsaw ? NatoFactoryRoster.WARSAW : NatoFactoryRoster.VEHICLES) {
            var entry = registerItem(items, vehicle.itemPath(), vehicle.entityId(), warsaw);
            entries.add(entry);
            // 已部署且打过华约标记的旧 BVM 仍可以收成新版部署箱。
            if (WarsawT80bvmIds.ID.equals(vehicle.entityId())) BY_VEHICLE.put(WarsawT80bvmIds.LEGACY_TYPE, entry);
        }
        for (var vehicle : HelipadRoster.vehicles(warsaw)) {
            entries.add(registerItem(items, vehicle.itemPath(), vehicle.entityId(), warsaw));
        }
        if (!warsaw) {
            for (var jet : NatoJet.values()) {
                var item = registerItem(items, jet.itemPath, jet.type.toString(), false);
                entries.add(item);
                if (jet.previousType != null) BY_VEHICLE.put(jet.previousType, item);
            }
        }
        return List.copyOf(entries);
    }

    private static RegistryObject<VehicleDeployItem> registerItem(DeferredRegister<Item> items,
                                                                 String id, String target, boolean warsaw) {
        ResourceLocation key = new ResourceLocation(target);
        var entry = items.register("deploy_" + id, () -> new VehicleDeployItem(key, warsaw));
        BY_VEHICLE.put(key, entry);
        // 只保留另一个扩展仍在使用的旧车回收兼容；独立车型只用自己的编号。
        var replacement = ReplacementVehicles.forPath(id);
        if (replacement != null && replacement.previousId() != null) BY_VEHICLE.put(replacement.previousId(), entry);
        return entry;
    }

    static VehicleDeployItem forVehicle(ResourceLocation key) {
        var entry = BY_VEHICLE.get(key);
        return entry != null && entry.isPresent() ? entry.get() : null;
    }

    static EntityType<?> type(ResourceLocation key) {
        return ForgeRegistries.ENTITY_TYPES.containsKey(key) ? ForgeRegistries.ENTITY_TYPES.getValue(key) : null;
    }

    static void display(List<RegistryObject<VehicleDeployItem>> entries, CreativeModeTab.Output output) {
        for (var entry : entries) if (entry.get().isAvailable()) output.accept(entry.get());
    }
}

package cn.blockforge.generated.commandablegunners;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.Arrays;
import java.util.List;

/** 工厂、部署箱和客户端共用这八个独立车型，不加载扩展包类。 */
public enum WarsawGroundVehicles {
    // 基础实体碰撞箱沿用各原车型的登记尺寸；车身长宽高和实际碰撞形状由模型和车辆配置决定。
    UAZ("warsaw_uaz", 2.0F, 2.0F),
    UAZ_DSHKA("warsaw_uaz_dshka", 2.0F, 2.0F),
    UAZ_SPG9("warsaw_uaz_spg9", 2.0F, 2.0F),
    BTR80("warsaw_btr80", 3.0F, 2.0F),
    BMP1P("warsaw_bmp1p", 3.0F, 2.0F),
    BMP2("warsaw_bmp2", 3.0F, 2.0F),
    T72B3M("warsaw_t72b3m", 4.62F, 2.0F),
    BMP3("warsaw_bmp3", 3.6F, 2.15F);

    private final String path;
    private final float width, height;

    WarsawGroundVehicles(String path, float width, float height) {
        this.path = path;
        this.width = width;
        this.height = height;
    }

    public String path() { return path; }
    String id() { return GeneratedMod.MOD_ID + ":" + path; }

    NatoFactoryRoster.Vehicle order(int seconds, int supply) {
        return new NatoFactoryRoster.Vehicle(path, id(), seconds, supply);
    }

    static WarsawGroundVehicles forPath(String path) {
        for (var entry : values()) if (entry.path.equals(path)) return entry;
        return null;
    }

    static List<RegistryObject<EntityType<WarsawGroundVehicleEntity>>> register(DeferredRegister<EntityType<?>> units) {
        return Arrays.stream(values()).map(entry -> units.register(entry.path,
                () -> EntityType.Builder.<WarsawGroundVehicleEntity>of(WarsawGroundVehicleEntity::new, MobCategory.MISC)
                        .sized(entry.width, entry.height).setTrackingRange(512).setUpdateInterval(2).fireImmune()
                        .build(entry.id()))).toList();
    }
}

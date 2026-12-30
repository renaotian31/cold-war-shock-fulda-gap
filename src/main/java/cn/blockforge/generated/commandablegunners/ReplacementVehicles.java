package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.GeoVehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModifier;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandleProxies;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** 只登记车型。行驶、飞行、乘员、装甲与武器都由主包按车型数据处理。 */
public enum ReplacementVehicles {
    LITTLEBIRD("nato_littlebird", 2F, 2F, true),
    HUEY("nato_huey", 3F, 2F, true),
    AAVP("nato_aavp", 3F, 2F, false),
    MI8("warsaw_mi8", 3.375F, 2.5F, true),
    MI24("warsaw_mi24", 3.375F, 2.5F, true),
    HMMWV("nato_hmmwv", 3F, 2F, false),
    HMMWV_M2("nato_hmmwv_m2", 3F, 2F, false),
    HMMWV_TOW("nato_hmmwv_tow", 3F, 2F, false),
    M3A3("nato_m3a3", "dragonrise_reforge:m3a3", 4F, 2.5F, false),
    AH1F("nato_ah1f", "dragonrise_reforge:ah1f", 4F, 2.9F, true),
    AH64("nato_ah64", "dragonrise_reforge:ah64", 4.5F, 2.4F, true);

    public static final int AAVP_TRACK_LINKS = 90;

    private final String path;
    private final ResourceLocation previousId;
    private final float width, height;
    private final boolean helicopter;

    ReplacementVehicles(String path, float width, float height, boolean helicopter) {
        this(path, null, width, height, helicopter);
    }

    ReplacementVehicles(String path, String previousId, float width, float height, boolean helicopter) {
        this.path = path;
        this.previousId = previousId == null ? null : new ResourceLocation(previousId);
        this.width = width;
        this.height = height;
        this.helicopter = helicopter;
    }

    private String id() { return GeneratedMod.MOD_ID + ":" + path; }
    ResourceLocation previousId() { return previousId; }
    public boolean helicopter() { return helicopter; }
    public boolean warsawRotor() { return this == MI8 || this == MI24; }
    public boolean truck() { return this == HMMWV || this == HMMWV_M2 || this == HMMWV_TOW; }

    private float angleFactor() {
        if (this == M3A3) return 0.25F;
        return truck() || this == AAVP || this == LITTLEBIRD || this == HUEY ? 0.4F : 0F;
    }

    public static ReplacementVehicles forPath(String path) {
        for (var entry : values()) if (entry.path.equals(path)) return entry;
        return null;
    }

    NatoFactoryRoster.Vehicle order(int seconds, int supply) {
        return new NatoFactoryRoster.Vehicle(path, id(), seconds, supply);
    }

    static List<RegistryObject<EntityType<ModelVehicle>>> register(DeferredRegister<EntityType<?>> units) {
        return Arrays.stream(values()).map(entry -> units.register(entry.path,
                () -> EntityType.Builder.<ModelVehicle>of((type, level) -> new ModelVehicle(type, level, entry), MobCategory.MISC)
                        .sized(entry.width, entry.height).setTrackingRange(512).setUpdateInterval(1).fireImmune()
                        .build(entry.id()))).toList();
    }

    public static final class ModelVehicle extends GeoVehicleEntity {
        private final float legacyAngle;
        private final ReplacementVehicles model;

        private ModelVehicle(EntityType<?> type, Level level, ReplacementVehicles entry) {
            super(type, level);
            legacyAngle = TankVersionCompat.legacyRenderer() ? entry.angleFactor() : 0F;
            model = entry;
        }

        public boolean usesTruckControls() { return model.truck(); }

        @Override public int getTrackAnimationLength() {
            return model == AAVP ? AAVP_TRACK_LINKS : super.getTrackAnimationLength();
        }

        @Override public DamageModifier getDamageModifier() {
            DamageModifier rules = super.getDamageModifier();
            // 新版使用数据中的公式，旧版改用其原有的自定义修正器，在基础装甲算完后再乘角度。
            return legacyAngle > 0 ? LegacyArmor.append(this::angledDamage, rules) : rules;
        }

        private Float angledDamage(DamageSource source, Float amount) {
            return getSourceAngle(source, legacyAngle) * amount;
        }
    }

    /** 旧版 custom 的参数是 Kotlin 函数，新版已更换接口；隔离旧接口，防止新版链接失败。 */
    static final class LegacyArmor {
        interface Rule { Float apply(DamageSource source, Float amount); }
        private static final Class<?> FUNCTION;
        private static final MethodHandle CUSTOM, ANGLE;
        static {
            try {
                var lookup = MethodHandles.lookup();
                FUNCTION = Class.forName("kotlin.jvm.functions.Function2");
                CUSTOM = lookup.findVirtual(DamageModifier.class, "custom", MethodType.methodType(DamageModifier.class, FUNCTION));
                ANGLE = lookup.findVirtual(Rule.class, "apply", MethodType.methodType(Float.class, DamageSource.class, Float.class));
            } catch (ReflectiveOperationException ex) {
                throw new ExceptionInInitializerError(ex);
            }
        }

        static DamageModifier append(Rule rule, DamageModifier rules) {
            Object apply = MethodHandleProxies.asInterfaceInstance(FUNCTION, ANGLE.bindTo(rule));
            try {
                return (DamageModifier) CUSTOM.invoke(rules, apply);
            } catch (Throwable ex) {
                throw new IllegalStateException("无法应用载具受击角度修正", ex);
            }
        }
    }
}

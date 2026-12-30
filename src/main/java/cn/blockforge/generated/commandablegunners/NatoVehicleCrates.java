package cn.blockforge.generated.commandablegunners;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/** 两个阵营的外观都只应用于打了标记的副本；保留旧北约存档的标记名。 */
public final class NatoVehicleCrates {
    public static final String PAINT = "commandable_gunners:bradley_paint";

    private static final ResourceLocation MI28 = id("superbwarfare:mi_28");
    private static final ResourceLocation T80U = id("mcsp:t80u_kantemir");
    private static final ResourceLocation WARSAW_T80U = texture("warsaw/t80u");
    private static final ResourceLocation WARSAW_T80BVM = texture("warsaw/t80bvm");
    private static final ResourceLocation LEGACY_MI28 = texture("warsaw/mi28_legacy");
    private static final Map<ResourceLocation, ResourceLocation> PAINTED = Map.ofEntries(
            Map.entry(id("superbwarfare:lav_25"), texture("nato/lav_25")),
            Map.entry(id("dragonrise_reforge:m3a3"), texture("nato/m3a3")),
            Map.entry(id("superbwarfare:mi_28"), texture("warsaw/mi28")));

    private NatoVehicleCrates() {}

    public static ResourceLocation paint(Entity entity) {
        return paint(entity, false);
    }

    public static ResourceLocation paint(Entity entity, boolean legacyRenderer) {
        if (!(entity instanceof Appearance marked) || !marked.commandableGunners$hasBradleyPaint()) return null;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        var jet = NatoJet.forType(key);
        if (jet != null) return jet.texture(legacyRenderer);
        if (legacyRenderer && MI28.equals(key)) return LEGACY_MI28;
        return key == null ? null : PAINTED.get(key);
    }

    // MCSP 自己决定渲染类型，改模型给它的贴图，保留原来的热成像和残骸效果。
    public static ResourceLocation t80uPaint(Entity entity) {
        return markedVehicle(entity, T80U) ? WARSAW_T80U : null;
    }

    public static ResourceLocation t80bvmPaint(Entity entity) {
        return markedVehicle(entity, WarsawT80bvmIds.LEGACY_TYPE) ? WARSAW_T80BVM : null;
    }

    private static boolean markedVehicle(Entity entity, ResourceLocation type) {
        return entity instanceof Appearance marked && marked.commandableGunners$hasBradleyPaint()
                && type.equals(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()));
    }

    private static ResourceLocation texture(String path) {
        return new ResourceLocation(GeneratedMod.MOD_ID, "textures/bedrock/vehicle/" + path + ".png");
    }

    private static ResourceLocation id(String name) {
        return new ResourceLocation(name);
    }

    public interface Appearance {
        boolean commandableGunners$hasBradleyPaint();
        void commandableGunners$setBradleyPaint(boolean enabled);
    }
}

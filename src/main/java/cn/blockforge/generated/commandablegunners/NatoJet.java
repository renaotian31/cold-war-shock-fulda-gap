package cn.blockforge.generated.commandablegunners;

import net.minecraft.resources.ResourceLocation;

/** 部署箱和机场只生成本地战斗机；旧编号只用于识别存量载具。 */
enum NatoJet {
    F16C("f16c", 8),
    F14("f14", 8),
    A10("a10", "superbwarfare:a_10a", 6);

    final String itemPath;
    final ResourceLocation type;
    // 从机尾向前到实体原点的距离，向上取整，避免玩家站在机身碰撞体里。
    final int tailOffset;
    private static final NatoJet[] TYPES = values();
    private final ResourceLocation paint;
    private final ResourceLocation legacyPaint;

    final ResourceLocation previousType;

    NatoJet(String name, int tailOffset) {
        this(name, null, tailOffset);
    }

    NatoJet(String name, String id, int tailOffset) {
        this.itemPath = "nato_" + name;
        this.type = id == null ? new ResourceLocation(GeneratedMod.MOD_ID, itemPath) : new ResourceLocation(id);
        this.previousType = id == null ? new ResourceLocation("dragonrise_reforge", name) : null;
        this.tailOffset = tailOffset;
        String path = "textures/bedrock/vehicle/nato/" + name;
        this.paint = new ResourceLocation(GeneratedMod.MOD_ID, path + ".png");
        // 卓越前线 0.8.9 和 0.8.9.2 的 A-10 展开图不同。
        this.legacyPaint = name.equals("a10") ? new ResourceLocation(GeneratedMod.MOD_ID, path + "_legacy.png") : paint;
    }

    ResourceLocation texture(boolean legacy) {
        return legacy ? legacyPaint : paint;
    }

    static NatoJet forType(ResourceLocation id) {
        for (var jet : TYPES) if (jet.type.equals(id) || (id != null && id.equals(jet.previousType))) return jet;
        return null;
    }
}

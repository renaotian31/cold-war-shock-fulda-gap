package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** 车窗只混合颜色，不写入深度；等车身、驾驶员和外部实体画完后再提交。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class HumveeGlass extends RenderType {
    public static final String BONE = "cg_cabin_glass";
    private record Material(ResourceLocation texture, boolean triangles) {}
    private static final Map<Material, RenderType> TYPES = new HashMap<>();
    private static final Map<RenderType, MultiBufferSource.BufferSource> BUFFERS = new HashMap<>();
    private static boolean collecting;

    private HumveeGlass() {
        super("cg_cabin_glass", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256,
                false, false, () -> {}, () -> {});
    }

    public static ResourceLocation texture(Entity vehicle) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        if (id == null || !GeneratedMod.MOD_ID.equals(id.getNamespace())) return null;
        String stem = switch (id.getPath()) {
            case "nato_hmmwv" -> "nato/humvee";
            case "nato_hmmwv_m2" -> "nato/humvee_m2";
            case "nato_hmmwv_tow" -> "nato/humvee_javelin";
            case "nato_littlebird", "nato_huey", "warsaw_mi8", "warsaw_mi24" -> "replacements/" + id.getPath();
            default -> null;
        };
        return stem == null ? null : new ResourceLocation(GeneratedMod.MOD_ID, "textures/bedrock/vehicle/" + stem + ".png");
    }

    public static RenderType layer(ResourceLocation texture, boolean triangles) {
        return TYPES.computeIfAbsent(new Material(texture, triangles), key -> create("cg_cabin_glass",
                DefaultVertexFormat.NEW_ENTITY, key.triangles() ? VertexFormat.Mode.TRIANGLES : VertexFormat.Mode.QUADS,
                256, false, !key.triangles(), CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new TextureStateShard(key.texture(), false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                        .setCullState(CULL).setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false)));
    }

    public static MultiBufferSource buffers(RenderType type, MultiBufferSource fallback) {
        if (!collecting) return fallback;
        // 每种材质有独立缓冲区，切换车型贴图也不会提前把玻璃画出来。
        return BUFFERS.computeIfAbsent(type, ignored -> MultiBufferSource.immediate(new BufferBuilder(256)));
    }

    @SubscribeEvent
    public static void renderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            collecting = true;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            collecting = false;
            for (var buffer : BUFFERS.values()) buffer.endBatch();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            collecting = false;
        }
    }
}

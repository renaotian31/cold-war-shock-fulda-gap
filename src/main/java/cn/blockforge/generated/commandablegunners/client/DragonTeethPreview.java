package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.DragonTeethLayout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** 从游戏已载入的 SBW 方块模型取面，只给预览上色，不搬运任何模型资源。 */
final class DragonTeethPreview extends RenderType {
    private static final RenderType GHOST = layer("cg_dragon_teeth_ghost", LEQUAL_DEPTH_TEST);
    private static final RenderType INVALID = layer("cg_dragon_teeth_invalid", NO_DEPTH_TEST);
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new BufferBuilder(65536));

    private DragonTeethPreview() {
        super("cg_dragon_teeth_ghost", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true, () -> {}, () -> {});
    }

    private static RenderType layer(String name, DepthTestStateShard depth) {
        return create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setCullState(CULL)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(depth)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    }

    static void draw(RenderLevelStageEvent event, List<BlockPos> cells, IntUnaryOperator colors) {
        var state = DragonTeethLayout.state();
        if (state == null || cells.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(state);
        var random = RandomSource.create(42L);
        var quads = new ArrayList<BakedQuad>(model.getQuads(state, null, random, ModelData.EMPTY, null));
        for (var side : Direction.values()) {
            random.setSeed(42L);
            quads.addAll(model.getQuads(state, side, random, ModelData.EMPTY, null));
        }
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack().last().pose();
        for (var layer : List.of(GHOST, INVALID)) {
            var out = BUFFER.getBuffer(layer);
            for (int i = 0; i < cells.size(); i++) {
                int color = colors.applyAsInt(i);
                if (color == 0 || (color == BarbedWireClient.RED) != (layer == INVALID)) continue;
                var p = cells.get(i);
                float x = (float)(p.getX() - camera.x), y = (float)(p.getY() - camera.y), z = (float)(p.getZ() - camera.z);
                float r = ((color >> 16) & 255) / 255f, g = ((color >> 8) & 255) / 255f, b = (color & 255) / 255f;
                for (var quad : quads) {
                    int[] vertices = quad.getVertices();
                    int stride = vertices.length / 4;
                    float shade = switch (quad.getDirection()) {
                        case UP -> 1f;
                        case DOWN -> .55f;
                        case NORTH, SOUTH -> .86f;
                        case EAST, WEST -> .7f;
                    };
                    for (int j = 0; j < vertices.length; j += stride) {
                        out.vertex(pose, x + Float.intBitsToFloat(vertices[j]), y + Float.intBitsToFloat(vertices[j + 1]),
                                        z + Float.intBitsToFloat(vertices[j + 2]))
                                .color(r * shade, g * shade, b * shade, layer == INVALID ? .29f : .53f).endVertex();
                    }
                }
            }
            BUFFER.endBatch(layer);
        }
    }
}

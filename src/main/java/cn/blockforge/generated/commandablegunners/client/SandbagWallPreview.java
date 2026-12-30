package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.SandbagWall.Layout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** 半透明外壳与逐格边线分开绘制，不会因墙体内部的重叠透明面变浑。 */
final class SandbagWallPreview extends RenderType {
    private static final RenderType FILL = create("cg_sandbag_wall_preview", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 4096, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setCullState(CULL)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new BufferBuilder(65536));

    private SandbagWallPreview() {
        super("cg_sandbag_wall_preview", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, false, () -> {}, () -> {});
    }

    static void draw(RenderLevelStageEvent event, Layout layout, boolean bad) {
        var camera = event.getCamera().getPosition();
        var poses = event.getPoseStack();
        float r = bad ? 1 : .14f, g = bad ? .19f : .57f, b = bad ? .18f : 1;
        poses.pushPose();
        try {
            var faces = BUFFER.getBuffer(FILL);
            for (int first = 0; first < layout.shownLength();) {
                int last = first;
                while (last + 1 < layout.shownLength() && layout.heights().get(last + 1).equals(layout.heights().get(first))) last++;
                var run = layout.slice(first).minmax(layout.slice(last));
                fill(faces, poses.last().pose(), run.move(camera.scale(-1)).deflate(.008), r, g, b);
                first = last + 1;
            }
            BUFFER.endBatch(FILL);
            var layer = RenderType.lines();
            var edges = BUFFER.getBuffer(layer);
            for (int i = 0; i < layout.shownLength(); i++) for (int row = 0; row < 2; row++) for (int y = 0; y < 2; y++) {
                var box = new AABB(layout.cell(i, row, y)).move(camera.scale(-1)).deflate(.009);
                LevelRenderer.renderLineBox(poses, edges, box, r, g, b, .48f);
            }
            BUFFER.endBatch(layer);
        } finally {
            poses.popPose();
        }
    }

    static void drawWire(RenderLevelStageEvent event, java.util.List<net.minecraft.core.BlockPos> cells,
                         java.util.function.IntUnaryOperator colors) {
        if (cells.isEmpty()) return;
        var camera = event.getCamera().getPosition().scale(-1);
        var poses = event.getPoseStack();
        var boxes = new AABB[cells.size()];
        var fill = BUFFER.getBuffer(FILL);
        for (int i = 0; i < cells.size(); i++) {
            var p = cells.get(i);
            var box = new AABB(p.getX() + .035, p.getY() + .025, p.getZ() + .035,
                    p.getX() + .965, p.getY() + .11, p.getZ() + .965).move(camera);
            boxes[i] = box;
            int color = colors.applyAsInt(i);
            fill(fill, poses.last().pose(), box, rgb(color, 16), rgb(color, 8), rgb(color, 0));
        }
        BUFFER.endBatch(FILL);
        var layer = RenderType.lines();
        var edges = BUFFER.getBuffer(layer);
        for (int i = 0; i < boxes.length; i++) {
            int color = colors.applyAsInt(i);
            LevelRenderer.renderLineBox(poses, edges, boxes[i], rgb(color, 16), rgb(color, 8), rgb(color, 0), .68f);
        }
        BUFFER.endBatch(layer);
    }

    private static float rgb(int color, int shift) { return ((color >> shift) & 255) / 255f; }

    private static void fill(VertexConsumer out, Matrix4f matrix, AABB box, float r, float g, float b) {
        float x = (float) box.minX, y = (float) box.minY, z = (float) box.minZ;
        float X = (float) box.maxX, Y = (float) box.maxY, Z = (float) box.maxZ;
        float[][] vertices = {{x,y,z}, {X,y,z}, {X,y,Z}, {x,y,Z}, {x,Y,z}, {X,Y,z}, {X,Y,Z}, {x,Y,Z}};
        int[] faces = {0,1,2,3, 4,7,6,5, 0,4,5,1, 3,2,6,7, 0,3,7,4, 1,5,6,2};
        for (int i : faces) {
            var v = vertices[i];
            out.vertex(matrix, v[0], v[1], v[2]).color(r, g, b, .33f).endVertex();
        }
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.atsuishio.superbwarfare.client.renderer.gun.IglaItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.GeoBone;

import java.io.DataInputStream;
import java.io.IOException;

/** 把原始 Blockbench 网格挂到 9K38 的换弹关节上。 */
public final class StingerRenderer extends IglaItemRenderer {
    private static final ResourceLocation MESH = new ResourceLocation(GeneratedMod.MOD_ID, "models/launcher/fim92_stinger.pmesh");
    private static final ResourceLocation TEXTURE = new ResourceLocation(GeneratedMod.MOD_ID, "textures/item/fim92_stinger.png");

    private static final class Mesh {
        static final byte[][] FACES = load();

        private static byte[][] load() {
            try (var input = new DataInputStream(Minecraft.getInstance().getResourceManager().open(MESH))) {
                return new byte[][]{QuadMesh.read(input), QuadMesh.read(input)};
            } catch (IOException ex) {
                throw new IllegalStateException("Cannot load " + MESH, ex);
            }
        }
    }

    @Override public void renderCubesOfBone(PoseStack pose, GeoBone bone, VertexConsumer consumer,
                                            int light, int overlay, float r, float g, float b, float a) {
        if (bone.isHidden() || (renderPerspective.firstPerson() &&
                com.atsuishio.superbwarfare.event.ClientEventHandler.zoomPos > 0.8)) return;
        int section = switch (bone.getName()) {
            case "0" -> 0;
            case "head" -> 1;
            default -> -1;
        };
        if (section >= 0) draw(section, pose, consumer, light, overlay, r, g, b, a);
    }

    static void drawCarried(PoseStack pose, MultiBufferSource buffers, int light) {
        var consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        for (int i = 0; i < Mesh.FACES.length; i++) {
            draw(i, pose, consumer, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
    }

    private static void draw(int section, PoseStack pose, VertexConsumer consumer, int light, int overlay,
                             float r, float g, float b, float a) {
        pose.pushPose();
        pose.scale(2, 2, 2);
        QuadMesh.draw(Mesh.FACES[section], pose, consumer, light, overlay, r, g, b, a);
        pose.popPose();
    }
}

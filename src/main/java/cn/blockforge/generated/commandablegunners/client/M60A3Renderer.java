package cn.blockforge.generated.commandablegunners.client;

import com.atsuishio.superbwarfare.client.renderer.entity.BasicVehicleRenderer;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;

final class M60A3Renderer extends BasicVehicleRenderer {
    M60A3Renderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(VehicleEntity tank, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        var model = getCurrentModelEntry(pose, tank);
        if (model == null) return;
        RenderType body = BedrockModelRenderTypes.polyMeshCutout(model.getTexture());
        // 只压低不发光的车体网格；环境亮度、炮口火光和其他图层仍由原渲染器处理。
        super.render(tank, yaw, partialTick, pose, type -> {
            VertexConsumer target = buffers.getBuffer(type);
            if (type != body) return target;
            return new VertexConsumerWrapper(target) {
                @Override
                public VertexConsumer color(int red, int green, int blue, int alpha) {
                    return super.color(M60A3PaintLighting.shade(red), M60A3PaintLighting.shade(green),
                            M60A3PaintLighting.shade(blue), alpha);
                }

                @Override
                public void defaultColor(int red, int green, int blue, int alpha) {
                    super.defaultColor(M60A3PaintLighting.shade(red), M60A3PaintLighting.shade(green),
                            M60A3PaintLighting.shade(blue), alpha);
                }
            };
        }, light);
    }

    @Override public boolean hideForTurretControllerWhileZooming() { return true; }
    @Override public float getTrackDistance() { return M60A3Track.DISTANCE; }
    @Override public float getBoneMoveY(float phase) { return M60A3Track.moveY(phase); }
    @Override public float getBoneMoveZ(float phase) { return M60A3Track.moveZ(phase); }
    @Override public float getBoneRotX(float phase) { return M60A3Track.rotateX(phase); }
}

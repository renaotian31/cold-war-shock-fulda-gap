package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Objects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 指挥所根据阵营显示北约或华约模型。 */
final class NatoCommandRenderer extends EntityRenderer<Entity> {
    private static final ResourceLocation NATO_TEXTURE = new ResourceLocation(GeneratedMod.MOD_ID,
            "textures/building/nato_command.png");
    private static final ResourceLocation WARSAW_TEXTURE = new ResourceLocation(GeneratedMod.MOD_ID,
            "textures/building/warsaw_command_post.png");
    private static final RenderType NATO_LAYER = RenderType.entityCutoutNoCull(NATO_TEXTURE);
    private static final RenderType WARSAW_LAYER = RenderType.entityCutoutNoCull(WARSAW_TEXTURE);
    private static final byte[] NATO_MESH = readMesh("nato_command");
    private static final byte[] WARSAW_MESH = readMesh("warsaw_command_post");
    private static final BuildingSignals NATO_SIGNALS = new BuildingSignals("nato_command", NATO_MESH);
    private static final BuildingSignals WARSAW_SIGNALS = new BuildingSignals("warsaw_command_post", WARSAW_MESH);
    private static final float SCALE = 8F;
    private static final float WARSAW_SCALE = 16F;
    private static final NatoBuildingSelection NATO_SELECTION = NatoBuildingSelection.register(
            "town_center", SCALE, NATO_MESH, null);
    private static final NatoBuildingSelection WARSAW_SELECTION = NatoBuildingSelection.register(
            "warsaw_command_post", WARSAW_SCALE, WARSAW_MESH, null);

    NatoCommandRenderer(EntityRendererProvider.Context context) { super(context); }

    private static byte[] readMesh(String asset) {
        String path = "/assets/commandable_gunners/models/building/" + asset + ".mesh";
        try (var in = new DataInputStream(Objects.requireNonNull(
                NatoCommandRenderer.class.getResourceAsStream(path), path))) {
            return QuadMesh.read(in);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read building model: " + path, ex);
        }
    }

    @Override
    public void render(Entity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockPos p = entity.blockPosition();
        boolean warsaw = WarsawBuilding.isWarsaw(entity);
        pose.pushPose();
        pose.translate(p.getX() + 0.5 - entity.getX(), p.getY() - entity.getY(), p.getZ() + (warsaw ? 0.5 : 0) - entity.getZ());
        float scale = warsaw ? WARSAW_SCALE : SCALE;
        pose.scale(scale, scale, scale);
        (warsaw ? WARSAW_SIGNALS : NATO_SIGNALS).draw(entity, pose, buffers,
                warsaw ? WARSAW_LAYER : NATO_LAYER, light, scale, warsaw, false);
        pose.popPose();
    }

    @Override
    public boolean shouldRender(Entity entity, Frustum frustum, double x, double y, double z) {
        boolean warsaw = WarsawBuilding.isWarsaw(entity);
        if (frustum.isVisible((warsaw ? WARSAW_SELECTION : NATO_SELECTION).box(entity).inflate(0.1))) return true;
        var mount = warsaw ? WARSAW_SIGNALS.mount : NATO_SIGNALS.mount;
        BlockPos p = entity.blockPosition();
        return mount != null && frustum.isVisible(mount.bounds(p.getX() + 0.5, p.getY(), p.getZ() + (warsaw ? 0.5 : 0)));
    }

    @Override
    public ResourceLocation getTextureLocation(Entity entity) {
        return WarsawBuilding.isWarsaw(entity) ? WARSAW_TEXTURE : NATO_TEXTURE;
    }
}

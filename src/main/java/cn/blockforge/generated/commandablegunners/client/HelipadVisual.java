package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Objects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class HelipadVisual {
    private static final float SCALE = 8F;
    private static final ResourceLocation TEXTURE = new ResourceLocation(GeneratedMod.MOD_ID, "textures/building/helipad.png");
    private static final byte[] MESH = read();
    private static final BuildingSignals SIGNALS = new BuildingSignals("helipad", MESH);
    static final NatoBuildingSelection SELECTION = NatoBuildingSelection.register("helipad", SCALE, MESH, null);

    private HelipadVisual() {}

    private static byte[] read() {
        String path = "/assets/commandable_gunners/models/building/helipad.mesh";
        try (var in = new DataInputStream(Objects.requireNonNull(HelipadVisual.class.getResourceAsStream(path), path))) {
            return QuadMesh.read(in);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read helipad mesh", ex);
        }
    }

    public static void render(Entity site, PoseStack pose, MultiBufferSource buffers, int light, boolean unfinished) {
        Vec3 center = Vec3.atBottomCenterOf(Helipad.baseAnchor(site)).subtract(site.position());
        pose.pushPose();
        pose.translate(center.x, center.y, center.z);
        pose.scale(SCALE, SCALE, SCALE);
        var layer = unfinished ? RenderType.entityTranslucent(TEXTURE) : RenderType.entityCutout(TEXTURE);
        SIGNALS.draw(site, pose, buffers, layer, light, SCALE, Helipad.side(site) == Helipad.WARSAW, unfinished);
        pose.popPose();
    }

    public static boolean visible(Entity site, Frustum frustum) {
        if (frustum.isVisible(Helipad.box(site))) return true;
        Vec3 center = Vec3.atBottomCenterOf(Helipad.baseAnchor(site));
        return SIGNALS.mount != null && frustum.isVisible(SIGNALS.mount.bounds(center.x, center.y, center.z));
    }
}

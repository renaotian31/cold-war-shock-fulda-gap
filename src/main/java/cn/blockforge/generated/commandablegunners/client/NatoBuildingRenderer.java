package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoFactory;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 北约与华约共用施工实体，但根据实体阵营显示各自的建筑模型。 */
final class NatoBuildingRenderer extends EntityRenderer<Entity> {
    private static final float WARSAW_SCALE = 16F;
    private final ResourceLocation natoTexture;
    private final RenderType natoLayer;
    private final BuildingSignals natoSignals;
    private final byte[] powerLights;
    private final RenderType lightLayer;
    private final ResourceLocation warsawTexture;
    private final RenderType warsawLayer;
    private final BuildingSignals warsawSignals;
    private final byte[][] doors;
    private final float scale;
    private final boolean centered;
    private final NatoBuildingSelection selection;
    private final NatoBuildingSelection warsawSelection;
    private final NatoBuildingSelection legacySelection;
    private final BuildingSignals legacySignals;
    private final byte[][] legacyDoors;

    NatoBuildingRenderer(EntityRendererProvider.Context context, NatoBuildingCollision.Kind kind) {
        super(context);
        scale = kind == NatoBuildingCollision.Kind.AIRPORT ? 40F : 8F;
        centered = kind == NatoBuildingCollision.Kind.FUEL_DEPOT || kind == NatoBuildingCollision.Kind.RESOURCE_GENERATOR;
        String natoAsset = kind.asset;
        natoTexture = new ResourceLocation(GeneratedMod.MOD_ID, "textures/building/" + natoAsset + ".png");
        natoLayer = RenderType.entityCutoutNoCull(natoTexture);
        byte[] natoModel = readMesh("/assets/commandable_gunners/models/building/" + natoAsset + ".mesh");
        natoSignals = new BuildingSignals(natoAsset, natoModel);
        powerLights = kind == NatoBuildingCollision.Kind.POWER ? frontLights(natoModel) : null;
        lightLayer = powerLights == null ? null : RenderType.eyes(natoTexture);
        doors = readDoors(kind.asset);
        selection = NatoBuildingSelection.register(kind.original, scale, natoModel, doors);
        if (kind == NatoBuildingCollision.Kind.FACTORY) {
            String asset = "nato_vehicle_factory_legacy";
            byte[] legacyModel = readMesh("/assets/commandable_gunners/models/building/" + asset + ".mesh");
            legacySignals = new BuildingSignals(asset, legacyModel);
            legacyDoors = readDoors(asset);
            legacySelection = NatoBuildingSelection.register("stable_legacy", scale, legacyModel, legacyDoors);
        } else {
            legacySignals = null;
            legacyDoors = null;
            legacySelection = null;
        }

        String warsawAsset = warsawAsset(kind);
        if (warsawAsset == null) {
            warsawTexture = null;
            warsawLayer = null;
            warsawSignals = null;
            warsawSelection = null;
        } else {
            warsawTexture = new ResourceLocation(GeneratedMod.MOD_ID, "textures/building/" + warsawAsset + ".png");
            warsawLayer = RenderType.entityCutoutNoCull(warsawTexture);
            byte[] warsawModel = readMesh("/assets/commandable_gunners/models/building/" + warsawAsset + ".mesh");
            warsawSignals = new BuildingSignals(warsawAsset, warsawModel);
            warsawSelection = NatoBuildingSelection.register(warsawAsset, WARSAW_SCALE, warsawModel, null);
        }
    }

    // 只提取正面七块斜灯芯，背面同材质的排气口和金属边框不发光。
    private static byte[] frontLights(byte[] mesh) {
        var lights = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < mesh.length; i += QuadMesh.QUAD_BYTES) {
            if (mesh[i + 2] >= 0 || mesh[i + 1] <= 0 || (short)QuadMesh.word(mesh, i + 7) >= 0) continue;
            boolean lens = true;
            for (int j = i + 3; j < i + QuadMesh.QUAD_BYTES; j += 10) {
                int u = QuadMesh.word(mesh, j + 6), v = QuadMesh.word(mesh, j + 8);
                if (u < 146 * 256 - 1 || u > 147 * 256 || v < 205 * 256 - 1 || v > 209 * 256) {
                    lens = false;
                    break;
                }
            }
            if (lens) lights.write(mesh, i, QuadMesh.QUAD_BYTES);
        }
        return lights.toByteArray();
    }

    private static String warsawAsset(NatoBuildingCollision.Kind kind) {
        return switch (kind) {
            case BARRACKS -> "warsaw_barracks";
            case FACTORY -> "warsaw_vehicle_factory";
            case POWER -> "warsaw_oil_field";
            default -> null;
        };
    }

    private static byte[] readMesh(String path) {
        try (var in = new DataInputStream(Objects.requireNonNull(
                NatoBuildingRenderer.class.getResourceAsStream(path), path))) {
            return QuadMesh.read(in);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read building model: " + path, ex);
        }
    }

    private static byte[][] readDoors(String asset) {
        String path = "/assets/commandable_gunners/models/building/" + asset + ".doors";
        try (var raw = NatoBuildingRenderer.class.getResourceAsStream(path)) {
            if (raw == null) return null;
            var in = new DataInputStream(raw);
            var result = new byte[in.readUnsignedByte()][];
            for (int i = 0; i < result.length; i++) result[i] = QuadMesh.read(in);
            return result;
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read building doors: " + path, ex);
        }
    }

    @Override
    public void render(Entity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockPos p = entity.blockPosition();
        boolean warsaw = warsawSignals != null && WarsawBuilding.usesWarsawLayout(entity);
        pose.pushPose();
        pose.translate(p.getX() + 0.5 - entity.getX(), p.getY() - entity.getY(), p.getZ() + (warsaw || centered ? 0.5 : 0) - entity.getZ());
        float renderScale = warsaw ? WARSAW_SCALE : scale;
        pose.scale(renderScale, renderScale, renderScale);
        boolean legacy = !warsaw && legacySignals != null && !NatoBuildingCollision.expandedFactory(entity);
        (warsaw ? warsawSignals : legacy ? legacySignals : natoSignals).draw(entity, pose, buffers,
                warsaw ? warsawLayer : natoLayer, light, renderScale, WarsawBuilding.isWarsaw(entity), false);
        if (!warsaw && powerLights != null && cn.blockforge.generated.commandablegunners.FacilityUpgrade.upgraded(entity)) {
            QuadMesh.draw(powerLights, pose, buffers.getBuffer(lightLayer), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, 0.6F, 1F, 0.85F, 1F);
        }
        var activeDoors = legacy ? legacyDoors : doors;
        if (!warsaw && activeDoors != null) {
            int frame = NatoFactory.doorFrame(entity, activeDoors.length);
            QuadMesh.draw(activeDoors[frame], pose, buffers.getBuffer(natoLayer), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRender(Entity entity, Frustum frustum, double x, double y, double z) {
        boolean warsaw = warsawSignals != null && WarsawBuilding.usesWarsawLayout(entity);
        boolean legacy = !warsaw && legacySignals != null && !NatoBuildingCollision.expandedFactory(entity);
        var modelSelection = warsaw ? warsawSelection : legacy ? legacySelection : selection;
        if (frustum.isVisible(modelSelection.box(entity).inflate(0.1))) return true;
        var mount = (warsaw ? warsawSignals : legacy ? legacySignals : natoSignals).mount;
        BlockPos p = entity.blockPosition();
        return mount != null && frustum.isVisible(mount.bounds(p.getX() + 0.5, p.getY(), p.getZ() + (warsaw || centered ? 0.5 : 0)));
    }

    @Override
    public ResourceLocation getTextureLocation(Entity entity) {
        return warsawSignals != null && WarsawBuilding.usesWarsawLayout(entity) ? warsawTexture : natoTexture;
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.M60A3Entity;
import cn.blockforge.generated.commandablegunners.M113Entity;
import cn.blockforge.generated.commandablegunners.NatoM1A2Entity;
import cn.blockforge.generated.commandablegunners.ReplacementVehicles;
import cn.blockforge.generated.commandablegunners.ReplacementVehicles.ModelVehicle;
import cn.blockforge.generated.commandablegunners.WarsawT80bvmEntity;
import cn.blockforge.generated.commandablegunners.WarsawGroundVehicleEntity;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModel;
import com.atsuishio.superbwarfare.client.renderer.entity.VehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.GeoBone;
import net.minecraft.util.Mth;
import net.minecraftforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.object.Color;

/** 《卓越前线》0.8.9 仍使用 GeckoLib 显示坦克。 */
final class LegacyTankRenderers {
    private LegacyTankRenderers() {}

    static void register(EntityRenderersEvent.RegisterRenderers event) {
        for (var entry : GeneratedMod.WARSAW_GROUND_VEHICLES) {
            event.registerEntityRenderer(entry.get(), context ->
                    new VehicleRenderer<WarsawGroundVehicleEntity>(context, new WarsawGroundModel(entry.getId().getPath())) {});
        }
        for (var entry : GeneratedMod.REPLACEMENT_VEHICLES) {
            event.registerEntityRenderer(entry.get(), context ->
                    new VehicleRenderer<ModelVehicle>(context, new ReplacementModel(entry.getId().getPath())) {
                        @Override public void renderRecursively(PoseStack pose, ModelVehicle vehicle, GeoBone bone,
                                RenderType type, MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
                            if (HumveeGlass.BONE.equals(bone.getName())) {
                                var glass = HumveeGlass.layer(HumveeGlass.texture(vehicle), false);
                                var target = HumveeGlass.buffers(glass, buffers);
                                super.renderRecursively(pose, vehicle, bone, glass, target, target.getBuffer(glass),
                                        reRender, partialTick, light, overlay, red, green, blue, alpha);
                            } else {
                                super.renderRecursively(pose, vehicle, bone, type, buffers, vertices,
                                        reRender, partialTick, light, overlay, red, green, blue, alpha);
                            }
                        }
                    });
        }
        event.registerEntityRenderer(GeneratedMod.M60A3.get(),
                context -> new VehicleRenderer<M60A3Entity>(context, new M60Model()) {
                    @Override
                    public Color getRenderColor(M60A3Entity tank, float partialTick, int light) {
                        int shade = M60A3PaintLighting.BODY_COLOR;
                        return Color.ofRGB(shade, shade, shade);
                    }
                });
        event.registerEntityRenderer(GeneratedMod.NATO_M1A2.get(),
                context -> new VehicleRenderer<NatoM1A2Entity>(context, new AbramsModel()) {});
        event.registerEntityRenderer(GeneratedMod.M113.get(),
                context -> new VehicleRenderer<M113Entity>(context, new M113Model()) {});
        event.registerEntityRenderer(GeneratedMod.WARSAW_T80BVM.get(), context ->
                new VehicleRenderer<WarsawT80bvmEntity>(context, new VehicleModel<WarsawT80bvmEntity>() {
                    @Override public boolean hideForTurretControllerWhileZooming() { return false; }
                }) {});
    }

    private static final class WarsawGroundModel extends VehicleModel<WarsawGroundVehicleEntity> {
        private final LegacyVehicleMesh mesh;

        WarsawGroundModel(String path) { mesh = new LegacyVehicleMesh(path); }

        @Override
        public BakedGeoModel getBakedModel(ResourceLocation location) {
            return mesh.attach(location, super.getBakedModel(location));
        }
    }

    private static final class ReplacementModel extends VehicleModel<ModelVehicle> {
        private final LegacyVehicleMesh mesh;
        private final ReplacementVehicles model;
        private final AavpTrack track;

        ReplacementModel(String path) {
            mesh = new LegacyVehicleMesh(path);
            model = ReplacementVehicles.forPath(path);
            track = model == ReplacementVehicles.AAVP ? new AavpTrack() : null;
        }

        @Override public BakedGeoModel getBakedModel(ResourceLocation location) {
            return mesh.attach(location, super.getBakedModel(location));
        }

        @Override public float getTrackDistance() { return track == null ? super.getTrackDistance() : AavpTrack.DISTANCE; }
        @Override public float getBoneMoveY(float phase) { return track == null ? super.getBoneMoveY(phase) : track.moveY(phase); }
        @Override public float getBoneMoveZ(float phase) { return track == null ? super.getBoneMoveZ(phase) : track.moveZ(phase); }
        @Override public float getBoneRotX(float phase) { return track == null ? super.getBoneRotX(phase) : track.rotateX(phase); }

        @Override public void setCustomAnimations(ModelVehicle vehicle, long id, AnimationState<ModelVehicle> state) {
            super.setCustomAnimations(vehicle, id, state);
            if (!model.helicopter() || vehicle.isWreck()) return;
            float radians = Mth.lerp(state.getPartialTick(), vehicle.getPropellerRotO(), vehicle.getPropellerRot());
            if (model.warsawRotor()) radians = -radians;
            var rotor = getAnimationProcessor().getBone("move_propeller");
            var tail = getAnimationProcessor().getBone("move_tailPropeller");
            if (rotor != null) rotor.setRotY(radians);
            if (tail != null) tail.setRotX(-6 * radians);
        }
    }

    private static final class M60Model extends VehicleModel<M60A3Entity> {
        private final LegacyVehicleMesh mesh = new LegacyVehicleMesh("m60a3");

        @Override
        public BakedGeoModel getBakedModel(ResourceLocation location) {
            return mesh.attach(location, super.getBakedModel(location));
        }

        @Override public boolean hideForTurretControllerWhileZooming() { return true; }
        @Override public float getTrackDistance() { return M60A3Track.DISTANCE; }
        @Override public float getBoneMoveY(float phase) { return M60A3Track.moveY(phase); }
        @Override public float getBoneMoveZ(float phase) { return M60A3Track.moveZ(phase); }
        @Override public float getBoneRotX(float phase) { return M60A3Track.rotateX(phase); }
    }

    private static final class M113Model extends VehicleModel<M113Entity> {
        private final LegacyVehicleMesh mesh = new LegacyVehicleMesh("m113");
        private final M113Track track = new M113Track();

        @Override public BakedGeoModel getBakedModel(ResourceLocation location) {
            return mesh.attach(location, super.getBakedModel(location));
        }

        @Override public float getTrackDistance() { return M113Track.DISTANCE; }
        @Override public float getBoneMoveY(float phase) { return track.moveY(phase); }
        @Override public float getBoneMoveZ(float phase) { return track.moveZ(phase); }
        @Override public float getBoneRotX(float phase) { return track.rotateX(phase); }
    }

    private static final class AbramsModel extends VehicleModel<NatoM1A2Entity> {
        private final VehicleModel<?> original = originalTrackModel();

        @Override public boolean hideForTurretControllerWhileZooming() { return true; }
        @Override public float getTrackDistance() { return original.getTrackDistance(); }
        @Override public float getBoneMoveY(float phase) { return original.getBoneMoveY(phase); }
        @Override public float getBoneMoveZ(float phase) { return original.getBoneMoveZ(phase); }
        @Override public float getBoneRotX(float phase) { return original.getBoneRotX(phase); }

        private static VehicleModel<?> originalTrackModel() {
            // 只复用旧版原车的履带曲线，不把北约版实体传给要求原版实体类型的模型。
            try {
                return (VehicleModel<?>) Class.forName("com.atsuishio.superbwarfare.client.model.entity.M1A2Model")
                        .getConstructor().newInstance();
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("无法加载《卓越前线》0.8.9 的 M1A2 履带模型", ex);
            }
        }
    }
}

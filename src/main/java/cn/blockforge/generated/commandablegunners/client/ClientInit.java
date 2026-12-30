package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.entity_walls.client.CastleWallRenderer;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.TankVersionCompat;
import cn.blockforge.generated.commandablegunners.VehicleDriver;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import ydmsama.hundred_years_war.client.models.HywHumanoidModel;
import ydmsama.hundred_years_war.client.renderer.HywHumanoidRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.client.models.TaczMercenaryModel;
import ydmsama.hundred_years_war.client.render.appearance.UnitAppearances;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;

/** Reuses HYW's TaCZ-aware Steve model and gun pose renderer. */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientInit {
    private static final ResourceLocation TEXTURE = new ResourceLocation("hundred_years_war", "textures/entity/tacz/tacz_default/mercenary/mercenary1.png");
    private ClientInit() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getDelegate(new ResourceLocation("entity_walls", "town_center"))
                .ifPresent(type -> event.registerEntityRenderer(type.value(), NatoCommandRenderer::new));
        for (var kind : NatoBuildingCollision.Kind.values()) registerBuilding(event, kind);
        event.registerEntityRenderer(Helipad.NATO_TYPE.get(), CastleWallRenderer::new);
        event.registerEntityRenderer(Helipad.WARSAW_TYPE.get(), CastleWallRenderer::new);
        event.registerEntityRenderer(GeneratedMod.NATO_F14.get(), context -> new NatoFighterRenderer(context, true));
        event.registerEntityRenderer(GeneratedMod.NATO_F16C.get(), context -> new NatoFighterRenderer(context, false));
        if (TankVersionCompat.legacyRenderer()) {
            LegacyTankRenderers.register(event);
        } else {
            ModernTankRenderers.register(event);
        }
        event.registerEntityRenderer(GeneratedMod.RIFLEMAN.get(), context -> new RiflemanRenderer(context, "woodland"));
        event.registerEntityRenderer(GeneratedMod.US_ENGINEER.get(), context -> new RiflemanRenderer(context, "woodland", false, true));
        event.registerEntityRenderer(GeneratedMod.SOVIET_ENGINEER.get(), context -> new RiflemanRenderer(context, "soviet", false, true));
        event.registerEntityRenderer(GeneratedMod.MACHINE_GUNNER.get(), context -> new RiflemanRenderer(context, "woodland"));
        event.registerEntityRenderer(GeneratedMod.DESERT_RIFLEMAN.get(), context -> new RiflemanRenderer(context, "desert"));
        event.registerEntityRenderer(GeneratedMod.DESERT_MACHINE_GUNNER.get(), context -> new RiflemanRenderer(context, "desert"));
        event.registerEntityRenderer(GeneratedMod.US_MEDIC.get(), context -> new RiflemanRenderer(context, "woodland"));
        event.registerEntityRenderer(GeneratedMod.US_DESERT_MEDIC.get(), context -> new RiflemanRenderer(context, "desert"));
        event.registerEntityRenderer(GeneratedMod.US_SNIPER.get(), context -> new RiflemanRenderer(context, "woodland"));
        event.registerEntityRenderer(GeneratedMod.US_DESERT_SNIPER.get(), context -> new RiflemanRenderer(context, "desert"));
        event.registerEntityRenderer(GeneratedMod.SOVIET.get(), context -> new RiflemanRenderer(context, "soviet"));
        event.registerEntityRenderer(GeneratedMod.SOVIET_MACHINE_GUNNER.get(), context -> new RiflemanRenderer(context, "soviet"));
        event.registerEntityRenderer(GeneratedMod.SOVIET_SUMMER_RIFLEMAN.get(), context -> new RiflemanRenderer(context, "soviet_summer"));
        event.registerEntityRenderer(GeneratedMod.SOVIET_SUMMER_MACHINE_GUNNER.get(), context -> new RiflemanRenderer(context, "soviet_summer"));
        event.registerEntityRenderer(GeneratedMod.SOVIET_MEDIC.get(), context -> new RiflemanRenderer(context, "soviet"));
        event.registerEntityRenderer(GeneratedMod.SOVIET_SUMMER_MEDIC.get(), context -> new RiflemanRenderer(context, "soviet_summer"));
        event.registerEntityRenderer(GeneratedMod.US_ANTI_TANK.get(), context -> new RiflemanRenderer(context, "woodland", true));
        event.registerEntityRenderer(GeneratedMod.US_DESERT_ANTI_TANK.get(), context -> new RiflemanRenderer(context, "desert", true));
        event.registerEntityRenderer(GeneratedMod.US_AIR_DEFENSE.get(), context -> new RiflemanRenderer(context, "woodland", true));
        event.registerEntityRenderer(GeneratedMod.US_DESERT_AIR_DEFENSE.get(), context -> new RiflemanRenderer(context, "desert", true));
        for (var spec : GeneratedMod.WARSAW_INFANTRY) {
            event.registerEntityRenderer(spec.unit.get(), context -> new RiflemanRenderer(context, spec.uniform, spec.launcher()));
        }
        event.registerEntityRenderer(GeneratedMod.VEHICLE_DRIVER.get(), context -> new DriverRenderer(context, "driver"));
        event.registerEntityRenderer(GeneratedMod.SOVIET_DRIVER.get(), context -> new DriverRenderer(context, "soviet_driver"));
        for (var pilot : GeneratedMod.PILOTS) {
            event.registerEntityRenderer(pilot.unit.get(), context -> new DriverRenderer(context, pilot.id));
        }
    }

    private static void registerBuilding(EntityRenderersEvent.RegisterRenderers event, NatoBuildingCollision.Kind kind) {
        if (kind == NatoBuildingCollision.Kind.RESOURCE_GENERATOR) {
            EntityRendererProvider<net.minecraft.world.entity.Entity> factory = context -> new NatoBuildingRenderer(context, kind);
            event.registerEntityRenderer(cn.blockforge.generated.commandablegunners.ResourceGenerator.NATO_TYPE.get(), factory);
            event.registerEntityRenderer(cn.blockforge.generated.commandablegunners.ResourceGenerator.WARSAW_TYPE.get(), factory);
            return;
        }
        String namespace = kind == NatoBuildingCollision.Kind.FUEL_DEPOT ? GeneratedMod.MOD_ID : "entity_walls";
        ForgeRegistries.ENTITY_TYPES.getDelegate(new ResourceLocation(namespace, kind.original))
                .ifPresent(type -> event.registerEntityRenderer(type.value(), context -> new NatoBuildingRenderer(context, kind)));
    }

    private static final class DriverModel extends HywHumanoidModel<VehicleDriver> implements SoldierModel {
        final UnitGeometry geometry;

        DriverModel(ModelPart root, String uniform) {
            this(new UnitGeometry(root, uniform));
        }

        private DriverModel(UnitGeometry geometry) {
            super(geometry.root, false);
            this.geometry = geometry;
            geometry.bind(this);
        }

        @Override public void m_6973_(VehicleDriver unit, float swing, float amount, float age, float yaw, float pitch) {
            SoldierMotion.reset(this);
            super.m_6973_(unit, swing, amount, age, yaw, pitch);
            SoldierMotion.animate(this, unit, swing, amount, age);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay,
                                   float red, float green, float blue, float alpha) {
            ArmorPose.drawing(this, pose);
            try {
                if (!geometry.draw(young, pose, consumer, light, overlay, red, green, blue, alpha))
                    super.renderToBuffer(pose, geometry.uniformConsumer(consumer), light, overlay, red, green, blue, alpha);
            } finally { ArmorPose.drawing(this, null); }
        }
    }

    private static final class DriverRenderer extends HywHumanoidRenderer<VehicleDriver, DriverModel> {
        private final DriverModel soldier;
        private final String uniform;

        DriverRenderer(EntityRendererProvider.Context context, String uniform) {
            this(context, new DriverModel(context.bakeLayer(HywHumanoidModel.LAYER_LOCATION), uniform), uniform);
        }

        private DriverRenderer(EntityRendererProvider.Context context, DriverModel soldier, String uniform) {
            super(context, soldier, soldier, 0.45F, true);
            this.soldier = soldier;
            this.uniform = uniform;
        }

        @Override
        protected void renderUnit(VehicleDriver unit, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            try (var frame = soldier.geometry.armor.begin(unit)) {
                super.renderUnit(unit, yaw, partial, stack, buffers, light);
            }
        }

        @Override
        protected UnitAppearances.Selection selectAppearance(VehicleDriver driver, float partialTick) {
            return null;
        }

        @Override
        public ResourceLocation getTextureLocation(VehicleDriver driver) {
            return soldier.geometry.available() ? soldier.geometry.texture : TEXTURE;
        }

        @Override
        public boolean m_5523_(VehicleDriver driver, Frustum frustum, double x, double y, double z) {
            return !(driver.getVehicle() instanceof VehicleEntity vehicle && vehicle.hidePassenger(driver))
                    && !SoldierDetail.skipShadow(driver, x, y, z)
                    && super.m_5523_(driver, frustum, x, y, z);
        }
    }

    static final class RiflemanRenderer extends HywHumanoidRenderer<TaczMercenaryEntity, TaczMercenaryModel> {
        private final WoodlandGunnerModel soldier;

        UnitGeometry previewGeometry() { return soldier.geometry; }

        RiflemanRenderer(EntityRendererProvider.Context context, String uniform) {
            this(context, uniform, false);
        }

        RiflemanRenderer(EntityRendererProvider.Context context, String uniform, boolean airDefense) {
            this(context, uniform, airDefense, false);
        }

        RiflemanRenderer(EntityRendererProvider.Context context, String uniform, boolean airDefense, boolean engineer) {
            this(context, new WoodlandGunnerModel(context.bakeLayer(TaczMercenaryModel.LAYER_LOCATION), uniform), airDefense, engineer);
        }

        private RiflemanRenderer(EntityRendererProvider.Context context, WoodlandGunnerModel soldier, boolean airDefense, boolean engineer) {
            super(context, soldier, soldier, 0.5F, true);
            this.soldier = soldier;
            if (airDefense) addLayer(new LauncherLayer(this, context.getItemInHandRenderer()));
            if (engineer) addLayer(new EngineerHammerLayer(this, context.getItemInHandRenderer()));
            addLayer(new TrenchRifleLayer(this, context.getItemInHandRenderer()));
        }

        @Override
        protected void renderUnit(TaczMercenaryEntity unit, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            try (var frame = soldier.geometry.armor.begin(unit)) {
                super.renderUnit(unit, yaw, partial, stack, buffers, light);
            }
        }

        @Override
        protected boolean getDefaultSlimModel(TaczMercenaryEntity entity) {
            return false;
        }

        @Override
        protected UnitAppearances.Selection selectAppearance(TaczMercenaryEntity entity, float partialTick) {
            // 各兵种固定使用对应的制服，不用百年战争的随机外观覆盖它。
            return null;
        }

        @Override
        public ResourceLocation getTextureLocation(TaczMercenaryEntity entity) {
            return soldier.geometry.available() ? soldier.geometry.texture : TEXTURE;
        }

        @Override
        public boolean m_5523_(TaczMercenaryEntity entity, Frustum frustum, double x, double y, double z) {
            return !(entity.getVehicle() instanceof VehicleEntity vehicle && vehicle.hidePassenger(entity))
                    && !SoldierDetail.skipShadow(entity, x, y, z)
                    && super.m_5523_(entity, frustum, x, y, z);
        }
    }
}

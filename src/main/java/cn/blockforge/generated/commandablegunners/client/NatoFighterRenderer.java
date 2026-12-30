package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.NatoFighterEntity;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModel;
import com.atsuishio.superbwarfare.client.renderer.entity.VehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/** 两版卓越前线共用的原格式战斗机渲染。只给雄猫增加夜间发光层。 */
final class NatoFighterRenderer extends VehicleRenderer<NatoFighterEntity> {
    private static final ResourceLocation GLOW = new ResourceLocation(GeneratedMod.MOD_ID, "textures/entity/glow/f14_glow.png");

    NatoFighterRenderer(EntityRendererProvider.Context context, boolean tomcat) {
        super(context, new FighterModel(tomcat));
        if (tomcat) addRenderLayer(new GeoRenderLayer<NatoFighterEntity>(this) {
            @Override public void render(PoseStack pose, NatoFighterEntity jet, BakedGeoModel model, RenderType type,
                                         MultiBufferSource buffers, VertexConsumer vertices, float tick, int light, int overlay) {
                var glow = RenderType.eyes(GLOW);
                getRenderer().reRender(model, pose, buffers, jet, glow, buffers.getBuffer(glow), tick,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
            }
        });
    }

    private static final class FighterModel extends VehicleModel<NatoFighterEntity> {
        private final boolean tomcat;

        FighterModel(boolean tomcat) { this.tomcat = tomcat; }

        @Override public TransformContext<NatoFighterEntity> collectTransform(String name) {
            return switch (name) {
                case "wingLB" -> (bone, jet, state) -> bone.setRotX(Mth.DEG_TO_RAD * Mth.lerp(
                        state.getPartialTick(), jet.getFlap2LRotO(), jet.getFlap2LRot()));
                case "wingRB" -> (bone, jet, state) -> bone.setRotX(Mth.DEG_TO_RAD * Mth.lerp(
                        state.getPartialTick(), jet.getFlap2RRotO(), jet.getFlap2RRot()));
                case "weiyiL", "weiyiR" -> (bone, jet, state) -> bone.setRotY(Mth.DEG_TO_RAD * Mth.clamp(Mth.lerp(
                        state.getPartialTick(), jet.getFlap3RotO(), jet.getFlap3Rot()), -20F, 20F));
                // 两架飞机的翼尖导弹骨骼同名，但使用不同武器槽位。
                case "missile1", "missile2" -> rack(tomcat ? "Missile2" : "Missile", name);
                case "cow1", "cow2", "cow3", "cow4", "cow5", "cow6" -> rack("Missile", name);
                case "bomb1", "bomb2" -> rack("Bomb", name);
                case "aim120-1", "aim120-2" -> rack("Missile2", name);
                case "agm65-1", "agm65-2" -> rack("SeekMissile", name);
                // 起落架由骨骼动画驱动，不套用地面载具的 wheelL 等车轮规则。
                default -> null;
            };
        }

        private static TransformContext<NatoFighterEntity> rack(String weapon, String name) {
            int slot = name.charAt(name.length() - 1) - '0';
            return (bone, jet, state) -> {
                var gun = jet.getGunData(weapon);
                bone.setHidden(gun != null && gun.ammo.get() < slot);
            };
        }
    }
}

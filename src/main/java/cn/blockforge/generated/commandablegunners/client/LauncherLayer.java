package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import ydmsama.hundred_years_war.client.models.TaczMercenaryModel;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;

/** 背负时跟随躯干；举起时跟随握枪手，筒口随瞄准转动。 */
final class LauncherLayer extends RenderLayer<TaczMercenaryEntity, TaczMercenaryModel> {
    private final ItemInHandRenderer items;

    LauncherLayer(RenderLayerParent<TaczMercenaryEntity, TaczMercenaryModel> parent, ItemInHandRenderer items) {
        super(parent);
        this.items = items;
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, TaczMercenaryEntity entity,
                                 float swing, float amount, float partial, float age, float yaw, float pitch) {
        if (!(entity instanceof LauncherGunner unit) || unit.isInvisible()) return;
        var model = getParentModel();
        var drop = CorpsePose.looseLauncher(unit, model);
        boolean raised = drop == null && unit.launcherRaised();
        pose.pushPose();
        try {
            if (drop != null) {
                // 筒身原本就沿 Z 轴。按各模型的底面放平，而不是用背在身上的角度。
                if (!groundPose(drop, pose, unit)) return;
            } else if (raised) {
                placeInHand(pose, model, unit);
            } else {
                if (!CorpsePose.attach(model, model.body, pose)) model.body.translateAndRotate(pose);
                placeOnBack(pose, unit);
            }
            if (unit.stinger()) {
                StingerRenderer.drawCarried(pose, buffers, light);
            } else if (unit.natoAntiTank()) {
                LauncherRenderer.draw(pose, buffers, light, OverlayTexture.NO_OVERLAY,
                        raised ? unit.swapProgress(partial) : 1);
            } else {
                items.renderItem(unit, unit.launcherStack(), ItemDisplayContext.NONE, false, pose, buffers, light);
            }
        } finally {
            pose.popPose();
        }
    }

    private static boolean groundPose(FallenArmor.Drop drop, PoseStack pose, LauncherGunner unit) {
        if (unit.stinger()) return drop.placeLauncher(pose, .90F, -.092F, -.492F, .334F);
        if (unit.natoAntiTank()) return drop.placeLauncher(pose, .44F, 0, -.371F, 0);
        // 两款《卓越前线》武器沿用自身绘制，补偿模型枢轴与底面之间的距离。
        if (unit.airDefense()) return drop.placeLauncher(pose, .44F, .133F, -.14F, .29F);
        return drop.placeLauncher(pose, .44F, .013F, -.31F, -.27F);
    }

    private static void placeInHand(PoseStack pose, TaczMercenaryModel model, LauncherGunner unit) {
        var hand = new PoseStack();
        HumanoidArm arm = unit.getMainArm();
        model.translateToHand(arm, hand);
        // 普通手持物品层的握点，换算到手臂坐标：手掌末端、靠身体的一侧。
        hand.translate(arm == HumanoidArm.RIGHT ? -1 / 16F : 1 / 16F, 10 / 16F, -2 / 16F);
        var grip = hand.last().pose();
        pose.translate(grip.m30(), grip.m31(), grip.m32());

        // 只取手掌的位置。筒口随瞄准转动，不把手腕的倾斜再叠上去。
        pose.mulPose(Axis.YP.rotation(Mth.clamp(model.head.yRot, -0.9F, 0.9F)));
        pose.mulPose(Axis.XP.rotation(Mth.clamp(model.head.xRot, -1.35F, 1.35F)));
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        float size = unit.stinger() ? 0.90F : 0.52F;
        pose.scale(size, size, size);

        // 各模型的原点不同，按模型像素将握把或筒身下缘对在手掌上。
        if (unit.stinger()) pose.translate(0, 5.5 / 16, 0);
        else if (unit.natoAntiTank()) pose.translate(0, 9.5 / 16, 11 / 16F);
        else if (unit.airDefense()) pose.translate(-4 / 16F, -1.7 / 16, 9.3 / 16);
        else pose.translate(0, 2.4 / 16, 3.6 / 16);
    }

    private static void placeOnBack(PoseStack pose, LauncherGunner unit) {
        if (unit.stinger()) {
            pose.translate(-0.14, 0.66, 0.38);
            pose.mulPose(Axis.ZP.rotationDegrees(-65));
            pose.mulPose(Axis.YP.rotationDegrees(90));
            pose.scale(0.90F, 0.90F, 0.90F);
        } else {
            pose.translate(-0.04, 0.37, unit.airDefense() ? 0.27 : 0.36);
            pose.mulPose(Axis.ZP.rotationDegrees(-59));
            pose.mulPose(Axis.YP.rotationDegrees(90));
            if (!unit.airDefense()) pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.scale(0.44F, 0.44F, 0.44F);
        }
    }
}

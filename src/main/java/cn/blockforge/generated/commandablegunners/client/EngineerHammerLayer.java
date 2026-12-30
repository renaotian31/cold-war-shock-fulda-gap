package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.EngineerUnit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.item.ItemDisplayContext;
import ydmsama.hundred_years_war.client.models.TaczMercenaryModel;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;

/** 闲置时把同一把锤子挂在背上；施工时由原本的手持物品层绘制。 */
final class EngineerHammerLayer extends RenderLayer<TaczMercenaryEntity, TaczMercenaryModel> {
    private final ItemInHandRenderer items;

    EngineerHammerLayer(RenderLayerParent<TaczMercenaryEntity, TaczMercenaryModel> parent, ItemInHandRenderer items) {
        super(parent);
        this.items = items;
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, TaczMercenaryEntity entity,
                                  float swing, float amount, float partial, float age, float yaw, float pitch) {
        if (!(entity instanceof EngineerUnit unit) || unit.isBuilding() || unit.isTrenchDigging() || unit.isInvisible()) return;
        var model = getParentModel();
        pose.pushPose();
        try {
            if (!CorpsePose.attach(model, model.body, pose)) model.body.translateAndRotate(pose);
            pose.translate(0, 0.41, 0.34);
            pose.mulPose(Axis.ZP.rotationDegrees(32));
            pose.mulPose(Axis.XP.rotationDegrees(180));
            pose.scale(0.97F, 0.97F, 0.97F);
            items.renderItem(unit, unit.hammer(), ItemDisplayContext.NONE, false, pose, buffers, light);
        } finally {
            pose.popPose();
        }
    }
}

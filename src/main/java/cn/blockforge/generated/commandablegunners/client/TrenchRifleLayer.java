package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import ydmsama.hundred_years_war.client.models.TaczMercenaryModel;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;

/** 展示真实装备，但不换手持槽，施工结束不必还原或补发武器。 */
final class TrenchRifleLayer extends RenderLayer<TaczMercenaryEntity, TaczMercenaryModel> {
    private final ItemInHandRenderer items;

    TrenchRifleLayer(RenderLayerParent<TaczMercenaryEntity, TaczMercenaryModel> parent, ItemInHandRenderer items) {
        super(parent);
        this.items = items;
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, TaczMercenaryEntity entity,
                                 float swing, float amount, float partial, float age, float yaw, float pitch) {
        if (!(entity instanceof CommandableGunner unit) || !unit.isTrenchDigging() || unit.isInvisible()) return;
        var weapon = unit.getItemBySlot(EquipmentSlot.MAINHAND);
        if (weapon.isEmpty()) return;
        pose.pushPose();
        try {
            getParentModel().body.translateAndRotate(pose);
            // FIXED 展示姿势的枪口沿 -X；转到躯干的上方（-Y），同时让弹夹朝背外（+Z）。
            pose.translate(-.21, .35, .27);
            pose.mulPose(Axis.ZP.rotationDegrees(90));
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.scale(.83F, .83F, .83F);
            items.renderItem(unit, weapon, ItemDisplayContext.FIXED, false, pose, buffers, light);
        } finally { pose.popPose(); }
    }
}

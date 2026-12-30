package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.SovietSniper;
import com.atsuishio.superbwarfare.client.model.item.CustomGunModel;
import com.atsuishio.superbwarfare.client.renderer.CustomGunRenderer;
import com.atsuishio.superbwarfare.client.renderer.gun.SvdItemRenderer;
import com.atsuishio.superbwarfare.item.gun.GunGeoItem;
import com.atsuishio.superbwarfare.item.gun.sniper.SvdItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

@Mixin(value = SvdItemRenderer.class, remap = false)
public abstract class SvdScopeMixin extends CustomGunRenderer<SvdItem> {
    protected SvdScopeMixin(GeoModel<SvdItem> model) { super(model); }

    // 原渲染器只读取本地玩家的手持枪，画其他实体时会隐藏所有镜座。只恢复单位配发的原装镜。
    @Inject(method = "renderRecursively", at = @At(value = "INVOKE",
            target = "Lcom/atsuishio/superbwarfare/client/renderer/CustomGunRenderer;renderRecursively(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/Item;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZFIIFFFF)V"))
    private void commandableGunners$showPso(PoseStack pose, SvdItem item, GeoBone bone, RenderType type,
                                           MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                           float partialTick, int light, int overlay, float red, float green,
                                           float blue, float alpha, CallbackInfo ci) {
        if ("Scope2".equals(bone.getName()) && renderPerspective == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && SovietSniper.isIssuedPso(currentItemStack)) {
            bone.setHidden(false);
        }
    }

    @Mixin(value = CustomGunRenderer.class, remap = false)
    public abstract static class FullModel<T extends GunGeoItem & GeoAnimatable> extends GeoItemRenderer<T> {
        protected FullModel(GeoModel<T> model) { super(model); }

        // 新旧版判断界面的方法不同，但都通过这两个接口读取简化资源。
        // 简化版 SVD 没有 Scope2，所以配发枪的模型和贴图成对切换。
        @Redirect(method = "defaultRender(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/atsuishio/superbwarfare/item/gun/GunGeoItem;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/VertexConsumer;FFI)V",
                at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/client/model/item/CustomGunModel;getLODModelResource(Lcom/atsuishio/superbwarfare/item/gun/GunGeoItem;)Lnet/minecraft/resources/ResourceLocation;"))
        private ResourceLocation commandableGunners$keepSightModel(CustomGunModel<T> model, T gun) {
            return commandableGunners$needsFullSvd() ? model.getModelResource(gun) : model.getLODModelResource(gun);
        }

        @Redirect(method = "getTextureLocation(Lcom/atsuishio/superbwarfare/item/gun/GunGeoItem;)Lnet/minecraft/resources/ResourceLocation;",
                at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/client/model/item/CustomGunModel;getLODTextureResource(Lcom/atsuishio/superbwarfare/item/gun/GunGeoItem;)Lnet/minecraft/resources/ResourceLocation;"))
        private ResourceLocation commandableGunners$keepSightTexture(CustomGunModel<T> model, T gun) {
            return commandableGunners$needsFullSvd() ? model.getTextureResource(gun) : model.getLODTextureResource(gun);
        }

        @Unique
        private boolean commandableGunners$needsFullSvd() {
            return renderPerspective == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    && SovietSniper.isIssuedPso(currentItemStack);
        }
    }
}

package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.VehicleDriver;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.client.render.InfantryLod;
import ydmsama.hundred_years_war.client.render.appearance.DynamicAppearanceAtlasPool;

@Mixin(value = InfantryLod.class, remap = false)
abstract class VisceralUnitDrawMixin {
    @Shadow public abstract void end();

    @Inject(method = "begin(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/resources/ResourceLocation;FLnet/minecraft/client/renderer/MultiBufferSource;Lydmsama/hundred_years_war/client/render/appearance/DynamicAppearanceAtlasPool$View;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void commandableGunners$drawBodyParts(LivingEntity entity, ResourceLocation texture, float partialTick,
                                                  MultiBufferSource buffer, DynamicAppearanceAtlasPool.View appearance,
                                                  CallbackInfo callback) {
        if ((entity instanceof CommandableGunner || entity instanceof VehicleDriver) && ModList.get().isLoaded("visceral")) {
            // 简化模型会跳过 ModelPart，Visceral 无法把伤口定位到制服上。
            end();
            callback.cancel();
        }
    }
}

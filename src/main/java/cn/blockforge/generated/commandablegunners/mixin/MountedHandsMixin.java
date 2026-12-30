package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.MountedHands;
import cn.blockforge.generated.commandablegunners.EngineerUnit;
import cn.blockforge.generated.commandablegunners.CommandableGunner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LivingEntity.class, remap = false)
abstract class MountedHandsMixin {
    @Inject(method = "m_21205_()Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"), cancellable = true)
    private void cg$showConstructionHammer(CallbackInfoReturnable<ItemStack> result) {
        // 不替换存档中的枪，不会扣掉玩家交给工程兵的装备。
        if ((Object)this instanceof CommandableGunner unit && unit.level().isClientSide) {
            if (unit.isTrenchDigging()) result.setReturnValue(Items.IRON_SHOVEL.getDefaultInstance());
            else if (unit instanceof EngineerUnit engineer && engineer.isBuilding()) result.setReturnValue(engineer.hammer());
        }
    }

    @Inject(method = {"m_21205_()Lnet/minecraft/world/item/ItemStack;", "m_21206_()Lnet/minecraft/world/item/ItemStack;"},
            at = @At("RETURN"), cancellable = true, require = 2)
    private void commandableGunners$stowMountedGun(CallbackInfoReturnable<ItemStack> result) {
        ItemStack original = result.getReturnValue();
        ItemStack visible = MountedHands.visibleGun((LivingEntity) (Object) this, original);
        if (visible != original) result.setReturnValue(visible);
    }
}

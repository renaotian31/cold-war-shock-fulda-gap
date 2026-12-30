package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.entity_walls.BuildCost;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BuildCost.Material.class, remap = false)
abstract class NatoSupplyMaterialMixin {
    @Inject(method = "displayStack", at = @At("HEAD"), cancellable = true)
    private void cg$icon(CallbackInfoReturnable<ItemStack> cir) {
        if (((Enum<?>)(Object)this).name().equals("NATO_SUPPLY")) {
            cir.setReturnValue(new ItemStack(GeneratedMod.SUPPLY_POINT.get()));
        }
    }

    @Inject(method = "counts", at = @At("HEAD"), cancellable = true)
    private void cg$counts(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (((Enum<?>)(Object)this).name().equals("NATO_SUPPLY")) {
            cir.setReturnValue(GeneratedMod.SUPPLY_POINT.isPresent() && stack.is(GeneratedMod.SUPPLY_POINT.get()));
        }
    }
}

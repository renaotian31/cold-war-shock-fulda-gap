package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.BuildCost;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cn.blockforge.generated.entity_walls.RaidManager", remap = false)
abstract class NatoSupplyEconomyMixin {
    @Inject(method = "wealthPerUnit", at = @At("HEAD"), cancellable = true)
    private static void cg$supplyWealth(BuildCost.Material material, CallbackInfoReturnable<Integer> cir) {
        if (material != null && material.name().equals("NATO_SUPPLY")) cir.setReturnValue(0);
    }

    @Mixin(targets = "cn.blockforge.generated.entity_walls.StrongholdEconomy", remap = false)
    abstract static class StrongholdLabel {
        @Inject(method = "materialLabel", at = @At("HEAD"), cancellable = true)
        private static void cg$supplyLabel(BuildCost.Material material, CallbackInfoReturnable<String> cir) {
            if (material != null && material.name().equals("NATO_SUPPLY")) {
                cir.setReturnValue(Component.translatable(material.translationKey()).getString());
            }
        }
    }
}

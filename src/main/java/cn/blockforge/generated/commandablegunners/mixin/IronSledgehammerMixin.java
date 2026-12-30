package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.IronSledgehammer;
import cn.blockforge.generated.entity_walls.ModCombatEvents;
import cn.blockforge.generated.entity_walls.UnfinishedTowerEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = UnfinishedTowerEntity.class, remap = false)
abstract class IronSledgehammerMixin {
    @Redirect(method = "m_6096_", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;m_150930_(Lnet/minecraft/world/item/Item;)Z"))
    private boolean cg$allowHammerConstruction(ItemStack stack, Item crusher) {
        return IronSledgehammer.matchesCrusher(stack, crusher);
    }

    @Mixin(value = ModCombatEvents.class, remap = false)
    abstract static class Combat {
        @Redirect(method = "isWallCrusherSwing", at = @At(value = "INVOKE", target =
                "Lcn/blockforge/generated/entity_walls/ModCombatEvents;isItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/Item;)Z"))
        private static boolean cg$matchCrusherRules(ItemStack stack, Item crusher) {
            return IronSledgehammer.matchesCrusher(stack, crusher);
        }
    }
}

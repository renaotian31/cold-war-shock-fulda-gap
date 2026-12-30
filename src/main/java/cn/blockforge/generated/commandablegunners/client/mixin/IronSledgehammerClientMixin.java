package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.IronSledgehammer;
import cn.blockforge.generated.entity_walls.client.VanillaBuildPlacement;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = VanillaBuildPlacement.class, remap = false)
abstract class IronSledgehammerClientMixin {
    @Redirect(method = "handleRawMouseButton", require = 2, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;m_150930_(Lnet/minecraft/world/item/Item;)Z"))
    private static boolean cg$useEitherHammer(ItemStack stack, Item crusher) {
        return IronSledgehammer.matchesCrusher(stack, crusher);
    }
}

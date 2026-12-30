package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.UnitDisarm;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 保留 Visceral 原有的伤势与掉落，只把掉下来的枪从单位补发流程中移除。 */
@Pseudo
@Mixin(targets = "dev.tomer.visceral.hit.StrongHits", remap = false)
abstract class VisceralDisarmMixin {
    @Redirect(method = "knockOutWeapon", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;m_41777_()Lnet/minecraft/world/item/ItemStack;", remap = false), require = 0)
    private static ItemStack commandableGunners$disarm(ItemStack held, Mob mob, @Coerce Object hit,
                                                        @Coerce Object region, float roll) {
        return UnitDisarm.copyForDrop(mob, held);
    }

    @Redirect(method = "dropFromHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;m_41777_()Lnet/minecraft/world/item/ItemStack;", remap = false), require = 0)
    private static ItemStack commandableGunners$dropFromHand(ItemStack held, Mob mob, EquipmentSlot slot,
                                                             ItemStack original) {
        return UnitDisarm.copyForDrop(mob, held);
    }
}

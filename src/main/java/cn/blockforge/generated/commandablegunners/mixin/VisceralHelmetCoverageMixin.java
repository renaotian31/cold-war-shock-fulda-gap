package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.HelmetCoverage;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 让 Visceral 用本模组头盔的真实开口，而不是默认的护甲外形。 */
@Pseudo
@Mixin(targets = "dev.tomer.visceral.combat.armour.ArmourCoverage", remap = false)
abstract class VisceralHelmetCoverageMixin {
    @Inject(method = "ownCoverage", at = @At("HEAD"), cancellable = true, require = 0)
    private static void commandableGunners$hasCoverage(ItemStack stack, EquipmentSlot slot, @Coerce Object region,
                                                             CallbackInfoReturnable<Boolean> result) {
        if (HelmetCoverage.knows(ForgeRegistries.ITEMS.getKey(stack.getItem()), slot, region)) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "covers(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/world/entity/EquipmentSlot;Ldev/tomer/visceral/combat/BodyRegion;IFF)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void commandableGunners$testCoverage(ResourceLocation item, EquipmentSlot slot, @Coerce Object region,
                                                        int face, float u, float v, CallbackInfoReturnable<Boolean> result) {
        if (HelmetCoverage.knows(item, slot, region)) result.setReturnValue(HelmetCoverage.covers(item, face, u, v));
    }
}

package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoBuildingProgress;
import cn.blockforge.generated.entity_walls.FactionProgress;
import cn.blockforge.generated.entity_walls.Prereqs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FactionProgress.class, remap = false)
abstract class NatoTrainingProgressMixin {
    @Inject(method = "bitsOf", at = @At("RETURN"), cancellable = true)
    private static void cg$mask(net.minecraft.world.entity.Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (entity != null) cir.setReturnValue(cir.getReturnValueI() | NatoBuildingProgress.completedBit(entity));
    }

    @Mixin(value = Prereqs.class, remap = false)
    abstract static class TrainingToken {
        @Inject(method = "tokenMet", at = @At("HEAD"), cancellable = true)
        private static void cg$skipRetiredResearch(String token, int mask, long levels,
                                                   CallbackInfoReturnable<Boolean> cir) {
            String key = token.trim().toLowerCase(java.util.Locale.ROOT);
            if (key.indexOf(':') < 0 || key.endsWith(":research_center")) cir.setReturnValue(true);
        }

        @Inject(method = "bitOfFamily", at = @At("HEAD"), cancellable = true)
        private static void cg$token(String family, CallbackInfoReturnable<Integer> cir) {
            int bit = NatoBuildingProgress.trainingBit(family);
            if (bit != 0) cir.setReturnValue(bit);
        }
    }
}

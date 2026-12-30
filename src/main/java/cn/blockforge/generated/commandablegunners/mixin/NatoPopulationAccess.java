package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.RuralPopulation;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RuralPopulation.class, remap = false)
abstract class NatoPopulationAccess {
    // 旧的全阵营农田、军队人口既不能拒绝入队，也不能阻止交付。
    @Inject(method = "allows", at = @At("HEAD"), cancellable = true)
    private static void cg$retirePopulationLimit(WallEntity building, UnitProduction entry, boolean reserve,
                                                 CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }
}

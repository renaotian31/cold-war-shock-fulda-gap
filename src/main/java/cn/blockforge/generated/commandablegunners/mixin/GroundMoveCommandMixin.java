package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.MarchFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.FormationManager;

@Mixin(value = FormationManager.class, remap = false)
abstract class GroundMoveCommandMixin {
    // 两条入口分别创建普通移动和编队移动，选区与指挥棒共用。
    @Redirect(method = {"moveEntitiesTo(ILjava/util/List;Lnet/minecraft/core/BlockPos;Ljava/util/UUID;)V",
                         "formMoveEntity(Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;Lnet/minecraft/core/BlockPos;ILjava/util/UUID;D)V"},
            at = @At(value = "INVOKE", target = "Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;clearCommandedGoals()V"),
            require = 2)
    private static void commandableGunners$keepAttack(BaseCombatEntity unit) {
        MarchFire.replaceMovement(unit);
    }
}

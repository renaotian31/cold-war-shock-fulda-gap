package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.MarchPace;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFormationManager;
import java.util.List;
import java.util.function.Consumer;

@Mixin(value = MarchFormationManager.class, remap = false)
abstract class MarchPaceMixin {
    @Inject(method = "start(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/List;Ljava/util/function/Consumer;)V", at = @At("HEAD"), cancellable = true)
    private static void cg$checkMarch(ServerPlayer player, List<BaseCombatEntity> units, Consumer<BaseCombatEntity> receipt,
                                      org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!cn.blockforge.generated.commandablegunners.FormationRules.allows(MarchFormationManager.expandSelection(player, units))) ci.cancel();
    }

    @Inject(method = "moveSelected(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/List;Lnet/minecraft/core/BlockPos;ZZLjava/util/function/Consumer;)Ljava/util/List;", at = @At("HEAD"))
    private static void commandableGunners$pace(ServerPlayer player, List<BaseCombatEntity> units, BlockPos pos,
                                               boolean queued, boolean attack, Consumer<BaseCombatEntity> receipt,
                                               CallbackInfoReturnable<List<BaseCombatEntity>> result) {
        MarchPace.order(units, pos, queued, attack);
    }
}

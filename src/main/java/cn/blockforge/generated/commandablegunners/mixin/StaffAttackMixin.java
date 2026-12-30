package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.MarchFire;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;
import ydmsama.hundred_years_war.main.network.packets.CommandStaffAttackPacket;

@Mixin(value = CommandStaffAttackPacket.class, remap = false)
abstract class StaffAttackMixin {
    @Redirect(method = "lambda$handle$1", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/entity/utils/Headquarters;canAttack(Lnet/minecraft/server/level/ServerPlayer;Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean commandableGunners$needsAttackGoal(ServerPlayer player, BaseCombatEntity unit, LivingEntity target) {
        return Headquarters.canAttack(player, unit, target) && !MarchFire.takeAttack(player, unit, target);
    }
}

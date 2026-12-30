package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.MarchFire;
import cn.blockforge.generated.commandablegunners.RtsOrders;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.network.packets.TargetUpdatePacket;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

@Mixin(value = TargetUpdatePacket.class, remap = false)
abstract class AttackOrderMixin {
    @Shadow @Final private UUID targetUUID;

    @Redirect(method = "handle", at = @At(value = "INVOKE", target =
            "Lnet/minecraftforge/network/NetworkEvent$Context;enqueueWork(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<Void> commandableGunners$recordAttack(NetworkEvent.Context context, Runnable work) {
        return context.enqueueWork(() -> {
            if (!RtsOrders.interceptAttack(context.getSender(), work)) work.run();
        });
    }

    @Shadow @Final private boolean queueMode;

    // 两种攻击都先执行原版的权限和敌我校验，再分流，避免排队模式绕过姿态保护。
    @Redirect(method = "lambda$handle$2", at = @At(value = "INVOKE", ordinal = 0, target =
            "Ljava/util/List;removeIf(Ljava/util/function/Predicate;)Z"))
    private static boolean commandableGunners$splitAttack(List<BaseCombatEntity> units, Predicate<BaseCombatEntity> reject,
            NetworkEvent.Context context, TargetUpdatePacket packet) {
        boolean removed = units.removeIf(reject);
        ServerPlayer player = context.getSender();
        var order = (AttackOrderMixin)(Object)packet;
        if (player == null || !(player.serverLevel().getEntity(order.targetUUID) instanceof LivingEntity target)) return removed;
        boolean queued = order.queueMode;
        return units.removeIf(unit -> MarchFire.takeAttack(player, unit, target, queued)) || removed;
    }
}

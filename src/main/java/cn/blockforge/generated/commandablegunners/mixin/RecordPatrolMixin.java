package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RoutePreview;
import cn.blockforge.generated.commandablegunners.RtsOrders;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.network.packets.PatrolPointPacket;
import ydmsama.hundred_years_war.main.utils.BlockTargetingHelper;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

@Mixin(value = PatrolPointPacket.class, remap = false)
abstract class RecordPatrolMixin {
    @Shadow @Final private BlockHitResult hitResult;

    @Redirect(method = "handle", at = @At(value = "INVOKE", target =
            "Lnet/minecraftforge/network/NetworkEvent$Context;enqueueWork(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<Void> commandableGunners$patrol(NetworkEvent.Context context, Runnable work,
            PatrolPointPacket packet, Supplier<NetworkEvent.Context> sender) {
        return context.enqueueWork(() -> {
            var player = context.getSender();
            if (player != null && RtsOrders.tracking(player)) {
                var hit = ((RecordPatrolMixin)(Object)packet).hitResult;
                if (RtsOrders.intercept(player, BlockTargetingHelper.resolveCommandTargetPos(player.serverLevel(), hit),
                        RoutePreview.Kind.PATROL, work)) return;
            }
            work.run();
        });
    }
}

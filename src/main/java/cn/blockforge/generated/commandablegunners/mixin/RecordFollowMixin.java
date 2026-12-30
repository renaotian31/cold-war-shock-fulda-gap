package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RtsOrders;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.network.packets.FollowTargetPacket;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** 保存真实的跟随对象，出壕后仍由原本的跟随和登车系统执行。 */
@Mixin(value = FollowTargetPacket.class, remap = false)
abstract class RecordFollowMixin {
    @Shadow @Final private UUID targetUUID;
    @Shadow @Final private boolean queueMode;

    @Redirect(method = "handle", at = @At(value = "INVOKE", target =
            "Lnet/minecraftforge/network/NetworkEvent$Context;enqueueWork(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<Void> cg$followAfterTrench(NetworkEvent.Context context, Runnable work,
                                                               FollowTargetPacket packet, Supplier<NetworkEvent.Context> supplier) {
        var request = (RecordFollowMixin)(Object)packet;
        // 延后执行的任务只捕获字段值，避免在运行时加载 Mixin 类本身。
        UUID target = request.targetUUID;
        boolean queued = request.queueMode;
        return context.enqueueWork(() -> {
            if (!RtsOrders.interceptFollow(context.getSender(), target, queued, work)) work.run();
        });
    }
}

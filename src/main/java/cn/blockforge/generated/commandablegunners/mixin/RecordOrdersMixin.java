package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RtsOrders;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.network.packets.*;

import java.util.concurrent.CompletableFuture;

/** 保留百年战争原本的命令校验和执行，只改变交给选区的时机。 */
@Mixin(value = {CommandPacket.class, DismountSelectedPacket.class,
        DraggedFormationPacket.class, FormationFacingUpdatePacket.class}, remap = false)
abstract class RecordOrdersMixin {
    @Redirect(method = "handle", at = @At(value = "INVOKE", target =
            "Lnet/minecraftforge/network/NetworkEvent$Context;enqueueWork(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<Void> commandableGunners$defer(NetworkEvent.Context context, Runnable work) {
        return context.enqueueWork(() -> {
            if (!RtsOrders.intercept(context.getSender(), null, work)) work.run();
        });
    }
}

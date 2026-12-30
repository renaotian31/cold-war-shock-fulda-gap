package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.TrenchWork;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.network.packets.CommandPacket;

import java.util.function.Supplier;

@Mixin(value = CommandPacket.class, remap = false)
abstract class TrenchCancelMixin {
    @Shadow @Final private String command;

    @Inject(method = "handle", at = @At("HEAD"))
    private static void cg$stopTrenchWork(CommandPacket packet, Supplier<NetworkEvent.Context> supplier, CallbackInfo ci) {
        if (!"cancel".equals(((TrenchCancelMixin)(Object)packet).command)) return;
        var ctx = supplier.get();
        ctx.enqueueWork(() -> TrenchWork.cancelSelected(ctx.getSender()));
    }
}

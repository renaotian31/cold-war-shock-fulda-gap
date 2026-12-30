package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RtsOrders;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.network.packets.EntityMountRequestPacket;

@Mixin(value = EntityMountRequestPacket.class, remap = false)
abstract class RecordMountMixin {
    @Shadow @Final private int entityId;
    @Shadow @Final private boolean operate;

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private static void commandableGunners$board(ServerPlayer player, EntityMountRequestPacket packet, CallbackInfo ci) {
        RecordMountMixin request = (RecordMountMixin)(Object)packet;
        if (!request.operate && RtsOrders.individual(player, request.entityId,
                () -> EntityMountRequestPacket.handle(player, packet))) ci.cancel();
    }
}

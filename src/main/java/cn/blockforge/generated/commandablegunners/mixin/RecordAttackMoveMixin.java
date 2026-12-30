package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.CoverOrders;
import cn.blockforge.generated.commandablegunners.RoutePreview;
import cn.blockforge.generated.commandablegunners.RtsOrders;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.network.packets.MoveAttackCommandPacket;
import ydmsama.hundred_years_war.main.utils.BlockTargetingHelper;

@Mixin(value = MoveAttackCommandPacket.class, remap = false)
abstract class RecordAttackMoveMixin {
    @Shadow @Final private BlockHitResult hitResult;

    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static void commandableGunners$attackMove(ServerPlayer player, MoveAttackCommandPacket packet, CallbackInfo ci) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        var hit = ((RecordAttackMoveMixin)(Object)packet).hitResult;
        var point = BlockTargetingHelper.resolveCommandTargetPos(player.serverLevel(), hit);
        if (RtsOrders.tracking(player) && RtsOrders.intercept(player, point,
                RoutePreview.Kind.ATTACK, () -> MoveAttackCommandPacket.handlePacket(player, packet))) {
            ci.cancel();
        } else if (point != null && player.serverLevel().isInWorldBounds(point) && player.serverLevel().getWorldBorder().isWithinBounds(point)) {
            CoverOrders.cancelSelected(player);
        }
    }
}

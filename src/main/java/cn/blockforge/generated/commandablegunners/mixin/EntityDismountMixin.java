package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.VehicleDriver;
import cn.blockforge.generated.commandablegunners.RtsOrders;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.network.packets.EntityDismountPacket;

@Mixin(value = EntityDismountPacket.class, remap = false)
abstract class EntityDismountMixin {
    @Shadow @Final private int entityId;

    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static void commandableGunners$recordExit(ServerPlayer player, EntityDismountPacket packet, CallbackInfo ci) {
        if (RtsOrders.individual(player, ((EntityDismountMixin)(Object)packet).entityId,
                () -> EntityDismountPacket.handlePacket(player, packet))) ci.cancel();
    }

    @Redirect(method = "handlePacket", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;leaveVehicleAction()Z"))
    private static boolean commandableGunners$deferAirborneExit(BaseCombatEntity unit,
            ServerPlayer player, EntityDismountPacket packet) {
        Boolean handled = VehicleDriver.routeRotorDismount(player, unit);
        return handled == null ? unit.leaveVehicleAction() : handled;
    }
}

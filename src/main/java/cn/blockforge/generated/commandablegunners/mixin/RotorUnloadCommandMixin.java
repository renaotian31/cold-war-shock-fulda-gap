package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.VehicleDriver;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.network.packets.UnloadPassengersPacket;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;

import java.util.UUID;

@Mixin(value = UnloadPassengersPacket.class, remap = false)
abstract class RotorUnloadCommandMixin {
    @Redirect(method = "handlePacket", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/selection/SelectionSystem;getEntityByUUIDWithinRadius(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;I)Lnet/minecraft/world/entity/Entity;"))
    private static Entity commandableGunners$unloadAircraft(ServerPlayer player, UUID selected, int radius,
            ServerPlayer sender, UnloadPassengersPacket packet) {
        Entity unit = SelectionSystem.getEntityByUUIDWithinRadius(player, selected, radius);
        if (unit instanceof VehicleDriver pilot
                && pilot.orderRotorUnload(sender, packet.getPosition(), packet.isCancel(), packet.isQueueMode())) {
            return null; // 只消化本架直升机；混选的原版运输单位仍照常处理。
        }
        return unit;
    }
}

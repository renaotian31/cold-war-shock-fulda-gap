package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.VehicleCrew;
import cn.blockforge.generated.commandablegunners.VehicleDriver;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.network.packets.DismountSelectedPacket;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;

import java.util.List;
import java.util.UUID;

@Mixin(value = DismountSelectedPacket.class, remap = false)
abstract class DismountSelectedMixin {
    @Redirect(method = "handlePacket", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/selection/SelectionSystem$Selection;getEntityUUIDs()Ljava/util/List;"))
    private static List<UUID> commandableGunners$filterAtStart(SelectionSystem.Selection selection,
            ServerPlayer player, DismountSelectedPacket packet) {
        // 发令时先固定每架飞机的选中人数，不能因为遍历顺序不同而把机组也卸下去。
        var selected = selection.getEntityUUIDs();
        var counts = new java.util.HashMap<VehicleEntity, Integer>();
        for (UUID uuid : selected) {
            Entity unit = player.serverLevel().getEntity(uuid);
            if (unit instanceof BaseCombatEntity && unit.getVehicle() instanceof VehicleEntity vehicle)
                counts.merge(vehicle, 1, Integer::sum);
        }
        return selected.stream().filter(uuid -> {
            Entity unit = player.serverLevel().getEntity(uuid);
            if (unit instanceof VehicleDriver driver && !driver.canUseLeaveVehicleAction()) return false;
            return unit == null || !(unit.getVehicle() instanceof VehicleEntity vehicle)
                    || counts.getOrDefault(vehicle, 0) < 2 || !VehicleCrew.isRotorCrew(vehicle, unit);
        }).toList();
    }

    @Redirect(method = "handlePacket", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/entity/entities/BaseCombatEntity;leaveVehicleAction()Z"))
    private static boolean commandableGunners$deferAirborneExit(BaseCombatEntity unit,
            ServerPlayer player, DismountSelectedPacket packet) {
        Boolean handled = VehicleDriver.routeRotorDismount(player, unit);
        return handled == null ? unit.leaveVehicleAction() : handled;
    }
}

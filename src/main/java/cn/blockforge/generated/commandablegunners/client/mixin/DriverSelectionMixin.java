package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.GroundVehicleOperator;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;

@Mixin(value = SelectionHandler.class, remap = false)
abstract class DriverSelectionMixin {
    // 只替换框选时的取样范围；实际选中对象和权限检查仍然是驾驶员。
    @ModifyVariable(method = "isEntityInSelectionBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/Minecraft;Z)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Entity commandableGunners$useVehicleBounds(Entity candidate) {
        VehicleEntity vehicle = GroundVehicleOperator.vehicleOf(candidate);
        return vehicle == null ? candidate : vehicle;
    }
}

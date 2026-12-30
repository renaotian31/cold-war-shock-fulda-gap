package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.NatoBuildingSelection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.ui.wheel.CommandWheelHandler;
import ydmsama.hundred_years_war.client.freecam.util.FreeCamera;
import ydmsama.hundred_years_war.client.navy.NavyShipSelection;

import java.util.Optional;

@Mixin(value = FreeCamera.class, remap = false)
abstract class RtsAttackPickMixin {
    @Redirect(method = "performEntityRaycast", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/client/navy/NavyShipSelection;clip(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FD)Ljava/util/Optional;"))
    private Optional<Vec3> cg$pickAttackTarget(Entity entity, Vec3 start, Vec3 end, float partial, double padding) {
        if ("attack".equals(HotKeyManager.getCurrentActive())) {
            return NatoBuildingSelection.clipAttackTarget(entity, start, end, partial, padding);
        }
        return NavyShipSelection.clip(entity, start, end, partial, padding);
    }

    @Mixin(value = CommandWheelHandler.class, remap = false)
    abstract static class Wheel {
        @Redirect(method = "performWheelRayTrace(ZZZ)Lnet/minecraft/world/phys/HitResult;",
                at = @At(value = "INVOKE", target =
                        "Lydmsama/hundred_years_war/client/navy/NavyShipSelection;clip(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FD)Ljava/util/Optional;"))
        private Optional<Vec3> cg$pickAttackTarget(Entity entity, Vec3 start, Vec3 end, float partial, double padding,
                                                   boolean ignoreControlled, boolean includeVehicles, boolean ignoreFriendly) {
            if (ignoreFriendly) return NatoBuildingSelection.clipAttackTarget(entity, start, end, partial, padding);
            return NavyShipSelection.clip(entity, start, end, partial, padding);
        }
    }
}

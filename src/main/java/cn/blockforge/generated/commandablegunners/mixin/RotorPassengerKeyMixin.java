package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.VehicleCrew;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/** 玩家亲自驾驶时，卓越前线的卸客键不经过百年战争的下机命令。 */
@Pseudo
@Mixin(targets = "com.atsuishio.superbwarfare.network.message.send.VehicleUnloadPassengersMessage", remap = false)
abstract class RotorPassengerKeyMixin {
    // 单人卸客从末尾选人，全员卸客遍历整份名单。先过滤再选人，保留原有次序和驾驶权限检查。
    @Redirect(method = "handler", at = @At(value = "INVOKE", target =
            "Lkotlin/collections/CollectionsKt;toList(Ljava/lang/Iterable;)Ljava/util/List;"), require = 0)
    private List<Entity> commandableGunners$passengersOnly(Iterable<Entity> riders) {
        var passengers = new ArrayList<Entity>();
        for (Entity rider : riders) {
            if (rider.getVehicle() instanceof VehicleEntity vehicle && VehicleCrew.isRotorCrew(vehicle, rider)) continue;
            passengers.add(rider);
        }
        return passengers;
    }
}

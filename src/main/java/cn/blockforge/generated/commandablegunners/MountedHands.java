package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.item.gun.GunItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

public final class MountedHands {
    private MountedHands() {}

    public static ItemStack visibleGun(LivingEntity rider, ItemStack stack) {
        // 只改变手持读数，真实装备留在原槽：弹药、配件、存档和掉落不需要另做一份。
        if (!(rider instanceof BaseCombatEntity unit) || stack.isEmpty()
                || !(unit.getVehicle() instanceof VehicleEntity vehicle)
                || !shouldStow(unit, vehicle)) return stack;
        return stack.getItem() instanceof GunItem || TaczIntegration.isGunItem(stack) ? ItemStack.EMPTY : stack;
    }

    static boolean hasSeatWeapon(VehicleEntity vehicle, int index) {
        if (index < 0 || index >= vehicle.getMaxPassengers()) return false;
        var seat = vehicle.getSeat(index);
        return seat != null && seat.weapons() != null && !seat.weapons().isEmpty();
    }

    private static boolean shouldStow(BaseCombatEntity unit, VehicleEntity vehicle) {
        int index = vehicle.getSeatIndex(unit);
        if (index < 0) return false;
        if (hasSeatWeapon(vehicle, index)) return true;
        if (index != 0) return false;
        if (PilotAircraftControl.isAircraft(vehicle)) return unit instanceof VehicleDriver pilot && pilot.canPilot(vehicle);
        VehicleType type = vehicle.getVehicleType();
        // 旧版没有 AIRSHIP 枚举值，不能直接引用。
        return type != VehicleType.BOAT && !type.name().equals("AIRSHIP");
    }
}

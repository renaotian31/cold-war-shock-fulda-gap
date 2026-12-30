package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.item.gun.GunItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

/** 真正掉到地上的枪不能再由默认装备补发。 */
public final class UnitDisarm {
    private static final String MAINHAND_LOST = "CommandableGunnersDisarmed";

    private UnitDisarm() {}

    static boolean lostMainhand(Mob unit) {
        return !unit.level().isClientSide && unit.getPersistentData().getBoolean(MAINHAND_LOST);
    }

    public static ItemStack copyForDrop(Mob mob, ItemStack held) {
        ItemStack dropped = held.copy();
        if (!(mob instanceof CommandableGunner || mob instanceof VehicleDriver)
                || mob.level().isClientSide || held.isEmpty()
                || !(held.getItem() instanceof GunItem || TaczIntegration.isGunItem(held))) return dropped;
        // 强击和断肢先复制物品，再清空手持槽；这里只处理真正被移走的那一把。
        if (held == mob.getItemBySlot(EquipmentSlot.MAINHAND)) {
            mob.getPersistentData().putBoolean(MAINHAND_LOST, true);
        }
        if (mob instanceof CommandableGunner gunner) return gunner.stripIssuedDrop(dropped);
        return ((VehicleDriver) mob).stripIssuedDrop(dropped);
    }
}

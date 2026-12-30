package cn.blockforge.generated.commandablegunners;

import java.util.Collection;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.MultiSeatVehicle;

/** 选区中的驾驶员代表车身，其他乘员不能充当随行步兵。 */
public final class FormationRules {
    private FormationRules() {}

    public static boolean allows(Collection<? extends BaseCombatEntity> units) {
        VehicleEntity ground = null;
        boolean infantry = false;
        for (var unit : units) {
            if (unit == null || !unit.isAlive()) continue;
            if (unit instanceof MultiSeatVehicle) return false;
            if (unit.getVehicle() instanceof VehicleEntity vehicle) {
                if (PilotAircraftControl.isAircraft(vehicle) || !GroundVehicleOperator.isDriverGroundVehicle(vehicle)
                        || ground != null && ground != vehicle) return false;
                ground = vehicle;
            } else if (unit.isPassenger()) return false;
            else infantry = true;
        }
        return infantry;
    }
}

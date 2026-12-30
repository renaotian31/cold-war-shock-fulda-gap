package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.FacingGoal;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;
import ydmsama.hundred_years_war.main.entity.utils.PathingTaskManagerRegistry;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.ArrayList;
import java.util.List;

/** 驾驶员的朝向指令等车身转到位后，才交给百年战争完成驻守或下一个命令。 */
public final class GroundFacing extends FacingGoal {
    private final Vec3 point;
    private final Float yaw;
    private boolean finished;
    private int stalled;
    private float previous;

    private GroundFacing(BaseCombatEntity unit, Vec3 point, Float yaw) {
        super(unit, point, yaw);
        this.point = point;
        this.yaw = yaw;
    }

    public static List<BaseCombatEntity> split(ServerPlayer player, List<BaseCombatEntity> selected,
                                                Vec3 point, Float yaw, boolean queue) {
        List<BaseCombatEntity> others = new ArrayList<>();
        for (var unit : selected) {
            var vehicle = GroundVehicleOperator.vehicleOf(unit);
            if (vehicle == null || PilotAircraftControl.isAircraft(vehicle)) {
                others.add(unit);
                continue;
            }
            if (!unit.isAlive() || unit.isArmyRecallFrozen() || unit.level() != player.level()
                    || player.isSpectator() || !ServerRelationHelper.hasControlOver(player, unit)
                    || SuperbWarfareCompat.beingTowed(vehicle)) continue;
            unit.clearPatrolPoints();
            if (!queue) {
                PathingTaskManagerRegistry.getInstance().clearTasksForEntities(List.of(unit));
                unit.clearCommandedGoals();
                unit.stopActiveMovementIntent();
                unit.setShouldExecuteNext(false);
            }
            var goal = new GroundFacing(unit, point, yaw);
            unit.addCustomGoal(1, goal);
            Headquarters.acceptedGoal(player, unit, goal);
        }
        return others;
    }

    @Override public void start() { }
    @Override public boolean canContinueToUse() { return !finished; }

    static boolean prepare(VehicleEntity vehicle, BaseCombatEntity driver, GroundVehicleRoute route) {
        var current = driver.getCurrentCommandedGoal();
        if (current == null || !(current.goal instanceof GroundFacing facing)) return false;
        if (facing.finished || SuperbWarfareCompat.beingTowed(vehicle)) return true;
        float target = vehicle.getYRot();
        if (facing.yaw != null) target = facing.yaw;
        else if (facing.point != null) {
            Vec3 offset = SableEntityRotationCompat.projectCommandPositionToWorld(driver.level(), facing.point)
                    .subtract(vehicle.position());
            if (offset.horizontalDistanceSqr() > 1.0e-6) target = SableEntityRotationCompat.horizontalDirectionToYaw(offset);
        }
        facing.stalled = facing.previous == vehicle.getYRot() ? facing.stalled + 1 : 0;
        facing.previous = vehicle.getYRot();
        if (route.face(vehicle, target) || facing.stalled >= 40) {
            facing.finished = true;
            facing.finish();
        }
        return true;
    }

    private void finish() { super.start(); }
}

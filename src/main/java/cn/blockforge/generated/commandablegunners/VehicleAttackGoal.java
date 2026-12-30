package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.CommandedGoal;

import java.util.EnumSet;

/** 使用百年战争自己的命令队列，移动、停止和下一条命令都能正常接管。 */
final class VehicleAttackGoal extends Goal implements CommandedGoal {
    private VehicleDriver driver;
    final VehicleEntity hull;
    private final boolean orderedEmpty;
    private long nextPath;

    VehicleAttackGoal(VehicleDriver driver, VehicleEntity hull) {
        this.driver = driver;
        this.hull = hull;
        orderedEmpty = hull.getPassengers().isEmpty();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    boolean allowsEmpty() { return orderedEmpty; }

    boolean valid() { return driver.canTargetHull(hull, orderedEmpty); }

    @Override public boolean canUse() { return driver.hullOrder() == this; }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public void start() {
        driver.stopActiveMovementIntent();
        driver.setForceAttackTarget(false);
        driver.setHywTarget(null);
        driver.setTarget(null);
    }
    @Override public void stop() { driver.getNavigation().stop(); }

    @Override public void tick() {
        if (!valid() || driver.isPassenger() || !driver.canFightFromVehicle()) return;
        double reach = Math.min(24, driver.getAttackReach());
        if (driver.distanceToSqr(hull) > reach * reach) {
            if (!MarchFire.holdsPosition(driver) && driver.level().getGameTime() >= nextPath) {
                Vec3 approach = driver.position().subtract(hull.position()).multiply(1, 0, 1).normalize()
                        .scale(reach * 0.7).add(hull.position());
                driver.getNavigation().moveTo(approach.x, approach.y, approach.z, 1.0);
                nextPath = driver.level().getGameTime() + 15;
            }
            return;
        }
        driver.getNavigation().stop();
        driver.firePistolAtHull(hull);
    }

    @Override public void executeNext() {
        if (!canUse()) return;
        driver.setShouldExecuteNext(true);
        driver.goalFinished();
    }

    @Override public void updateEntityReference(BaseCombatEntity unit) {
        if (unit instanceof VehicleDriver replacement) driver = replacement;
    }
}

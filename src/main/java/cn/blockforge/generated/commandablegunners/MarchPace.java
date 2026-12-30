package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.MoveGoal;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** 记录原始点击点，而不是队形展开后各自偏移的落脚点。速度只跟随那一条命令。 */
public final class MarchPace {
    private final Set<Goal> fast = Collections.newSetFromMap(new WeakHashMap<>());
    private BlockPos point;
    private Goal last, activeLeg;
    private long issued;
    private boolean pending, run, pendingFast, queued, sprinting;

    public static void order(List<BaseCombatEntity> units, BlockPos destination, boolean append, boolean attack) {
        if (destination == null) return;
        for (var unit : units) {
            if (unit.getMoveControl() instanceof FootMoveControl control)
                control.pace.begin(unit, destination, append, attack);
        }
    }

    private void begin(BaseCombatEntity unit, BlockPos destination, boolean append, boolean attack) {
        if (pending) bind(unit);
        long now = unit.level().getGameTime();
        var current = unit.getCurrentCommandedGoal();
        boolean repeated = destination.equals(point) && (now - issued <= 16
                || last != null && current != null && current.goal == last);
        pendingFast = RtsOrders.replaying() && RtsOrders.fastLeg();
        run = !attack && !unit.isPassenger() && (RtsOrders.replaying() ? pendingFast : repeated);
        point = attack || unit.isPassenger() ? null : destination.immutable();
        issued = now;
        queued = append;
        pending = true;
    }

    private void bind(BaseCombatEntity unit) {
        pending = false;
        var current = unit.getCurrentCommandedGoal();
        Goal goal = current == null ? null : current.goal;
        if (queued) for (var step : unit.getGoalQueue()) goal = step.goal;
        else fast.clear();
        last = goal instanceof MoveGoal ? goal : null;
        if (run && last != null) fast.add(last);
    }

    void runRally(BaseCombatEntity unit) {
        var current = unit.getCurrentCommandedGoal();
        if (current != null && current.goal instanceof MoveGoal) fast.add(current.goal);
        for (var step : unit.getGoalQueue()) if (step.goal instanceof MoveGoal) fast.add(step.goal);
    }

    void tick(BaseCombatEntity unit) {
        if (pending) bind(unit);
        var current = unit.getCurrentCommandedGoal();
        Goal leg = current == null ? null : current.goal;
        if (activeLeg != leg) {
            activeLeg = leg;
            if (leg != null && fast.contains(leg) && !unit.isPassenger()) UnitStance.standToRun(unit);
        }
        boolean sprint = current != null && fast.contains(current.goal) && !unit.isPassenger()
                && !unit.isArmyRecallFrozen() && !unit.isInWater() && !unit.onClimbable()
                && UnitStance.of(unit) == UnitStance.STAND;
        if (sprint != sprinting || sprint && !unit.isSprinting()) unit.setSprinting(sprint);
        sprinting = sprint;
        if (unit.isPassenger() || current == null && unit.getGoalQueue().isEmpty()) {
            fast.clear();
            last = null;
            point = null;
        }
    }
}

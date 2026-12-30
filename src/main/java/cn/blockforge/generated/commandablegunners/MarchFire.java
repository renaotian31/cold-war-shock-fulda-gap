package cn.blockforge.generated.commandablegunners;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.FormMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.MarchFormationGoal;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.goals.TargetAttackGoal;
import ydmsama.hundred_years_war.main.entity.utils.AttackStrategy;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;
import ydmsama.hundred_years_war.main.utils.CombatTargetingHelper;

/** 步行时移动目标独占寻路，点名目标只参与原有的瞄准与武器攻击周期。 */
public final class MarchFire {
    private MarchFire() {}

    static boolean moving(BaseCombatEntity unit) {
        if (unit.isPassenger() || !(unit.getMoveControl() instanceof FootMoveControl)) return false;
        var current = unit.getCurrentCommandedGoal();
        if (current == null) return false;
        return current.goal instanceof FormMoveGoal
                || current.goal instanceof MoveToBlockGoal move && !move.isCombatAlertMovement()
                || current.goal instanceof MarchFormationGoal march && march.getCommandFollowTarget() == null;
    }

    static boolean valid(BaseCombatEntity unit, LivingEntity target) {
        return !unit.isPassenger() && unit.isAlive() && unit.canExecuteCombatLogic()
                && unit.getAttackStrategy() != AttackStrategy.CEASE_FIRE
                && SquadCombat.eligible(unit, target) && !target.isRemoved()
                && !CombatTargetingHelper.isCombatTargetingDisabled(unit, target)
                && !CombatTargetingHelper.isBlacklistedTarget(unit, target)
                && !CombatTargetingHelper.shouldRejectInvisibleBaseCombatTarget(unit, target);
    }

    // fixedSight 只描述枪口和身体的朝向，不能用它决定能否撤销掩体任务。
    static boolean holdsPosition(BaseCombatEntity unit) {
        return !unit.isPassenger() && unit.getMoveControl() instanceof FootMoveControl
                && (unit instanceof CommandableGunner gunner && CoverOrders.active(gunner)
                || UnitStance.of(unit) != UnitStance.STAND || unit.commandHold() || unit.isHolding());
    }

    static boolean positionAttack(Goal goal) {
        return goal instanceof PositionFireGoal || goal instanceof LauncherGoal || goal instanceof VehicleAttackGoal;
    }

    // 点名换目标只替换射击任务。clearCommandedGoals 会连带撤销蓝标、解除坚守并让士兵站起来。
    static void cancelPositionAttacks(BaseCombatEntity unit) {
        var current = unit.getCurrentCommandedGoal();
        if (current != null && positionAttack(current.goal)) {
            unit.removeCustomGoal(current.goal);
            unit.goalFinished();
        }
        unit.getGoalQueue().removeIf(entry -> positionAttack(entry.goal));
        clear(unit);
    }

    static void orderAtPosition(ServerPlayer player, BaseCombatEntity unit, Goal attack, boolean queued) {
        if (!queued) {
            boolean inCover = unit instanceof CommandableGunner gunner && CoverOrders.active(gunner);
            if (!inCover && unit.getGoalQueue().stream().anyMatch(entry -> !positionAttack(entry.goal))) {
                unit.clearCommandedGoals();
            } else {
                cancelPositionAttacks(unit);
            }
            if (!inCover) unit.stopActiveMovementIntent();
        }
        unit.addCustomGoal(1, attack);
        Headquarters.acceptedGoal(player, unit, attack);
    }

    public static boolean takeAttack(ServerPlayer player, BaseCombatEntity unit, LivingEntity target) {
        return takeAttack(player, unit, target, false);
    }

    public static boolean takeAttack(ServerPlayer player, BaseCombatEntity unit, LivingEntity target, boolean queued) {
        // 行军中普通点名不插队，仍然沿原路线边走边射。排队攻击则等轮到它再瞄准。
        if (!queued && moving(unit)) {
            if (valid(unit, target) && unit.getMoveControl() instanceof FootMoveControl control) {
                control.orderedFireTarget = target;
                aim(unit, target);
                Headquarters.accepted(player, unit);
            }
            return true;
        }
        if (!holdsPosition(unit)) return false;
        if (valid(unit, target)) orderAtPosition(player, unit, new PositionFireGoal(unit, target), queued);
        return true;
    }

    public static void replaceMovement(BaseCombatEntity unit) {
        if (unit.isPassenger() || !(unit.getMoveControl() instanceof FootMoveControl control)) {
            if (unit instanceof VehicleDriver driver) driver.replaceCommandsForGroundMove();
            else unit.clearCommandedGoals();
            return;
        }
        // 即使两次点击在同一刻到达，攻击任务尚未启动，也能读到玩家指定的目标。
        LivingEntity target = control.orderedFireTarget;
        var current = unit.getCurrentCommandedGoal();
        if (current != null && current.goal instanceof TargetAttackGoal attack
                && attack.getCommandMarkerEntity() instanceof LivingEntity enemy) target = enemy;
        unit.clearCommandedGoals();
        if (target != null && valid(unit, target)) control.orderedFireTarget = target;
    }

    static boolean firingInPlace(BaseCombatEntity unit) {
        var current = unit.getCurrentCommandedGoal();
        return current != null && current.goal instanceof PositionFireGoal;
    }

    public static boolean active(BaseCombatEntity unit) {
        return unit.getMoveControl() instanceof FootMoveControl control && control.orderedFireTarget != null
                && (firingInPlace(unit) || moving(unit));
    }

    static void clear(BaseCombatEntity unit) {
        if (!(unit.getMoveControl() instanceof FootMoveControl control) || control.orderedFireTarget == null) return;
        LivingEntity target = control.orderedFireTarget;
        control.orderedFireTarget = null;
        unit.setForceAttackTarget(false);
        if (unit.getHywTarget() == target) unit.setHywTarget(null);
    }

    private static void aim(BaseCombatEntity unit, LivingEntity target) {
        if (unit.getHywTarget() != target) unit.setHywTarget(target);
        unit.setForceAttackTarget(true);
        if (unit.shouldFaceCombatTarget(target)) unit.getLookControl().setLookAt(target, 30, 30);
    }

    static void update(BaseCombatEntity unit) {
        if (!(unit.getMoveControl() instanceof FootMoveControl control)) return;
        var current = unit.getCurrentCommandedGoal();
        if (current != null && current.goal instanceof PositionFireGoal fire) {
            if (!valid(unit, fire.target)) {
                fire.executeNext();
                return;
            }
            control.orderedFireTarget = fire.target;
            aim(unit, fire.target);
            return;
        }
        LivingEntity target = control.orderedFireTarget;
        if (target == null) return;
        if (!valid(unit, target)) clear(unit);
        else if (moving(unit)) aim(unit, target);
        else if (current != null) clear(unit);
    }

    static void afterNextGoal(BaseCombatEntity unit) {
        if (!(unit.getMoveControl() instanceof FootMoveControl control)) return;
        var current = unit.getCurrentCommandedGoal();
        if (firingInPlace(unit) || moving(unit)) {
            update(unit);
            return;
        }
        // 最后一段路走完，蹲行和匍匐的士兵就地射击，不能再生成追击路线。
        LivingEntity target = control.orderedFireTarget;
        if (target == null) return;
        clear(unit);
        if (current == null && unit.getGoalQueue().isEmpty() && valid(unit, target)) {
            unit.addCustomGoal(1, holdsPosition(unit) ? new PositionFireGoal(unit, target)
                    : new TargetAttackGoal(unit, 1.0D, unit.getAttackReach(), target));
        }
    }
}

package cn.blockforge.generated.commandablegunners;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.CommandedGoal;

/** 只指定射击目标，不申请移动控制权。和正常命令共用队列，掩体任务仍可走到原蓝标。 */
final class PositionFireGoal extends Goal implements CommandedGoal {
    private BaseCombatEntity unit;
    final LivingEntity target;

    PositionFireGoal(BaseCombatEntity unit, LivingEntity target) {
        this.unit = unit;
        this.target = target;
    }

    // 由实体每刻的 MarchFire.update 处理，不再让寻路 AI 运行第二套攻击周期。
    @Override public boolean canUse() { return false; }

    @Override public void executeNext() {
        var current = unit.getCurrentCommandedGoal();
        if (current == null || current.goal != this) return;
        MarchFire.clear(unit);
        unit.removeCustomGoal(this);
        unit.goalFinished();
        unit.setShouldExecuteNext(true);
    }

    @Override public void updateEntityReference(BaseCombatEntity replacement) { unit = replacement; }
}

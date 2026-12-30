package cn.blockforge.generated.commandablegunners.mixin;

import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import ydmsama.hundred_years_war.main.entity.goals.PatrolGoal;

@Mixin(value = PatrolGoal.class, remap = false)
public interface GroundPatrolGoalAccess {
    @Accessor("targetPos") BlockPos cg$getPatrolTarget();
    @Accessor("arrived") boolean cg$hasArrived();
    @Invoker("hasCombatTarget") boolean cg$hasPatrolCombatTarget();
}

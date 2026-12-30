package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 只在需要拉开距离或换射击位置时接管寻路。 */
final class CombatRepositionGoal extends Goal {
    private static final int[] ANGLES = {0, 35, -35, 65, -65, 95, -95, 125, -125, 150, -150, 180};
    private static final int[] STEPS = {3, 5, 8};
    private static final int[] DETOUR_STEPS = {3, 5, 8, 12};
    private static final int[] HEIGHTS = {0, 1, -1};
    private final BaseCombatEntity unit;
    private final double retreatRange;
    private final boolean dodgeVehicles;
    private LivingEntity target;
    private Path path;
    private boolean retreat;
    private long nextPlan;

    CombatRepositionGoal(BaseCombatEntity unit, double retreatRange, boolean dodgeVehicles) {
        this.unit = unit;
        this.retreatRange = retreatRange;
        this.dodgeVehicles = dodgeVehicles;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        if (unit.isPassenger() || !unit.onGround() || !SquadCombat.mayShift(unit)) return false;
        LivingEntity candidate = SquadCombat.currentTarget(unit);
        if (candidate == null) return false;
        double distance = unit.distanceToSqr(candidate);
        boolean blocked = dodgeVehicles && SquadCombat.obstructsShot(unit, candidate, unit.getEyePosition());
        retreat = !blocked && distance < retreatRange * retreatRange && unit.hasCombatTargetVisibility(candidate);
        if (!retreat && (!blocked || !unit.isTargetWithinAttackRange(candidate))) return false;
        if (unit.getMoveControl() instanceof FootMoveControl control && control.isFlanking()) return false;
        long now = unit.level().getGameTime();
        if (now < nextPlan) return false;
        nextPlan = now + 10;
        target = candidate;
        path = findPath(unit, target, retreat, dodgeVehicles);
        return path != null;
    }

    @Override public boolean canContinueToUse() {
        if (unit.isPassenger() || !SquadCombat.mayShift(unit) || target != SquadCombat.currentTarget(unit)
                || unit.getNavigation().isDone()
                || (path instanceof VehicleFootpath && unit.getNavigation().getPath() != path)) return false;
        double stop = retreatRange + 2.0D;
        return retreat ? unit.distanceToSqr(target) < stop * stop
                : SquadCombat.obstructsShot(unit, target, unit.getEyePosition());
    }

    @Override public void start() { unit.getNavigation().moveTo(path, retreat ? 1.18D : 1.08D); }

    @Override public void stop() {
        if (unit.getNavigation().getPath() == path) unit.getNavigation().stop();
        target = null;
        path = null;
    }

    @Override public void tick() { unit.lookAtPursuitTarget(target); }

    static Path findPath(BaseCombatEntity unit, LivingEntity target, boolean retreat, boolean landDetour) {
        Vec3 origin = unit.position();
        Vec3 away = origin.subtract(target.position()).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() < 1.0E-6D) away = Vec3.directionFromRotation(0, unit.getYRot());
        Vec3 aim = target.getEyePosition();
        List<AABB> obstacles = landDetour ? VehicleFootpath.nearby(unit) : List.of();
        Set<BlockPos> destinations = new LinkedHashSet<>();
        for (int step : landDetour ? DETOUR_STEPS : STEPS) {
            for (int angle : ANGLES) {
                if (retreat && Math.abs(angle) > 65 || !retreat && Math.abs(angle) < 35) continue;
                Vec3 offset = away.yRot((float) Math.toRadians(angle)).scale(step);
                BlockPos base = BlockPos.containing(origin.add(offset));
                for (int height : HEIGHTS) {
                    BlockPos pos = base.offset(0, height, 0);
                    if (!unit.level().hasChunkAt(pos) || !unit.getNavigation().isStableDestination(pos)) continue;
                    Vec3 feet = Vec3.atBottomCenterOf(pos);
                    if (!unit.level().noCollision(unit, unit.getBoundingBox().move(feet.subtract(origin)))) continue;
                    if (retreat) {
                        if (feet.distanceToSqr(target.position()) < origin.distanceToSqr(target.position()) + 2.0D) continue;
                    } else {
                        Vec3 eye = feet.add(0, unit.getEyeHeight(), 0);
                        float range = unit.getAttackReach();
                        if (feet.distanceToSqr(target.position()) > range * range
                                || SquadCombat.obstructsShot(unit, target, eye)
                                || unit.level().clip(new ClipContext(eye, aim, ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE, unit)).getType() != HitResult.Type.MISS) continue;
                    }
                    if (landDetour) {
                        if (obstacles.stream().noneMatch(box -> box.contains(feet))) destinations.add(pos);
                        continue;
                    }
                    Path candidate = unit.getNavigation().createPath(pos, 0);
                    if (candidate != null && candidate.canReach() && candidate.getNodeCount() > 1) return candidate;
                }
            }
        }
        return landDetour ? VehicleFootpath.find(unit, destinations, obstacles) : null;
    }
}

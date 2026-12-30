package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.CommandedGoal;

import java.util.EnumSet;

/** 手动点名和自动发现共用同一套举起武器、锁定和开火逻辑。 */
final class LauncherGoal extends Goal implements CommandedGoal {
    static final float AIR_LAUNCH_SPEED = 3.0F;
    private LauncherGunner unit;
    private final VehicleEntity hull;
    private final boolean orderedEmpty;
    private int lockTicks;
    private long nextPath;

    LauncherGoal(LauncherGunner unit, VehicleEntity hull) {
        this.unit = unit;
        this.hull = hull;
        orderedEmpty = hull.getPassengers().isEmpty();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override public boolean canUse() {
        return unit.launcherOrder() == this && (unit.coverOrder == null || unit.coverOrder.ready);
    }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        unit.stopActiveMovementIntent();
        unit.setForceMoveOnly(false);
        unit.setForceAttackTarget(false);
        prepare();
    }

    private void prepare() {
        unit.setHywTarget(null);
        unit.setTarget(null);
        unit.resetRifleAttack();
    }

    @Override public void stop() {
        unit.getNavigation().stop();
        lowerLauncher();
    }

    private void lowerLauncher() {
        unit.aimLauncherAt(null);
        lockTicks = 0;
    }

    @Override public void tick() {
        if (!unit.canTargetVehicle(hull, orderedEmpty) || UnitDisarm.lostMainhand(unit)) {
            executeNext();
            return;
        }
        if (!unit.canUseLauncher()) {
            stop();
            return;
        }
        var gun = unit.launcherData();
        if (gun == null) {
            executeNext();
            return;
        }
        engage(gun, true);
    }

    private static double range(LauncherGunner unit, GunData gun) {
        return unit.airDefense() ? Math.max(1.0, gun.get(GunProp.SEEK_RANGE)) : 80.0;
    }

    private static boolean terrainBlocks(LauncherGunner unit, Vec3 origin, Vec3 aim) {
        return unit.level().clip(new ClipContext(origin, aim, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, unit)).getType() != HitResult.Type.MISS;
    }

    private boolean clearLine(Vec3 origin, Vec3 aim) {
        return !terrainBlocks(unit, origin, aim) && !SquadCombat.blockedByVehicle(unit, origin, aim, hull)
                && !SquadCombat.protectedLivingInLine(unit, origin, aim);
    }

    private void engage(GunData gun, boolean ordered) {
        long now = unit.level().getGameTime();
        double range = range(unit, gun);
        Vec3 aim = LauncherGunner.aimPoint(hull);
        Vec3 origin = unit.firingEye();
        boolean tooFar = origin.distanceToSqr(aim) > range * range;
        if (tooFar || terrainBlocks(unit, origin, aim)) {
            lowerLauncher();
            if (ordered && !MarchFire.holdsPosition(unit) && now >= nextPath) {
                Vec3 step = aim.subtract(unit.position()).multiply(1, 0, 1);
                if (step.horizontalDistanceSqr() > 16) {
                    Vec3 waypoint = unit.position().add(step.normalize().scale(Math.min(16, step.length() * 0.5)));
                    unit.getNavigation().moveTo(waypoint.x, waypoint.y, waypoint.z, 1.0);
                } else unit.getNavigation().stop();
                nextPath = now + 20;
            }
            return;
        }
        unit.getNavigation().stop();
        unit.aimLauncherAt(hull);
        unit.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30, 85);
        if (!unit.launcherReady(now) || SquadCombat.blockedByVehicle(unit, origin, aim, hull)
                || SquadCombat.protectedLivingInLine(unit, origin, aim)) {
            lockTicks = 0;
            return;
        }
        if (!unit.airDefense()) {
            if (++lockTicks >= 8) {
                double flight = aim.distanceTo(origin) / Math.max(0.1, gun.get(GunProp.VELOCITY));
                Vec3 lead = hull.getDeltaMovement().scale(flight);
                Vec3 predicted = aim.add(lead).add(0, gun.get(GunProp.GRAVITY) * flight * flight * 0.5, 0);
                Vec3 direction = predicted.subtract(origin).normalize();
                Vec3 firstStep = origin.add(direction.scale(Math.min(4.0, aim.distanceTo(origin))));
                if (clearLine(origin, firstStep)) unit.launchAt(gun, hull, origin, direction, now);
                lockTicks = 0;
            }
            return;
        }
        var sounds = gun.get(GunProp.SOUND_INFO);
        if (lockTicks++ == 0) unit.launcherSound(sounds.getLocking());
        if (lockTicks >= Math.max(1, gun.get(GunProp.SEEK_TIME))) {
            // 原生飞弹从第 2 刻后开始转向，先略微瞄在移动机身前面，近处则少提前。
            double distance = aim.distanceTo(origin);
            Vec3 predicted = aim.add(hull.getDeltaMovement().scale(Math.min(2.0, distance / AIR_LAUNCH_SPEED)));
            Vec3 direction = predicted.subtract(origin).normalize();
            Vec3 firstStep = origin.add(direction.scale(Math.min(distance, 2.0 * AIR_LAUNCH_SPEED)));
            if (!clearLine(origin, firstStep)) direction = aim.subtract(origin).normalize();
            unit.launcherSound(sounds.getLocked());
            unit.launchAt(gun, hull, origin, direction, now);
            lockTicks = 0;
        }
    }

    @Override public void executeNext() {
        if (!canUse()) return;
        stop();
        unit.setShouldExecuteNext(true);
        unit.goalFinished();
    }

    @Override public void updateEntityReference(BaseCombatEntity replacement) {
        if (replacement instanceof LauncherGunner rifleman) unit = rifleman;
    }

    /** 自动警戒不进命令队列；明令攻击生物、只移动或停火时立即让位。 */
    static final class Automatic extends Goal {
        private final LauncherGunner unit;
        private LauncherGoal engagement;
        private boolean active;
        private long nextScan;

        Automatic(LauncherGunner unit) {
            this.unit = unit;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private boolean mayEngage() {
            return (unit.coverOrder == null || unit.coverOrder.ready)
                    && unit.canUseLauncher() && !unit.isForceAttackTarget() && !unit.isFormationMoveFirstStageActive()
                    && unit.launcherOrder() == null
                    && (unit.getCurrentCommandedGoal() == null || unit.isMoveAttackCommandActive());
        }

        boolean engaged() { return active && mayEngage(); }

        @Override public boolean canUse() {
            if (!mayEngage()) return false;
            long now = unit.level().getGameTime();
            // 错开不同士兵的首次扫描，不能依赖 AI 恰好在某个指定余数的刻运行。
            if (nextScan == 0) nextScan = now + 1 + Math.floorMod(unit.getId(), 8);
            if (now < nextScan) return false;
            nextScan = now + 16;
            GunData gun = unit.launcherData();
            if (gun == null) return false;
            Vec3 origin = unit.firingEye();
            double range = range(unit, gun);
            double nearest = range * range;
            VehicleEntity target = null;
            for (VehicleEntity candidate : unit.level().getEntitiesOfClass(VehicleEntity.class,
                    unit.getBoundingBox().inflate(range), hull -> unit.canTargetVehicle(hull, false))) {
                Vec3 aim = LauncherGunner.aimPoint(candidate);
                double distance = origin.distanceToSqr(aim);
                if (distance >= nearest || terrainBlocks(unit, origin, aim)
                        || SquadCombat.blockedByVehicle(unit, origin, aim, candidate)
                        || SquadCombat.protectedLivingInLine(unit, origin, aim)) continue;
                nearest = distance;
                target = candidate;
            }
            engagement = target == null ? null : new LauncherGoal(unit, target);
            return engagement != null;
        }

        @Override public boolean canContinueToUse() {
            if (!engaged() || !unit.canTargetVehicle(engagement.hull, false)) return false;
            GunData gun = unit.launcherData();
            if (gun == null) return false;
            Vec3 origin = unit.firingEye();
            Vec3 aim = LauncherGunner.aimPoint(engagement.hull);
            double range = range(unit, gun);
            return origin.distanceToSqr(aim) <= range * range && !terrainBlocks(unit, origin, aim);
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override public void start() {
            active = true;
            engagement.prepare();
            unit.getNavigation().stop();
        }

        @Override public void stop() {
            active = false;
            if (engagement != null) engagement.stop();
            engagement = null;
        }

        @Override public void tick() {
            if (!engaged() || !unit.canTargetVehicle(engagement.hull, false)) return;
            GunData gun = unit.launcherData();
            if (gun != null) engagement.engage(gun, false);
        }
    }
}

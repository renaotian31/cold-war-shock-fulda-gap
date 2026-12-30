package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.AttackStrategy;
import ydmsama.hundred_years_war.main.entity.utils.TemporaryHostileTargetManager;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

final class SquadCombat {
    private SquadCombat() {}

    static void retaliate(BaseCombatEntity unit, DamageSource source) {
        if (unit.level().isClientSide || !unit.isAlive() || unit.isNoAi() || unit.isArmyRecallFrozen()) return;
        Entity attacker = source.getEntity();
        if (attacker instanceof VehicleEntity vehicle) attacker = vehicle.getNthEntity(0);
        if (!(attacker instanceof LivingEntity target) || !eligible(unit, target)) return;
        TemporaryHostileTargetManager.markHostile(unit, target);
        if (canFight(unit) && !unit.isForceAttackTarget() && unit.isValidTarget(target)) {
            unit.setHywTarget(target);
        }
    }

    static boolean canFight(BaseCombatEntity unit) {
        return unit.isAlive() && !unit.isNoAi() && !unit.isArmyRecallFrozen()
                && (!(unit instanceof CommandableGunner gunner) || !TrenchWork.assigned(gunner))
                && !DefenseWork.controls(unit)
                && unit.canExecuteCombatLogic() && unit.getAttackStrategy() != AttackStrategy.CEASE_FIRE
                && !unit.shouldMoveOnly();
    }

    static boolean eligible(BaseCombatEntity unit, LivingEntity target) {
        return target != null && target != unit && target.isAlive() && target.level() == unit.level()
                && !target.isSpectator() && !target.isPassengerOfSameVehicle(unit)
                && !unit.isAlliedTo(target) && !ServerRelationHelper.isRelationProtected(unit, target);
    }

    static LivingEntity currentTarget(BaseCombatEntity unit) {
        LivingEntity target = unit.getHywTarget();
        if (target == null) target = unit.getTarget();
        return eligible(unit, target) && unit.isValidOrForcedAttackTarget(target) ? target : null;
    }

    static boolean mayShift(BaseCombatEntity unit) {
        var command = unit.getCurrentCommandedGoal();
        return !MarchFire.active(unit) && canFight(unit) && !unit.commandHold() && !unit.isHolding() && !unit.isFormationMoveFirstStageActive()
                && (command == null || unit.isMoveAttackCommandActive() || unit.isForceAttackTarget());
    }

    static boolean protectedVehicle(BaseCombatEntity unit, VehicleEntity vehicle) {
        if (vehicle == unit.getVehicle() || !vehicle.isAlive()) return false;
        Entity driver = vehicle.getNthEntity(0);
        return driver == null || unit.isAlliedTo(driver) || ServerRelationHelper.isRelationProtected(unit, driver)
                || vehicle.getPassengers().stream().anyMatch(rider ->
                unit.isAlliedTo(rider) || ServerRelationHelper.isRelationProtected(unit, rider));
    }

    static boolean blockedByVehicle(BaseCombatEntity unit, Vec3 origin, Vec3 aim, VehicleEntity approvedTarget) {
        AABB segment = new AABB(origin, aim);
        VehicleAttackGoal order = unit instanceof VehicleDriver driver ? driver.hullOrder() : null;
        VehicleEntity exception = approvedTarget != null ? approvedTarget
                : order != null && order.valid() && order.hull.getPassengers().isEmpty() ? order.hull : null;
        return !unit.level().getEntitiesOfClass(VehicleEntity.class, segment.inflate(8.0D), vehicle ->
                vehicle != exception && protectedVehicle(unit, vehicle)
                        && intersectsLine(SuperbWarfareCompat.hull(vehicle).inflate(0.15D), origin, aim)
        ).isEmpty();
    }

    // 步兵要避开射线上的所有车体；若点名的是敌方乘员，仍允许对其所在车辆射击。
    static boolean obstructsShot(BaseCombatEntity unit, LivingEntity target, Vec3 origin) {
        Vec3 aim = unit instanceof CommandableGunner gunner && gunner.usingCoverSight()
                ? gunner.firingAim(target) : target.getEyePosition();
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6D, 0);
        AABB area = new AABB(origin, aim).minmax(new AABB(origin, chest)).inflate(6.0D);
        for (VehicleEntity vehicle : unit.level().getEntitiesOfClass(VehicleEntity.class, area)) {
            if (!vehicle.isAlive() || vehicle == unit.getVehicle()) continue;
            if (vehicle == target.getVehicle() && !protectedVehicle(unit, vehicle)) continue;
            AABB hull = SuperbWarfareCompat.hull(vehicle).inflate(0.15D);
            if (intersectsLine(hull, origin, aim) || intersectsLine(hull, origin, chest)) return true;
        }
        return false;
    }

    static boolean protectedLivingInLine(BaseCombatEntity unit, Vec3 origin, Vec3 aim) {
        return !unit.level().getEntitiesOfClass(LivingEntity.class, new AABB(origin, aim).inflate(0.6D), other ->
                other != unit && other.isAlive() && !other.isSpectator() && !other.isPassengerOfSameVehicle(unit)
                && (unit.isAlliedTo(other) || ServerRelationHelper.isRelationProtected(unit, other))
                && intersectsLine(other.getBoundingBox().inflate(0.25D), origin, aim)
        ).isEmpty();
    }

    static boolean intersectsLine(AABB box, Vec3 from, Vec3 to) {
        return box.contains(from) || box.contains(to) || box.clip(from, to).isPresent();
    }
}

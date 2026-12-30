package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.TargetAttackGoal;
import ydmsama.hundred_years_war.main.utils.CombatTargetingHelper;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 有乘员就由乘员自己操作；直升机的空副驾驶位仍可由主驾接管。 */
public final class SeatWeapons {
    private static final double RANGE = 76;
    private static final double AIM_COS = Math.cos(Math.toRadians(4));
    private final Map<String, Long> nextShot = new HashMap<>();
    private final Map<Integer, Search> searches = new HashMap<>();

    private record Search(UUID operator, LivingEntity target, long nextScan) {}

    public static boolean handles(VehicleEntity vehicle, LivingEntity rider) {
        return rider instanceof BaseCombatEntity && MountedHands.hasSeatWeapon(vehicle, vehicle.getSeatIndex(rider));
    }

    /** 主驾驶自己的飞行武器和地面驾驶员的车载武器仍由原控制器负责。 */
    public void tick(VehicleEntity vehicle, VehicleDriver captain, Entity captainTarget, boolean landing) {
        boolean helicopter = PilotAircraftControl.isHelicopter(vehicle);
        int turret = vehicle.hasTurret() ? vehicle.getTurretControllerIndex() : -1;
        int station = vehicle.hasPassengerWeaponStation() ? vehicle.getPassengerWeaponStationControllerIndex() : -1;
        for (int index = 0; index < vehicle.getMaxPassengers(); index++) {
            if (!MountedHands.hasSeatWeapon(vehicle, index)) continue;
            Entity occupant = vehicle.getNthEntity(index);
            BaseCombatEntity operator;
            Entity target;
            if (occupant instanceof BaseCombatEntity unit) {
                if (index == 0 && unit instanceof VehicleDriver driver && driver.drivenVehicle() == vehicle) continue;
                if (landing || !canOperate(unit) || helicopter && unit instanceof VehicleDriver copilot
                        && copilot.canPilot(vehicle) && !copilot.canAcceptFlightOrders()) continue;
                operator = unit;
                target = ownTarget(vehicle, index, unit, helicopter);
                if (target == null && captain != null && unit instanceof VehicleDriver copilot
                        && copilot.canPilot(vehicle) && !copilot.hasExplicitAircraftAttackOrder()
                        && (captainTarget instanceof LivingEntity
                            || captainTarget instanceof VehicleEntity hull && copilot.canTargetHull(hull, false))) {
                    target = captainTarget;
                }
            } else if (occupant == null && helicopter && !landing && captain != null && index > 0
                    && (index == 1 || index == turret || index == station) && canOperate(captain)) {
                operator = captain;
                target = captainTarget;
            } else continue;
            if (!validTarget(vehicle, operator, target)) continue;
            if (target instanceof LivingEntity && target.getVehicle() instanceof VehicleEntity hull) target = hull;
            Vec3 aim = DriverVehicleControl.aimPoint(target);
            boolean useTurret = index == turret;
            boolean useStation = index == station && !useTurret;
            if (useTurret || useStation) {
                aimMount(vehicle, useTurret, aim);
                TurretPosePacket.send(vehicle, operator, useTurret, useStation);
            }
            fireSeat(vehicle, operator, target, aim, vehicle.getSeat(index).weapons());
        }
    }

    private static boolean canOperate(BaseCombatEntity operator) {
        return operator instanceof VehicleDriver driver ? driver.canFightFromVehicle() : SquadCombat.canFight(operator);
    }

    private Entity ownTarget(VehicleEntity vehicle, int index, BaseCombatEntity operator, boolean helicopter) {
        if (operator instanceof VehicleDriver driver) {
            var order = driver.hullOrder();
            if (order != null) return order.valid() ? order.hull : null;
            LivingEntity ordered = driver.vehicleAttackOrder();
            if (ordered != null) return ordered;
            if (helicopter && driver.canPilot(vehicle)) {
                Entity target = driver.aircraftAttackTarget(vehicle, false);
                if (target != null || driver.hasExplicitAircraftAttackOrder()) return target;
            }
        }
        var current = operator.getCurrentCommandedGoal();
        if (current != null && current.goal instanceof TargetAttackGoal attack) {
            return attack.getCommandMarkerEntity();
        }
        LivingEntity target = operator.getHywTarget();
        if (target == null) target = operator.getTarget();
        if (validTarget(vehicle, operator, target) && (operator.isCurrentForcedAttackTarget(target)
                || operator.isKnownCombatTarget(target))) return target;

        // 车内视线和手持枪械射程不拿来限制车载武器，用炮口至目标的射线检查。
        long now = vehicle.level().getGameTime();
        Search cached = searches.get(index);
        if (cached != null && cached.operator().equals(operator.getUUID()) && now < cached.nextScan()) {
            return validTarget(vehicle, operator, cached.target()) ? cached.target() : null;
        }
        LivingEntity nearest = null;
        double best = RANGE * RANGE;
        for (LivingEntity candidate : vehicle.level().getEntitiesOfClass(LivingEntity.class,
                vehicle.getBoundingBox().inflate(RANGE))) {
            double distance = vehicle.distanceToSqr(candidate);
            if (distance < best && validTarget(vehicle, operator, candidate) && operator.isKnownCombatTarget(candidate)
                    && DriverVehicleControl.visibleFromVehicle(vehicle, operator, candidate)) {
                nearest = candidate;
                best = distance;
            }
        }
        searches.put(index, new Search(operator.getUUID(), nearest, now + 20));
        return nearest;
    }

    private static boolean validTarget(VehicleEntity vehicle, BaseCombatEntity operator, Entity target) {
        if (target == null || !target.isAlive() || target.level() != vehicle.level()
                || vehicle.distanceToSqr(target) > RANGE * RANGE) return false;
        if (target instanceof LivingEntity living) {
            if (protectedByPlayerDriver(vehicle, living)) return false;
            return SquadCombat.eligible(operator, living)
                    && !CombatTargetingHelper.isCombatTargetingDisabled(operator, living)
                    && !CombatTargetingHelper.isBlacklistedTarget(operator, living)
                    && (!(living.getVehicle() instanceof VehicleEntity hull) || !SquadCombat.protectedVehicle(operator, hull)
                            && hull.getPassengers().stream().noneMatch(rider -> protectedByPlayerDriver(vehicle, rider)));
        }
        if (!(target instanceof VehicleEntity hull) || !(operator instanceof VehicleDriver driver)
                || hull.getPassengers().stream().anyMatch(rider -> protectedByPlayerDriver(vehicle, rider))) return false;
        var order = driver.hullOrder();
        return order != null && order.hull == hull && order.valid()
                || (PilotAircraftControl.isAircraft(vehicle) ? driver.canShootAircraftHull(hull) : driver.canTargetHull(hull, false));
    }

    private static boolean protectedByPlayerDriver(VehicleEntity vehicle, Entity target) {
        return vehicle.getNthEntity(0) instanceof Player player && (target == player
                || target.isAlliedTo(player) || ServerRelationHelper.isRelationProtected(player, target));
    }

    private static void aimMount(VehicleEntity vehicle, boolean turret, Vec3 aim) {
        var transform = turret ? vehicle.getBarrelTransform(1.0F) : vehicle.getPassengerWeaponStationBarrelTransform(1.0F);
        var pivot = transform.getTranslation(new org.joml.Vector3d());
        Vec3 direction = aim.subtract(pivot.x, pivot.y, pivot.z);
        if (direction.lengthSqr() < 1.0E-4) return;
        if (turret) vehicle.turretAutoAimFromVector(direction);
        else vehicle.passengerWeaponAutoAimFormVector(direction);
    }

    private void fireSeat(VehicleEntity vehicle, BaseCombatEntity operator, Entity target, Vec3 aim,
                          Iterable<String> weapons) {
        long now = vehicle.level().getGameTime();
        VehicleEntity hull = target instanceof VehicleEntity enemy ? enemy : null;
        for (String name : weapons) {
            if (name == null) continue;
            var gun = vehicle.getGunData(name);
            if (gun == null) continue;
            DriverVehicleControl.beginReload(vehicle, name, gun);
            if (now < nextShot.getOrDefault(name, Long.MIN_VALUE) || !gun.canShoot(vehicle.getAmmoSupplier())) continue;
            Vec3 muzzle = vehicle.getShootPos(name, 1.0F);
            Vec3 bore = vehicle.getShootVec(name, 1.0F).normalize();
            Vec3 direction = aim.subtract(muzzle);
            if (direction.lengthSqr() < 1.0E-4 || bore.dot(direction.normalize()) < AIM_COS) continue;
            Vec3 barrelEnd = muzzle.add(bore.scale(direction.length()));
            if (!DriverVehicleControl.clearShot(operator, muzzle, aim, hull)
                    || !DriverVehicleControl.clearShot(operator, muzzle, barrelEnd, hull)) continue;
            int rpm = Math.max(1, vehicle.vehicleWeaponRpm(name));
            nextShot.put(name, now + SuperbWarfareCompat.shotDelay(gun) + Math.max(1, (1200 + rpm - 1) / rpm));
            SuperbWarfareCompat.fire(vehicle, operator, name, target.getUUID(), aim);
            return;
        }
    }
}

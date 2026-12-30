package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.TargetAttackGoal;

import java.util.HashMap;
import java.util.Map;

/** 把百年战争的路径点转为卓越前线的油门和方向输入。 */
public final class DriverVehicleControl {
    private final Map<String, Long> nextShot = new HashMap<>();
    private Entity target;
    private Entity tracking;
    private VehicleEntity scannedHull;
    private long nextHullScan;
    private long lastAimTick = Long.MIN_VALUE;
    private int turretAligned;
    private int stationAligned;
    private LivingEntity scannedTarget;
    private LivingEntity retreatThreat;
    private long nextTargetScan;
    private long nextThreatScan;
    private boolean canTurnWeapon;
    private boolean hasFixedWeapon;
    private enum Mount { TURRET, STATION, FIXED }
    private static final double WEAPON_RANGE = 64.0D;
    private static final int[] ESCAPE_ANGLES = {0, 30, -30, 55, -55, 75, -75};

    public static void release(VehicleEntity vehicle) {
        vehicle.setForwardInputDown(false);
        vehicle.setBackInputDown(false);
        vehicle.setLeftInputDown(false);
        vehicle.setRightInputDown(false);
        vehicle.setUpInputDown(false);
        vehicle.setDownInputDown(false);
        vehicle.setSprintInputDown(false);
        vehicle.setFireInputDown(false);
        if (vehicle.getTurretControllerIndex() == 0) vehicle.setAiTurretTargetUUID("");
        if (vehicle.getPassengerWeaponStationControllerIndex() == 0) vehicle.setAiPassengerWeaponTargetUUID("");
    }

    public void prepare(VehicleEntity vehicle, VehicleDriver driver, GroundVehicleRoute route) {
        target = null;
        release(vehicle);
        if (driver.isNoAi() || driver.isArmyRecallFrozen()) return;
        if (GroundFacing.prepare(vehicle, driver, route)) return;
        boolean patrolling = route.patrol(vehicle, driver, driver.steeringPoint());
        if (!patrolling && NatoFactory.driveToRally(vehicle, driver)) return;
        if (!patrolling && GroundWaypoint.parkIfArrived(driver, vehicle)) {
            route.drive(vehicle, driver, null, null, null);
            return;
        }
        canTurnWeapon = hasTurningWeapon(vehicle, driver);
        hasFixedWeapon = !canTurnWeapon && hasSeatWeapons(vehicle, 0, driver);
        Vec3 origin = vehicle.position();
        Vec3 destination = driver.commandedDrivePoint();
        VehicleAttackGoal order = driver.hullOrder();
        var current = driver.getCurrentCommandedGoal();
        boolean turretAttackCommand = driver.canKeepTurretOrder(vehicle) && current != null
                && current.goal instanceof TargetAttackGoal;
        if (turretAttackCommand) destination = null; // 点名攻击不是开到目标脚下的移动命令。
        LivingEntity threat = !patrolling && destination == null ? nearbyThreat(vehicle, driver) : null;
        boolean canFight = driver.canFightFromVehicle();
        if (canFight) target = acquireTarget(vehicle, driver, threat);
        else {
            scannedTarget = null;
            scannedHull = null;
        }
        if (patrolling) return;
        double reach = WEAPON_RANGE;
        Entity approachTarget = order != null && order.valid() ? order.hull
                : turretAttackCommand ? driver.vehicleAttackOrder() : null;
        if (destination == null && approachTarget != null && canFight && (canTurnWeapon || hasFixedWeapon)
                && !driver.commandHold() && !driver.isHolding() && vehicle.distanceToSqr(approachTarget) > reach * reach) {
            // 只有没有移动目的地时才主动接近射程；点名攻击不取代玩家指定的行车方向。
            Vec3 delta = approachTarget.position().subtract(origin);
            destination = approachTarget.position().subtract(delta.normalize().scale(reach - 5));
            threat = null;
        }

        // 先驾驶车身，车身移动结束后再单独转炮塔。
        boolean escaping = threat != null;
        boolean canTurnHullToShoot = target != null && hasFixedWeapon
                && !driver.commandHold() && !driver.isHolding();
        Vec3 point = escaping ? escapePoint(vehicle, threat)
                : order == null && !turretAttackCommand ? driver.steeringPoint() : null;
        if (destination != null) {
            if (current != null && GroundVehicleOperator.isGroundMoveOrder(current.goal)) {
                route.drive(vehicle, driver, current.goal, driver.commandHold() ? null : destination, point);
                return;
            }
            double remaining = destination.subtract(origin).horizontalDistance();
            if (remaining < 0.45D) return;
            // 步兵路线有可用的中间点时沿路走，否则直接朝命令位置开。
            if (point == null || point.subtract(origin).horizontalDistance() < 0.8D
                    || remaining <= GroundVehicleOperator.arrivalRadius(vehicle)) point = destination;
        } else if (driver.commandHold() || driver.isHolding()
                || (!escaping && target != null && canTurnWeapon && visibleFromVehicle(vehicle, driver, target))) {
            // 撤到安全距离后，留在射击位置，别让步兵的寻路继续带着车跑。
            point = null;
        }
        boolean turningToShoot = !escaping && destination == null && canTurnHullToShoot;
        // 固定武器要靠车头瞄准。敌人贴近时先拉开，拉开后不再跟着旧的步兵路径跑。
        if (turningToShoot) point = target.position();
        steer(vehicle, point, turningToShoot);
    }

    public static void prepareInfantryDrive(VehicleEntity vehicle, CommandableGunner driver, GroundVehicleRoute route) {
        release(vehicle);
        if (!driver.isAlive() || driver.isNoAi() || driver.isArmyRecallFrozen()) return;
        if (GroundFacing.prepare(vehicle, driver, route) || driver.commandHold()) return;
        Vec3 point = driver.drivingWaypoint();
        if (route.patrol(vehicle, driver, point)) return;
        if (GroundWaypoint.parkIfArrived(driver, vehicle)) {
            route.drive(vehicle, driver, null, null, null);
            return;
        }
        Vec3 destination = GroundVehicleOperator.commandedDrivePoint(driver, () -> false);
        if (destination == null) return;
        var current = driver.getCurrentCommandedGoal();
        if (current != null && GroundVehicleOperator.isGroundMoveOrder(current.goal)) {
            route.drive(vehicle, driver, current.goal, destination, point);
            return;
        }
        Vec3 origin = vehicle.position();
        double remaining = destination.subtract(origin).horizontalDistance();
        if (remaining < 0.45D) return;
        if (point == null || point.subtract(origin).horizontalDistance() < 0.8D
                || remaining <= GroundVehicleOperator.arrivalRadius(vehicle)) {
            point = destination;
        }
        steer(vehicle, point, false);
    }

    static void steer(VehicleEntity vehicle, Vec3 point, boolean turningToShoot) {
        if (point == null || SuperbWarfareCompat.beingTowed(vehicle)) return;
        Vec3 origin = vehicle.position();
        Vec3 offset = point.subtract(origin);
        double distance = offset.horizontalDistance();
        if (distance < 0.30D) return;
        Vec3 ahead = origin.add(offset.x * Math.min(1.0D, 3.0D / distance), 0.0D,
                offset.z * Math.min(1.0D, 3.0D / distance));
        if (!vehicle.level().hasChunkAt(BlockPos.containing(ahead))) return;

        Vector3f forward = vehicle.getForwardDirection();
        double left = forward.z * offset.x - forward.x * offset.z;
        double along = forward.x * offset.x + forward.z * offset.z;
        float turn = (float) Math.toDegrees(Math.atan2(left, along));
        boolean track = vehicle.getEngineInfo() instanceof EngineInfo.Track;
        boolean reverse = !track && !turningToShoot && Math.abs(turn) > 110.0F;
        if (reverse) turn = Mth.wrapDegrees(turn + 180.0F);
        float steer = reverse ? -turn : turn;
        vehicle.setLeftInputDown(steer > 5.0F);
        vehicle.setRightInputDown(steer < -5.0F);
        if (turningToShoot && (track || Math.abs(turn) < 8.0F)) return;
        if (track && Math.abs(turn) > 40.0F) return;

        double speed = vehicle.getDeltaMovement().horizontalDistance();
        if (speed > Mth.clamp(distance * 0.19D, 0.10D, 0.38D)) return;
        vehicle.setForwardInputDown(!reverse);
        vehicle.setBackInputDown(reverse);
    }

    private LivingEntity nearbyThreat(VehicleEntity vehicle, VehicleDriver driver) {
        if (!SquadCombat.mayShift(driver) || SuperbWarfareCompat.beingTowed(vehicle)) {
            retreatThreat = null;
            return null;
        }
        var hull = vehicle.getBoundingBox();
        boolean continuing = SquadCombat.eligible(driver, retreatThreat) && driver.isValidOrForcedAttackTarget(retreatThreat)
                && hull.inflate(8.0D, 2.0D, 8.0D).intersects(retreatThreat.getBoundingBox());
        if (!continuing) retreatThreat = null;
        long now = vehicle.level().getGameTime();
        if (now >= nextThreatScan) {
            nextThreatScan = now + 5;
            LivingEntity nearest = null;
            double distance = Double.POSITIVE_INFINITY;
            for (LivingEntity candidate : vehicle.level().getEntitiesOfClass(LivingEntity.class,
                    hull.inflate(5.0D, 2.0D, 5.0D), e -> SquadCombat.eligible(driver, e))) {
                double d = candidate.distanceToSqr(vehicle);
                if (d >= distance || !driver.isValidOrForcedAttackTarget(candidate)
                        || !visibleFromVehicle(vehicle, driver, candidate)) continue;
                nearest = candidate;
                distance = d;
            }
            if (nearest != null) retreatThreat = nearest;
        }
        return retreatThreat;
    }

    private Vec3 escapePoint(VehicleEntity vehicle, LivingEntity threat) {
        Vec3 origin = vehicle.position();
        Vec3 away = origin.subtract(threat.position()).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() < 1.0E-6D) {
            Vector3f forward = vehicle.getForwardDirection();
            away = new Vec3(-forward.x, 0.0D, -forward.z).normalize();
        }
        var level = vehicle.level();
        var hull = vehicle.getBoundingBox();
        // 短距离探路：避开墙壁、没加载的地形和没有地面支撑的方向。
        for (int angle : ESCAPE_ANGLES) {
            Vec3 direction = away.yRot((float) Math.toRadians(angle));
            boolean clear = true;
            for (int step = 1; step <= 3; step++) {
                Vec3 sample = direction.scale(step);
                BlockPos feet = BlockPos.containing(origin.add(sample));
                var shifted = hull.move(sample).deflate(0.05D);
                if (!level.hasChunkAt(feet) || !level.noCollision(vehicle, shifted)
                        || !level.getBlockCollisions(vehicle, shifted.move(0, -0.85D, 0)).iterator().hasNext()) {
                    clear = false;
                    break;
                }
            }
            if (clear) return origin.add(direction.scale(6.0D));
        }
        return null;
    }

    private Entity acquireTarget(VehicleEntity vehicle, VehicleDriver driver, LivingEntity threat) {
        VehicleAttackGoal order = driver.hullOrder();
        if (order != null) return order.valid() && inWeaponRange(vehicle, order.hull) ? order.hull : null;
        LivingEntity commanded = driver.vehicleAttackOrder();
        if (commanded != null) return inWeaponRange(vehicle, commanded) ? commanded : null;
        var retained = driver.retainedTurretOrder(vehicle);
        if (retained != null) return inWeaponRange(vehicle, retained.target()) ? retained.target() : null;
        LivingEntity ordered = driver.vehicleCombatTarget();
        if (threat != null && inWeaponRange(vehicle, threat)) return threat;
        // 独立检查驾驶位，封闭驾驶舱也能锁定。自动索敌绝不放行空车。
        long now = vehicle.level().getGameTime();
        if (!validTarget(vehicle, driver, scannedHull)) scannedHull = null;
        if (now >= nextHullScan) {
            nextHullScan = now + 10;
            double best = Double.POSITIVE_INFINITY;
            scannedHull = null;
            for (VehicleEntity hull : vehicle.level().getEntitiesOfClass(VehicleEntity.class,
                    vehicle.getBoundingBox().inflate(WEAPON_RANGE))) {
                double d = hull.distanceToSqr(vehicle);
                if (d >= best || !validTarget(vehicle, driver, hull) || !visibleFromVehicle(vehicle, driver, hull)) continue;
                scannedHull = hull;
                best = d;
            }
        }
        if (scannedHull != null && visibleFromVehicle(vehicle, driver, scannedHull)) return scannedHull;
        if (ordered != null && visibleFromVehicle(vehicle, driver, ordered)) return ordered;

        // 车上也会主动找敌人，不依赖步兵战斗目标是否已经被填上。
        if (!validTarget(vehicle, driver, scannedTarget)) scannedTarget = null;
        if (now >= nextTargetScan) {
            nextTargetScan = now + 20;
            double best = Double.POSITIVE_INFINITY;
            for (LivingEntity candidate : vehicle.level().getEntitiesOfClass(LivingEntity.class,
                    vehicle.getBoundingBox().inflate(WEAPON_RANGE), e -> SquadCombat.eligible(driver, e))) {
                double distance = candidate.distanceToSqr(vehicle);
                if (distance >= best || !validTarget(vehicle, driver, candidate)
                        || !visibleFromVehicle(vehicle, driver, candidate)) continue;
                scannedTarget = candidate;
                best = distance;
            }
        }
        if (scannedTarget != null && visibleFromVehicle(vehicle, driver, scannedTarget)) return scannedTarget;
        return ordered;
    }

    private static boolean inWeaponRange(VehicleEntity vehicle, Entity candidate) {
        return vehicle.distanceToSqr(candidate) <= WEAPON_RANGE * WEAPON_RANGE;
    }

    private static boolean validTarget(VehicleEntity vehicle, VehicleDriver driver, Entity candidate) {
        if (candidate == null || !inWeaponRange(vehicle, candidate)) return false;
        VehicleAttackGoal order = driver.hullOrder();
        if (order != null) return candidate == order.hull && order.valid();
        var retained = driver.retainedTurretOrder(vehicle);
        if (retained != null) return candidate == retained.target();
        if (candidate instanceof VehicleEntity hull) return driver.canTargetHull(hull, false);
        if (!(candidate instanceof LivingEntity living) || !SquadCombat.eligible(driver, living)) return false;
        if (living.getVehicle() instanceof VehicleEntity hull && !driver.canTargetHull(hull, false)) return false;
        return driver.vehicleAttackOrder() == living || driver.isValidOrForcedAttackTarget(living);
    }

    private static Entity aimEntity(Entity enemy) {
        return enemy instanceof LivingEntity && enemy.getVehicle() instanceof VehicleEntity vehicle ? vehicle : enemy;
    }

    static Vec3 aimPoint(Entity enemy) {
        if (enemy instanceof VehicleEntity vehicle) return SuperbWarfareCompat.hull(vehicle).getCenter();
        var box = enemy.getBoundingBox();
        Vec3 center = box.getCenter();
        return enemy instanceof LivingEntity ? center.add(0, (box.maxY - box.minY) * 0.2D, 0) : center;
    }

    static boolean visibleFromVehicle(VehicleEntity vehicle, BaseCombatEntity driver, Entity enemy) {
        if (enemy instanceof LivingEntity living && driver.hasCombatTargetVisibility(living)) return true;
        var hull = vehicle.getBoundingBox();
        Vec3 vantage = new Vec3(vehicle.getX(), hull.maxY, vehicle.getZ());
        return clearOfBlocks(vehicle, vantage, aimPoint(aimEntity(enemy)));
    }

    private static boolean clearOfBlocks(Entity vehicle, Vec3 from, Vec3 to) {
        return vehicle.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, vehicle)).getType() == HitResult.Type.MISS;
    }

    private static int turretSeat(VehicleEntity vehicle) {
        return vehicle.hasTurret() ? vehicle.getTurretControllerIndex() : -1;
    }

    private static int stationSeat(VehicleEntity vehicle) {
        return vehicle.hasPassengerWeaponStation() ? vehicle.getPassengerWeaponStationControllerIndex() : -1;
    }

    static boolean hasTurningWeapon(VehicleEntity vehicle, VehicleDriver driver) {
        return hasSeatWeapons(vehicle, turretSeat(vehicle), driver)
                || hasSeatWeapons(vehicle, stationSeat(vehicle), driver);
    }

    private static boolean hasSeatWeapons(VehicleEntity vehicle, int index, VehicleDriver driver) {
        if (index < 0 || index >= vehicle.getMaxPassengers()) return false;
        Entity occupant = vehicle.getNthEntity(index);
        if (index == 0 ? occupant != driver : occupant != null) return false;
        return MountedHands.hasSeatWeapon(vehicle, index);
    }

    static void beginReload(VehicleEntity vehicle, String name, GunData gun) {
        boolean reload = gun.shouldStartReloading(vehicle.getAmmoSupplier());
        boolean bolt = gun.shouldStartBolt();
        if (reload || bolt) vehicle.modifyGunData(name, data -> {
            if (reload) data.startReload();
            if (bolt) data.startBolt();
        });
    }

    public void fire(VehicleEntity vehicle, VehicleDriver driver) {
        if (!driver.canFightFromVehicle() || !validTarget(vehicle, driver, target)) return;
        Entity enemy = aimEntity(target);
        Vec3 aim = aimPoint(enemy);
        int turret = turretSeat(vehicle);
        int station = stationSeat(vehicle);
        boolean turretAvailable = hasSeatWeapons(vehicle, turret, driver);
        boolean stationAvailable = hasSeatWeapons(vehicle, station, driver);
        boolean driverWeaponAvailable = hasSeatWeapons(vehicle, 0, driver);
        long now = vehicle.level().getGameTime();
        if (target != tracking || lastAimTick != now - 1) {
            tracking = target;
            turretAligned = stationAligned = 0;
        }
        lastAimTick = now;
        boolean steerStation = stationAvailable && station != turret;
        boolean turretReady = turretAvailable && turnAndCheck(vehicle, Mount.TURRET, aim);
        boolean stationReady = steerStation && turnAndCheck(vehicle, Mount.STATION, aim);
        turretAligned = turretReady ? Math.min(3, turretAligned + 1) : 0;
        stationAligned = stationReady ? Math.min(3, stationAligned + 1) : 0;
        // 先同步转动，再允许武器发射；换目标、失准和中断跟踪均重新计时。
        TurretPosePacket.send(vehicle, driver, turretAvailable, steerStation);
        if (turretAvailable) fireSeat(vehicle, driver, turret, Mount.TURRET, aim);
        if (steerStation) fireSeat(vehicle, driver, station, Mount.STATION, aim);
        if (driverWeaponAvailable && turret != 0 && station != 0) {
            driver.lookAt(enemy, 30.0F, 30.0F);
            fireSeat(vehicle, driver, 0, Mount.FIXED, aim);
        }
    }

    private static boolean turnAndCheck(VehicleEntity vehicle, Mount mount, Vec3 aim) {
        boolean turret = mount == Mount.TURRET;
        var transform = turret ? vehicle.getBarrelTransform(1.0F) : vehicle.getPassengerWeaponStationBarrelTransform(1.0F);
        var pivot = transform.getTranslation(new org.joml.Vector3d());
        Vec3 direction = aim.subtract(pivot.x, pivot.y, pivot.z);
        if (direction.lengthSqr() < 1.0E-4D) return false;
        if (turret) vehicle.turretAutoAimFromVector(direction);
        else vehicle.passengerWeaponAutoAimFormVector(direction);
        // 检查实际炮管，而非只检查武器配置中的弹道向量。
        Vec3 bore = turret ? vehicle.getBarrelVector(1.0F) : vehicle.getPassengerWeaponStationVector(1.0F);
        return bore.normalize().dot(direction.normalize()) >= Math.cos(Math.toRadians(3.0D));
    }

    private void fireSeat(VehicleEntity vehicle, VehicleDriver driver, int index, Mount mount, Vec3 aim) {
        var seat = vehicle.getSeat(index);
        long now = vehicle.level().getGameTime();
        Entity supplier = vehicle.getAmmoSupplier();
        var retained = driver.retainedTurretOrder(vehicle);
        VehicleEntity approvedHull = retained != null && retained.allowEmpty() && retained.target() == target
                && target instanceof VehicleEntity hull && hull.getPassengers().isEmpty() ? hull : null;

        // 一门武器没对准、正在装填或没有弹药时，继续检查同座位的其它武器。
        for (String name : seat.weapons()) {
            if (name == null) continue;
            GunData gun = vehicle.getGunData(name);
            if (gun == null) continue;
            beginReload(vehicle, name, gun);
            if ((mount == Mount.TURRET && turretAligned < 3) || (mount == Mount.STATION && stationAligned < 3)) continue;
            if (now < nextShot.getOrDefault(name, Long.MIN_VALUE) || !gun.canShoot(supplier)) continue;
            Vec3 muzzle = vehicle.getShootPos(name, 1.0F);
            Vec3 barrel = vehicle.getShootVec(name, 1.0F);
            Vec3 direction = aim.subtract(muzzle);
            if (direction.lengthSqr() < 1.0E-4D || barrel.dot(direction) <= 0.0D) continue;
            double yawError = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(direction.x, direction.z)
                    - Math.atan2(barrel.x, barrel.z))));
            double pitchError = Math.abs(Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())
                    - Math.atan2(barrel.y, barrel.horizontalDistance())));
            if (yawError > 6.0D || pitchError > 10.0D) continue;
            Vec3 barrelEnd = muzzle.add(barrel.normalize().scale(direction.length()));
            if (!clearShot(driver, muzzle, aim, approvedHull) || !clearShot(driver, muzzle, barrelEnd, approvedHull)) continue;
            int rpm = Math.max(1, vehicle.vehicleWeaponRpm(name));
            int cadence = Math.max(1, (1200 + rpm - 1) / rpm);
            int delay = SuperbWarfareCompat.shotDelay(gun);
            nextShot.put(name, now + delay + cadence);
            SuperbWarfareCompat.fire(vehicle, driver, name, target.getUUID(), aim);
            return;
        }
    }

    static boolean clearShot(BaseCombatEntity driver, Vec3 muzzle, Vec3 end, VehicleEntity approvedTarget) {
        Entity source = driver.isPassenger() ? driver.getVehicle() : driver;
        return clearOfBlocks(source, muzzle, end) && !SquadCombat.blockedByVehicle(driver, muzzle, end, approvedTarget)
                && !SquadCombat.protectedLivingInLine(driver, muzzle, end);
    }
}

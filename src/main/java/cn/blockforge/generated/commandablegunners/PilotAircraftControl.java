package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.goals.PrioritizedGoal;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 只控制由本模组的飞行员驾驶的飞机，仍由卓越前线计算动力、碰撞和耗能。 */
public final class PilotAircraftControl {
    enum Kind {
        HELICOPTER, FIXED_WING;

        static Kind of(VehicleEntity vehicle) {
            // 在原模组第一次初始化发动机前也能正确分类。TOM6 使用固定翼引擎的特殊变种。
            return switch (vehicle.computed().getEngineType()) {
                case HELICOPTER -> HELICOPTER;
                case AIRCRAFT, TOM6 -> FIXED_WING;
                default -> null;
            };
        }
    }

    private static final double ROTOR_CLEARANCE = 14.0;
    private static final double WING_CLEARANCE = 25.0;
    private Vec3 holdPoint;
    private Vec3 routePoint;
    private PrioritizedGoal flightMoveOrder;
    private boolean wingReachedOnDeparture;
    private boolean rolling;
    private Vec3 wingDeparture;
    private Set<UUID> wingPassengers;
    private long runwayRetryAt;
    private String wingTakeoffNotice;
    private double wingVerticalSpeed = Double.NaN;
    private Vec3 wingLaunchTrack;
    private Vec3 wingLaunchPoint;
    private long wingRollStarted;
    private boolean wingClimbing;
    private double wingRunwayWidth;
    private long nextRunwayCheck;
    private WingRunway wingRunway;
    private boolean wingFinal;
    private boolean wingTouchdown;
    private long wingGoAroundUntil;
    private Vec3 wingGoAroundTrack;
    private Vec3 wingLandingAnchor;
    private final Map<String, Long> nextWingShot = new HashMap<>();
    private String wingAimWeapon;
    private Entity followTarget;
    private int formationSlot;
    private long formationRefresh;
    private AttackPhase attackPhase;
    private Entity attackTarget;
    private Vec3 attackAxis;
    private float turnHeading;
    private long turnStarted;
    private int wingTurnSide;
    private Vec3 wingPassCenter;
    private boolean wingPullUp;
    private boolean attackAligned;
    private boolean landingInProgress;
    private FlightWaypoint landingStation;
    private Vec3 landingSite;
    private Vec3 pickupReference;
    private boolean pickupParked;
    private long nextLandingSearch;

    private enum AttackPhase { APPROACH, OVERSHOOT, TURN }

    private record FlightPlan(Vec3 point, Vec3 track, double speed, Vec3 aim) {
        FlightPlan(Vec3 point) { this(point, null, Double.NaN, null); }
    }

    /** 升力补偿只在已滑跑到起飞速度或仍有足够空速时生效。 */
    public void afterTravel(VehicleEntity vehicle) {
        if (Double.isNaN(wingVerticalSpeed) || vehicle.isWreck() || vehicle.isInFluidType()
                || (!vehicle.getEngineStart() && !(vehicle.getEngineInfo() instanceof EngineInfo.Tom6 && vehicle.getPower() > 0.12F))
                || vehicle.getMainEngineDamaged() || vehicle.getSubEngineDamaged()) return;
        Vec3 velocity = vehicle.getDeltaMovement();
        double nextY = velocity.y - vehicle.computed().getGravity();
        double correction = Mth.clamp((wingVerticalSpeed - nextY) * 0.48, -0.085, 0.115);
        vehicle.setDeltaMovement(velocity.x, velocity.y + correction, velocity.z);
    }

    public static boolean isAircraft(VehicleEntity vehicle) {
        return vehicle != null && Kind.of(vehicle) != null;
    }

    public static boolean isFixedWing(VehicleEntity vehicle) {
        return vehicle != null && Kind.of(vehicle) == Kind.FIXED_WING;
    }

    public static boolean isHelicopter(VehicleEntity vehicle) {
        return vehicle != null && Kind.of(vehicle) == Kind.HELICOPTER;
    }

    static boolean isGroundTarget(Entity target) {
        if (target instanceof VehicleEntity vehicle && isAircraft(vehicle)) return false;
        if (target.onGround()) return true;
        // 地面单位跳跃或上下台阶时仍可跟踪，但不把高空生物当作地面目标。
        if (Math.abs(target.getDeltaMovement().y) > 0.6) return false;
        return target.level().hasChunkAt(target.blockPosition())
                && target.level().getBlockCollisions(target, target.getBoundingBox().move(0, -2.5, 0)
                        .expandTowards(0, 2.5, 0)).iterator().hasNext();
    }

    static boolean isParked(VehicleEntity vehicle) {
        return vehicle.getDeltaMovement().lengthSqr() < 0.003
                && Math.abs(vehicle.getY() - surface(vehicle, vehicle.position())) < 1.25;
    }

    public static void release(VehicleEntity vehicle) {
        vehicle.setMouseMoveSpeedX(0);
        vehicle.setMouseMoveSpeedY(0);
    }

    public void prepare(VehicleEntity vehicle, VehicleDriver pilot) {
        wingVerticalSpeed = Double.NaN;
        attackAligned = false;
        wingAimWeapon = null;
        DriverVehicleControl.release(vehicle);
        release(vehicle);
        Kind kind = Kind.of(vehicle);
        if (kind == Kind.FIXED_WING) updateWingDeparture(vehicle, pilot);
        boolean unloading = pilot.isLandingForDismount(vehicle);
        var command = pilot.getCurrentCommandedGoal();
        FlightWaypoint station = !unloading && command != null && command.goal instanceof FlightWaypoint leg
                && leg.stop != null && pilot.canAcceptFlightOrders() ? leg : null;
        boolean noEnergy = vehicle.getMaxEnergy() > 0 && vehicle.getEnergy() <= 0;
        if (station != null && !station.stop.matches(vehicle)) {
            pilot.clearCommandedGoals();
            station = null;
        }
        if (station != null && kind == Kind.HELICOPTER && station.stop.unloading()
                && (station.unloadTimedOut(vehicle.level().getGameTime()) || SuperbWarfareCompat.beingTowed(vehicle))) {
            station.stop.failUnload(vehicle);
            pilot.clearCommandedGoals();
            station = null;
        }
        if (station != null && vehicle.getEngineInfo() instanceof EngineInfo.Helicopter engine
                && !SuperbWarfareCompat.beingTowed(vehicle) && !vehicle.isWreck()
                && (!noEnergy || isSettledOnLand(vehicle))) {
            Vec3 center = pilot.commandedFlightPoint();
            if (center != null && serviceStation(vehicle, pilot, engine, station, center)) return;
        }
        boolean leavingStation = landingStation != null;
        landingStation = null;
        Vec3 pickup = kind == Kind.HELICOPTER && !unloading && station == null
                ? pilot.rotorBoarding.pickupPoint(vehicle, pilot) : null;
        if (!pilot.canPilot(vehicle) || !(vehicle.getEngineInfo() instanceof EngineInfo.Helicopter engine)
                || SuperbWarfareCompat.beingTowed(vehicle) || vehicle.isWreck() || noEnergy) {
            if (kind == Kind.FIXED_WING && pilot.canAcceptFlightOrders()
                    && (wingDeparture != null || pilot.commandedFlightPoint() != null
                            || pilot.commandedFlightEntity() != null || pilot.hasExplicitAircraftAttackOrder())) {
                if (noEnergy) wingTakeoffNotice(pilot, "wing_no_energy", ChatFormatting.YELLOW);
                else if (SuperbWarfareCompat.beingTowed(vehicle))
                    wingTakeoffNotice(pilot, "wing_not_ready", ChatFormatting.YELLOW);
            }
            attackTarget = null;
            attackPhase = null;
            landingInProgress = unloading || pickup != null;
            return;
        }
        if (kind == Kind.FIXED_WING && unloading && engine instanceof EngineInfo.Aircraft wing) {
            if (!landingInProgress) {
                holdPoint = null;
                resetWingLanding();
            }
            landingInProgress = true;
            attackTarget = null;
            attackPhase = null;
            landWing(vehicle, wing, null);
            return;
        }
        if (kind == Kind.HELICOPTER && (unloading || pickup != null)) {
            if (leavingStation || !landingInProgress || (pickup == null) != (pickupReference == null)) {
                holdPoint = vehicle.position();
                landingSite = null;
                pickupParked = false;
                nextLandingSearch = 0;
            }
            pickupReference = pickup;
            landingInProgress = true;
            attackTarget = null;
            attackPhase = null;
            landRotor(vehicle, engine, pickup, false);
            return;
        }
        if (landingInProgress) {
            holdPoint = null;
            if (kind == Kind.FIXED_WING) resetWingLanding();
        }
        landingInProgress = false;
        landingSite = null;
        pickupReference = null;
        pickupParked = false;
        nextLandingSearch = 0;
        Vec3 origin = vehicle.position();
        if (kind == Kind.HELICOPTER) {
            double climb = pilot.rotorClimbTarget(vehicle);
            if (Double.isFinite(climb)) {
                holdPoint = null;
                Vec3 velocity = vehicle.getDeltaMovement();
                Vec3 correction = horizontal(velocity).scale(-2.5);
                Vec3 nose = heading(vehicle.getYRot());
                float pitch = (float) Mth.clamp(correction.dot(nose) * 45, -14, 14);
                float roll = (float) Mth.clamp(correction.dot(sideOf(nose)) * 43, -14, 14);
                setAttitude(vehicle, vehicle.getYRot(), approach(vehicle.getXRot(), pitch, 2),
                        approach(vehicle.getRoll(), roll, 2));
                rotorPower(vehicle, engine, velocity, Mth.clamp((climb - origin.y) * 0.09, 0.15, 0.42));
                return;
            }
        }
        boolean airborne = !vehicle.onGround() && !isParked(vehicle);
        boolean active = pilot.canAcceptFlightOrders();
        Entity enemy = pilot.aircraftAttackTarget();
        Entity follow = active && enemy == null ? pilot.commandedFlightEntity() : null;
        Vec3 move = active && enemy == null && follow == null ? pilot.commandedFlightPoint() : null;
        var moveOrder = move != null ? pilot.getCurrentCommandedGoal() : null;
        FlightWaypoint waypoint = moveOrder != null && moveOrder.goal instanceof FlightWaypoint leg ? leg : null;
        if (enemy != attackTarget || follow != followTarget || !java.util.Objects.equals(move, routePoint)
                || moveOrder != flightMoveOrder) {
            holdPoint = null;
            runwayRetryAt = 0;
            wingTakeoffNotice = null;
            wingReachedOnDeparture = false;
        }
        flightMoveOrder = moveOrder;
        if (enemy != attackTarget) attackPhase = null;
        if (follow != followTarget) formationRefresh = Long.MIN_VALUE;
        attackTarget = enemy;
        followTarget = follow;
        routePoint = move;

        FlightPlan plan = null;
        boolean moving = moveOrder != null && vehicle.level().getWorldBorder().isWithinBounds(BlockPos.containing(move));
        // 远端坐标用于定向即可。地形由起飞及沿途探测负责，不要求整条航线或终点已加载。
        if (enemy != null) {
            plan = kind == Kind.FIXED_WING ? wingAttackPlan(vehicle, enemy) : rotorAttackPlan(vehicle, enemy);
        } else if (follow != null) {
            plan = followPlan(vehicle, follow, kind);
        } else if (moving) {
            plan = new FlightPlan(move);
        } else if (active && kind == Kind.FIXED_WING && wingDeparture != null) {
            plan = new FlightPlan(wingDeparture);
        }
        if (plan == null && holdPoint == null) holdPoint = origin;
        if (plan != null) holdPoint = null;
        Vec3 point = plan != null ? plan.point : holdPoint;
        double remaining = horizontalDistance(origin, point);
        double speed = vehicle.getDeltaMovement().horizontalDistance();
        if (kind == Kind.HELICOPTER) {
            rotor(vehicle, engine, plan, point, remaining);
            if (moving && station == null && (waypoint == null ? remaining < 2.5 && speed < 0.16
                    : waypoint.approach.reached(vehicle.level().getGameTime(), origin.x - point.x, origin.z - point.z,
                            false, waypoint.flyThrough, speed))) {
                holdPoint = move;
                pilot.completeFlightMove(moveOrder);
            }
        } else if (engine instanceof EngineInfo.Aircraft wing) {
            boolean reached = moving && remaining < 13;
            if (moving && waypoint != null) {
                // 滑跑或直线爬升时经过了起点，也要记住；到安全高度后才允许转向。
                if ((rolling || wingClimbing) && reached) wingReachedOnDeparture = true;
                if (airborne && !rolling && !wingClimbing) {
                    long tick = vehicle.level().getGameTime();
                    reached = waypoint.approach.reached(tick, origin.x - point.x, origin.z - point.z,
                            true, waypoint.flyThrough, speed);
                    if (!reached && waypoint.approach.extending(tick))
                        plan = new FlightPlan(point, heading(vehicle.getYRot()), Double.NaN, null);
                }
            }
            fixedWing(vehicle, wing, pilot, plan, point, reached);
            if (moving && station == null && airborne && !rolling && !wingClimbing && (reached || wingReachedOnDeparture)) {
                holdPoint = move;
                pilot.completeFlightMove(moveOrder);
            }
        }
    }

    /** 停靠是本段航点的一部分。即使飞过标记或刹住机轮，也不能提前推进命令队列。 */
    private boolean serviceStation(VehicleEntity vehicle, VehicleDriver pilot, EngineInfo.Helicopter engine,
                                   FlightWaypoint station, Vec3 center) {
        boolean wing = isFixedWing(vehicle);
        double distance = horizontalDistance(vehicle.position(), center);
        boolean parked = isSettledOnLand(vehicle);
        if (landingStation != station) {
            if (parked || vehicle.onGround()) {
                if (distance > 10 || rolling) return false;
            } else if (wing ? rolling || wingClimbing || distance > 90 : distance > 22) {
                return false;
            }
            landingStation = station;
            resetWingLanding();
            landingSite = null;
            holdPoint = vehicle.position();
            pickupParked = parked;
            pickupReference = null;
        }
        landingInProgress = true;
        attackTarget = null;
        attackPhase = null;
        wingDeparture = null;
        if (wing && engine instanceof EngineInfo.Aircraft aircraft) {
            landWing(vehicle, aircraft, center);
        } else {
            landRotor(vehicle, engine, center, true);
        }
        if (distance <= (wing ? 40 : 36) && station.stop.ready(vehicle, pilot, center)) {
            var current = pilot.getCurrentCommandedGoal();
            if (current != null && current.goal == station) {
                pilot.rotorBoarding.cancel(vehicle);
                pilot.completeFlightMove(current);
            }
        }
        return true;
    }

    private void updateWingDeparture(VehicleEntity vehicle, VehicleDriver pilot) {
        boolean parked = isSettledOnLand(vehicle);
        Set<UUID> aboard = null;
        for (Entity rider : vehicle.getPassengers()) {
            if (rider == pilot || !(rider instanceof LivingEntity) || !rider.isAlive()) continue;
            if (aboard == null) aboard = new HashSet<>();
            aboard.add(rider.getUUID());
        }
        if (parked && pilot.canAcceptFlightOrders() && wingPassengers != null && aboard != null
                && !wingPassengers.containsAll(aboard)) {
            // 固定翼只在停稳时检测新乘客；接人后仍走正常的跑道检查和滑跑起飞。
            wingDeparture = vehicle.position().add(heading(vehicle.getYRot()).scale(60)).add(0, WING_CLEARANCE, 0);
            runwayRetryAt = 0;
        } else if (aboard == null || !pilot.canAcceptFlightOrders()
                || wingDeparture != null && vehicle.getY() >= wingDeparture.y - 6) {
            wingDeparture = null;
        }
        wingPassengers = aboard == null ? Set.of() : aboard;
    }

    private FlightPlan followPlan(VehicleEntity vehicle, Entity target, Kind kind) {
        Vec3 center = target.position();
        Vec3 motion = horizontal(target.getDeltaMovement());
        Vec3 forward = motion.lengthSqr() < 0.02 ? heading(target.getYRot()) : motion.normalize();
        if (kind == Kind.HELICOPTER) {
            Vec3 point = center.subtract(forward.scale(10)).add(0, 8, 0);
            return new FlightPlan(point, null, motion.horizontalDistance(), null);
        }
        if (target instanceof VehicleEntity leader && isFixedWing(leader)
                && leader.getNthEntity(0) instanceof Player && !leader.onGround() && !isParked(leader)) {
            long now = leader.level().getGameTime();
            if (now >= formationRefresh) {
                // 同一长机的僚机按编号排序，各占一个位置，不会因为编号取余挤在一起。
                formationSlot = leader.level().getEntitiesOfClass(VehicleEntity.class, leader.getBoundingBox().inflate(192),
                        other -> other.getId() < vehicle.getId() && isFixedWing(other) && !other.isWreck()
                                && other.getNthEntity(0) instanceof VehicleDriver pilot && pilot.canAcceptFlightOrders()
                                && pilot.aircraftAttackTarget() == null && pilot.commandedFlightEntity() == leader).size();
                formationRefresh = now + 20;
            }
            Vec3 side = sideOf(forward);
            double spacing = Math.max(16, leader.getBbWidth() + 6);
            int row = formationSlot / 2 + 1;
            int sideSign = formationSlot % 2 == 0 ? -1 : 1;
            Vec3 slot = center.add(side.scale(spacing * row * sideSign))
                    .subtract(forward.scale(spacing * (2.0 + formationSlot * 0.65))).add(0, 4 + row * 2, 0);
            Vec3 error = horizontal(slot.subtract(vehicle.position()));
            // 优先跟住长机的前进方向，向自己的位置逐渐靠拢，而不是飞过位置后掉头追。
            double speed = Mth.clamp(motion.horizontalDistance() + error.dot(forward) * 0.045, 0.85, 2.65);
            Vec3 track = error.lengthSqr() > 65 * 65 && error.dot(forward) < -38
                    ? error.normalize() : forward.scale(26).add(error.scale(0.85)).normalize();
            if (track.dot(forward) < 0.15 && error.lengthSqr() <= 65 * 65)
                track = forward.scale(0.4).add(side.scale(Mth.clamp(error.dot(side) * 0.07, -1, 1))).normalize();
            return new FlightPlan(slot, track, speed, null);
        }
        Vec3 point = center.add(motion.scale(14)).add(0, 22, 0);
        double speed = vehicle.getDeltaMovement().horizontalDistance();
        return new FlightPlan(point, orbitTrack(vehicle, point, Math.max(42, speed * 32)), Double.NaN, null);
    }

    private FlightPlan rotorAttackPlan(VehicleEntity vehicle, Entity target) {
        Vec3 origin = vehicle.position();
        Vec3 aim = DriverVehicleControl.aimPoint(target);
        Vec3 toTarget = horizontal(aim.subtract(origin));
        Vec3 nose = heading(vehicle.getYRot());
        long now = vehicle.level().getGameTime();
        // 直升机飞过目标 45 格后开始回转；航点再多留 5 格给转弯前的惯性。
        double extension = 50;
        double altitude = 15;
        if (attackPhase == null) {
            // attackAxis 指向飞机当前所在侧；航点放在目标另一侧，保证一定会穿过目标。
            attackAxis = toTarget.lengthSqr() > 4 ? toTarget.normalize().scale(-1) : nose.scale(-1);
            attackPhase = AttackPhase.APPROACH;
        }
        double along = -toTarget.dot(attackAxis);
        if (attackPhase == AttackPhase.APPROACH && along < -3) attackPhase = AttackPhase.OVERSHOOT;
        if (attackPhase == AttackPhase.OVERSHOOT && along <= -extension + 5) {
            attackPhase = AttackPhase.TURN;
            // 固定一次回转方向，不因目标经过机头正后方而左右反复切换。
            turnHeading = bearing(attackAxis) + ((vehicle.getId() & 1) == 0 ? 135 : -135);
            turnStarted = now;
        }
        if (attackPhase == AttackPhase.TURN) {
            float error = Math.abs(Mth.wrapDegrees(turnHeading - vehicle.getYRot()));
            if (error <= 12 || now - turnStarted > 100) {
                attackAxis = toTarget.lengthSqr() > 4 ? toTarget.normalize().scale(-1) : nose.scale(-1);
                along = -toTarget.dot(attackAxis);
                attackPhase = AttackPhase.APPROACH;
            } else {
                Vec3 track = heading(turnHeading);
                return new FlightPlan(origin.add(track.scale(18)).add(0, aim.y + altitude - origin.y, 0),
                        track, 0.36, null);
            }
        }
        boolean approach = attackPhase == AttackPhase.APPROACH;
        // 航点放在飞机当前所在侧的对面，攻击航线必然穿过目标，而不是在目标前方急转。
        Vec3 point = aim.subtract(attackAxis.scale(extension + 14)).add(0, altitude, 0);
        Vec3 track = horizontal(point.subtract(origin)).normalize();
        // 只在进场阶段把武器对准目标；飞过目标后不再倒飞瞄准，而是继续拉开距离。
        Vec3 shot = approach && along > 0 && toTarget.lengthSqr() <= 76 * 76 ? aim : null;
        return new FlightPlan(point, track, 0.42, shot);
    }

    private FlightPlan wingAttackPlan(VehicleEntity vehicle, Entity target) {
        Vec3 origin = vehicle.position();
        Vec3 aim = wingTargetPoint(target);
        Vec3 toTarget = horizontal(aim.subtract(origin));
        Vec3 nose = heading(vehicle.getYRot());
        double speed = vehicle.getDeltaMovement().horizontalDistance();
        long now = vehicle.level().getGameTime();
        double extension = Mth.clamp(60 + speed * 24, 76, 110);
        if (attackPhase == null) {
            // 第一趟先飞过目标，给机体留出进场和回转空间，不在近距离猛压机头。
            Vec3 inbound = toTarget.lengthSqr() > 16 ? toTarget.normalize() : nose;
            if (toTarget.lengthSqr() < 24 * 24 && nose.dot(inbound) < 0.6) inbound = nose;
            attackAxis = inbound;
            wingPassCenter = aim;
            wingPullUp = true;
            attackPhase = AttackPhase.OVERSHOOT;
        }
        double along = horizontal(wingPassCenter.subtract(origin)).dot(attackAxis);
        if (attackPhase == AttackPhase.APPROACH && (along < 10 || toTarget.dot(nose) <= 0)) {
            attackPhase = AttackPhase.OVERSHOOT;
            wingPullUp = true;
        }
        if (attackPhase == AttackPhase.OVERSHOOT && (along <= -extension
                || nose.dot(attackAxis) < -0.5 && along < 0)) {
            attackPhase = AttackPhase.TURN;
            turnStarted = now;
            Vec3 inbound = toTarget.normalize();
            wingTurnSide = Math.signum(Mth.wrapDegrees(bearing(inbound) - vehicle.getYRot())) < 0 ? -1 : 1;
            turnHeading = vehicle.getYRot();
        }
        if (attackPhase == AttackPhase.TURN) {
            Vec3 inbound = toTarget.normalize();
            if ((toTarget.lengthSqr() > 36 * 36 && nose.dot(inbound) >= 0.91) || now - turnStarted > 150) {
                attackAxis = inbound.lengthSqr() > 0.01 ? inbound : nose;
                wingPassCenter = aim;
                wingPullUp = false;
                attackPhase = AttackPhase.APPROACH;
            } else {
                // 一整次回转只朝一个方向，避免目标进入机尾附近时左右摇摆。
                float step = Mth.clamp(Math.abs(Mth.wrapDegrees(turnHeading - vehicle.getYRot())) + 3, 5, 11);
                turnHeading = vehicle.getYRot() + wingTurnSide * step;
                Vec3 track = heading(turnHeading);
                return new FlightPlan(origin.add(track.scale(46)).add(0, aim.y + 32 - origin.y, 0), track, 1.05, null);
            }
        }
        boolean approach = attackPhase == AttackPhase.APPROACH;
        Vec3 point = wingPassCenter.add(attackAxis.scale(extension + 20)).add(0, approach ? 25 : 36, 0);
        Vec3 track = horizontal(point.subtract(origin)).normalize();
        boolean withinLeg = approach && !wingPullUp && toTarget.lengthSqr() >= 16 * 16
                && toTarget.lengthSqr() <= 78 * 78 && nose.dot(toTarget.normalize()) > 0.75;
        return new FlightPlan(point, track, approach ? 1.32 : 1.44, withinLeg ? aim : null);
    }

    private static Vec3 wingTargetPoint(Entity target) {
        Entity body = target instanceof LivingEntity && target.getVehicle() instanceof VehicleEntity vehicle ? vehicle : target;
        return DriverVehicleControl.aimPoint(body);
    }

    private static Vec3 orbitTrack(VehicleEntity vehicle, Vec3 point, double radius) {
        Vec3 outward = horizontal(vehicle.position().subtract(point));
        Vec3 radial = outward.lengthSqr() < 1 ? heading(vehicle.getYRot()) : outward.normalize();
        return sideOf(radial).subtract(radial.scale(Mth.clamp((outward.length() - radius) / radius, -0.8, 1.8))).normalize();
    }

    private void rotor(VehicleEntity vehicle, EngineInfo.Helicopter engine, FlightPlan plan, Vec3 point, double remaining) {
        Vec3 origin = vehicle.position();
        if ((vehicle.onGround() || isParked(vehicle)) && (plan == null || plan.track == null && remaining < 2.5
                && point.y < origin.y + ROTOR_CLEARANCE)) {
            vehicle.setPower(Math.max(0, vehicle.getPower() - 0.025F));
            // 避免已在起点附近的地面指令无谓地触发起飞。
            return;
        }
        double localSurface = surface(vehicle, origin);
        if (Double.isNaN(localSurface)) return;
        Vec3 velocity = vehicle.getDeltaMovement();
        Vec3 offset = horizontal(point.subtract(origin));
        Vec3 direction = plan != null && plan.track != null ? plan.track : offset.normalize();
        double forwardSurface = groundAhead(vehicle, origin, direction, Math.min(remaining, 22), localSurface);
        double driftSurface = groundAhead(vehicle, origin, horizontal(velocity).normalize(),
                Math.min(18, velocity.horizontalDistance() * 24), localSurface);
        boolean blocked = Double.isNaN(forwardSurface) || Double.isNaN(driftSurface);
        double nearbySurface = Math.max(localSurface, Math.max(
                Double.isNaN(forwardSurface) ? localSurface : forwardSurface,
                Double.isNaN(driftSurface) ? localSurface : driftSurface));
        double height = clampAltitude(vehicle, Math.max(nearbySurface + ROTOR_CLEARANCE, point.y));
        boolean clearingGround = blocked || vehicle.getY() < nearbySurface + 7;
        double motion = plan != null && Double.isFinite(plan.speed) ? plan.speed : 0;
        double speed = clearingGround ? 0 : plan != null && plan.track != null
                ? motion : Math.min(0.68, remaining * 0.055 + Math.min(0.38, motion));
        Vec3 correction = direction.scale(speed).subtract(horizontal(velocity));

        Vec3 nose = heading(vehicle.getYRot());
        Vec3 side = sideOf(nose);
        Vec3 aim = !clearingGround && plan != null ? plan.aim : null;
        Vec3 facing = aim == null ? direction : horizontal(aim.subtract(origin));
        float yaw = (remaining > 3 || aim != null) && !blocked && facing.lengthSqr() > 0.01
                ? advanceYaw(vehicle, bearing(facing), 2.8F) : vehicle.getYRot();
        float pitch = (float) Mth.clamp(correction.dot(nose) * 45, -19, 22);
        float roll = (float) Mth.clamp(correction.dot(side) * 43, -18, 18);
        if (aim != null && nose.dot(facing.normalize()) > 0.92) {
            pitch = Mth.clamp(diveAngle(origin, aim), -8, 25);
            attackAligned = true;
        }
        setAttitude(vehicle, yaw, approach(vehicle.getXRot(), pitch, 2.3F), approach(vehicle.getRoll(), roll, 2.3F));

        rotorPower(vehicle, engine, velocity, Mth.clamp((height - origin.y) * 0.075, -0.32, 0.48));
    }

    static boolean isSettledOnLand(VehicleEntity vehicle) {
        Vec3 velocity = vehicle.getDeltaMovement();
        return !vehicle.isInFluidType() && velocity.horizontalDistanceSqr() < 0.0064
                && Math.abs(velocity.y) < 0.12 && SuperbWarfareCompat.grounded(vehicle);
    }

    private void landRotor(VehicleEntity vehicle, EngineInfo.Helicopter engine, Vec3 pickup, boolean station) {
        Vec3 origin = vehicle.position();
        Vec3 velocity = vehicle.getDeltaMovement();
        Vec3 stop = landingSite == null ? pickup : landingSite;
        boolean atPickup = pickup == null || pickupParked
                || horizontalDistance(origin, stop) <= 8 && Math.abs(origin.y - stop.y) <= 4;
        if (atPickup && !vehicle.isInFluidType() && SuperbWarfareCompat.grounded(vehicle) && velocity.y <= 0.02) {
            boolean settled = isSettledOnLand(vehicle);
            if (pickup != null && settled) pickupParked = true;
            setAttitude(vehicle, vehicle.getYRot(), approach(vehicle.getXRot(), 0, 2.3F),
                    approach(vehicle.getRoll(), 0, 2.3F));
            vehicle.setPower(settled || pickupParked ? 0 : Math.max(0, vehicle.getPower() - 0.025F));
            return;
        }

        long now = vehicle.level().getGameTime();
        if (now >= nextLandingSearch) {
            nextLandingSearch = now + 15;
            AABB hull = SuperbWarfareCompat.hull(vehicle);
            double radius = 0.75 + Math.max(Math.max(origin.x - hull.minX, hull.maxX - origin.x),
                    Math.max(origin.z - hull.minZ, hull.maxZ - origin.z));
            if (landingSite != null) landingSite = landingPad(vehicle, landingSite, radius);
            if (landingSite == null || pickup != null && (horizontalDistance(pickup, landingSite) > 36
                    || Math.abs(landingSite.y - pickup.y) > 3)) {
                // 固定站点若本身是空地，优先落在标记处；接人时有人占位则改找侧面的空地。
                landingSite = station && pickup != null ? landingPad(vehicle, pickup, radius) : null;
                if (landingSite == null || pickup != null && Math.abs(landingSite.y - pickup.y) > 3)
                    landingSite = findLandingPad(vehicle, pickup != null ? pickup : holdPoint != null ? holdPoint : origin,
                            radius, pickup != null);
            }
        }
        if (landingSite == null) {
            // 不往水面或未加载地形里降；先刹住水平速度，稍后重试。
            if (holdPoint == null) holdPoint = origin;
            rotor(vehicle, engine, null, holdPoint, horizontalDistance(origin, holdPoint));
            return;
        }

        Vec3 offset = horizontal(landingSite.subtract(origin));
        double remaining = offset.horizontalDistance();
        double heightAbovePad = origin.y - landingSite.y;
        if (remaining > 4.0 || heightAbovePad > 7 && remaining > 2.5) {
            Vec3 approach = landingSite.add(0, ROTOR_CLEARANCE, 0);
            rotor(vehicle, engine, new FlightPlan(approach), approach, remaining);
            return;
        }

        // 靠近落点后，不再执行巡航的最低高度限制，先刹住平移再缓缓贴地。
        Vec3 correction = offset.scale(0.13).subtract(horizontal(velocity).scale(2.5));
        Vec3 nose = heading(vehicle.getYRot());
        float pitch = (float) Mth.clamp(correction.dot(nose) * 45, -14, 14);
        float roll = (float) Mth.clamp(correction.dot(sideOf(nose)) * 43, -14, 14);
        setAttitude(vehicle, vehicle.getYRot(), approach(vehicle.getXRot(), pitch, 2), approach(vehicle.getRoll(), roll, 2));
        boolean centered = remaining <= 1.65 && velocity.horizontalDistanceSqr() <= 0.0256;
        double desiredY = centered ? -Mth.clamp(heightAbovePad * 0.06, 0.10, 0.28)
                : Mth.clamp((landingSite.y + 2.5 - origin.y) * 0.12, 0, 0.20);
        rotorPower(vehicle, engine, velocity, desiredY);
    }

    private static Vec3 findLandingPad(VehicleEntity vehicle, Vec3 origin, double radius, boolean pickup) {
        Vec3 best = pickup ? null : landingPad(vehicle, origin, radius);
        if (best != null) return best;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                if (x == 0 && z == 0) continue;
                Vec3 candidate = origin.add(x * 6, 0, z * 6);
                double distance = origin.distanceToSqr(candidate);
                if (distance >= bestDistance || pickup && distance < (radius + 1) * (radius + 1)) continue;
                Vec3 pad = landingPad(vehicle, candidate, radius);
                if (pad != null && (!pickup || Math.abs(pad.y - origin.y) <= 3)) {
                    best = pad;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private static Vec3 landingPad(VehicleEntity vehicle, Vec3 point, double radius) {
        double height = surface(vehicle, point);
        if (Double.isNaN(height) || height + 4 > vehicle.level().getMaxBuildHeight()) return null;
        int steps = Mth.ceil(radius);
        for (int x = -steps; x <= steps; x++) {
            for (int z = -steps; z <= steps; z++) {
                BlockPos floor = BlockPos.containing(point.x + x, height - 1, point.z + z);
                if (!vehicle.level().getWorldBorder().isWithinBounds(floor)
                        || surface(vehicle, Vec3.atCenterOf(floor)) != height) return null;
                var state = vehicle.level().getBlockState(floor);
                if (!state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES)
                        || !state.isFaceSturdy(vehicle.level(), floor, Direction.UP)) return null;
            }
        }
        AABB pad = new AABB(point.x - radius, height, point.z - radius,
                point.x + radius, height + 3, point.z + radius);
        if (vehicle.level().getBlockCollisions(vehicle, pad).iterator().hasNext()
                || !vehicle.level().getEntities(vehicle, pad, entity -> entity.isAlive()
                        && entity.getRootVehicle() != vehicle && (entity instanceof LivingEntity || entity instanceof VehicleEntity)).isEmpty()) return null;
        return new Vec3(point.x, height, point.z);
    }

    private static void rotorPower(VehicleEntity vehicle, EngineInfo.Helicopter engine, Vec3 velocity, double desiredY) {
        // 桨叶倾斜时垂直升力会下降；按当前姿态和爬升速度补偿。
        double lift = Math.max(0.04, engine.getLiftSpeed()) * 0.66 * Math.max(0.7, vehicle.getUpVec(1).y);
        double gravity = vehicle.computed().getGravity();
        float power = (float) Mth.clamp((gravity + (desiredY - velocity.y) * 0.18) / lift, 0.012, 0.36);
        vehicle.setForwardInputDown(!vehicle.getEngineStart() || power > vehicle.getPower() + 0.007);
        vehicle.setEngineStartOver(true);
        vehicle.setPower(approach(vehicle.getPower(), power, 0.014F));
    }

    private void resetWingLanding() {
        wingRunway = null;
        wingFinal = false;
        wingTouchdown = false;
        wingGoAroundUntil = 0;
        wingGoAroundTrack = null;
        wingLandingAnchor = null;
        nextLandingSearch = 0;
    }

    private void landWing(VehicleEntity vehicle, EngineInfo.Aircraft engine, Vec3 station) {
        rolling = false;
        wingClimbing = false;
        Vec3 origin = vehicle.position();
        Vec3 velocity = vehicle.getDeltaMovement();
        double speed = velocity.horizontalDistance();
        Vec3 nose = heading(vehicle.getYRot());
        Vec3 drift = speed > 0.1 ? horizontal(velocity).normalize() : nose;
        long now = vehicle.level().getGameTime();
        if (wingLandingAnchor == null) {
            wingLandingAnchor = station != null ? station : origin;
            wingRunwayWidth = WingRunway.halfWidth(vehicle);
        }
        if (!vehicle.isInFluidType() && (vehicle.onGround() || isSettledOnLand(vehicle)
                || SuperbWarfareCompat.grounded(vehicle) && velocity.y < 0.05 && (wingFinal || wingTouchdown))) {
            wingTouchdown = true;
            brakeWing(vehicle);
            return;
        }
        if (wingTouchdown && wingRunway != null && origin.y < wingRunway.touchdown().y + 3 && velocity.y < 0.2) {
            // 接地后一小次弹跳仍沿跑道刹车，不因接触信号闪断而重新拉升。
            brakeWing(vehicle);
            return;
        }
        wingTouchdown = false;
        if (wingRunway != null && now >= nextLandingSearch) {
            nextLandingSearch = now + 8;
            if (!wingRunway.open(vehicle, wingRunwayWidth)) missWingRunway(now, drift);
        }
        if (wingRunway != null) {
            double remaining = wingRunway.remaining(origin);
            double offset = horizontal(wingRunway.touchdown().subtract(origin)).dot(sideOf(wingRunway.track()));
            double above = origin.y - wingRunway.touchdown().y;
            double glide = Mth.clamp(remaining * 0.32 + 0.35, 0.35, 18);
            boolean inline = Math.abs(offset) < 3.5 && drift.dot(wingRunway.track()) > 0.94
                    && nose.dot(wingRunway.track()) > 0.96;
            if (!wingFinal && inline && remaining > 10 && remaining < 54 && above <= glide + 4
                    && speed < 1.65 && wingRunway.clearGlide(vehicle, remaining, wingRunwayWidth)) wingFinal = true;
            if (wingFinal) {
                if (Math.abs(offset) > 5 || drift.dot(wingRunway.track()) < 0.84 || remaining < -7
                        || remaining < 9 && (above > 5 || speed > 1.35) || vehicle.isInFluidType()) {
                    missWingRunway(now, drift);
                } else {
                    Vec3 track = wingRunway.track().add(sideOf(wingRunway.track())
                            .scale(Mth.clamp(offset * 0.085, -0.25, 0.25))).normalize();
                    double desiredY = Mth.clamp((glide - above) * 0.19 - (remaining > 6 ? 0.21 : 0.12), -0.40, 0.18);
                    if (remaining < 7 && above < 1.5) desiredY = -0.13;
                    float pitch = above < 2.0 && remaining < 9 ? -4 : (float) Mth.clamp(-desiredY * 26, -8, 12);
                    vehicle.setGearUp(false);
                    vehicle.setDownInputDown(true);
                    if (speed >= 0.52 || above < 2.0) wingVerticalSpeed = desiredY;
                    steerWing(vehicle, velocity, track, pitch, 1.7F, 13);
                    double desiredSpeed = remaining < 14 ? 0.70 : 0.92;
                    throttle(vehicle, cruisePower(engine, desiredSpeed, speed));
                    return;
                }
            } else if (remaining < 9 && drift.dot(wingRunway.track()) > 0.6 && Math.abs(offset) < 12) {
                missWingRunway(now, drift);
            }
        }
        if (now < wingGoAroundUntil) {
            Vec3 track = wingGoAroundTrack;
            Vec3 climb = origin.add(track.scale(52)).add(0, 5, 0);
            cruiseWing(vehicle, engine, new FlightPlan(climb, track, 1.35, null), climb, WING_CLEARANCE);
            return;
        }
        if (wingRunway == null && now >= nextLandingSearch) {
            nextLandingSearch = now + 30;
            wingRunway = station == null ? WingRunway.find(vehicle, origin, drift, wingRunwayWidth)
                    : WingRunway.atStation(vehicle, station, drift, wingRunwayWidth);
        }
        if (wingRunway == null) {
            double floor = surface(vehicle, wingLandingAnchor);
            Vec3 hold = Double.isFinite(floor) ? new Vec3(wingLandingAnchor.x, floor + 18, wingLandingAnchor.z)
                    : origin;
            cruiseWing(vehicle, engine, null, hold, 18);
            return;
        }
        Vec3 entry = wingRunway.entry();
        double distance = wingRunway.remaining(origin);
        boolean onApproach = drift.dot(wingRunway.track()) > 0.62 && distance > 12
                && Math.abs(horizontal(entry.subtract(origin)).dot(sideOf(wingRunway.track()))) < 16;
        // 运输航线从巡航高度切入，提前留出下降距离，避免刚到下滑线就已飞得过高。
        double approachHeight = station == null ? 23 : 16;
        Vec3 point = onApproach ? wingRunway.touchdown().add(wingRunway.track().scale(15))
                .add(0, Mth.clamp(distance * 0.30 + 1, 5, approachHeight), 0)
                : entry.subtract(wingRunway.track().scale(6));
        Vec3 track = horizontal(point.subtract(origin)).normalize();
        // 先飞到跑道延长线，再沿它进场；不朝接地点切内弯。
        if (!onApproach && horizontalDistance(origin, point) < 15) {
            track = wingRunway.track();
        }
        cruiseWing(vehicle, engine, new FlightPlan(point, track, 0.96, null), point, 11);
        if (onApproach) vehicle.setGearUp(false);
    }

    private void missWingRunway(long now, Vec3 track) {
        wingRunway = null;
        wingFinal = false;
        wingGoAroundTrack = track;
        wingGoAroundUntil = now + 38;
        nextLandingSearch = wingGoAroundUntil;
    }

    private static void brakeWing(VehicleEntity vehicle) {
        vehicle.setGearUp(false);
        vehicle.setDownInputDown(true);
        vehicle.setPower(Math.max(0, vehicle.getPower() - 0.13F));
        setAttitude(vehicle, vehicle.getYRot(), approach(vehicle.getXRot(), 0, 2), approach(vehicle.getRoll(), 0, 2));
        if (isSettledOnLand(vehicle)) {
            vehicle.setPower(0);
            vehicle.setEngineStart(false);
            vehicle.setEngineStartOver(false);
        }
    }

    private void fixedWing(VehicleEntity vehicle, EngineInfo.Aircraft engine, VehicleDriver pilot,
                           FlightPlan plan, Vec3 point, boolean nearbyMove) {
        Vec3 origin = vehicle.position();
        Vec3 velocity = vehicle.getDeltaMovement();
        Vec3 nose = heading(vehicle.getYRot());
        double localSurface = surface(vehicle, origin);
        long now = vehicle.level().getGameTime();
        double speed = velocity.horizontalDistance();
        double rotationSpeed = engine instanceof EngineInfo.Tom6 ? 0.53 : 0.65;
        boolean grounded = vehicle.onGround() || isParked(vehicle)
                || SuperbWarfareCompat.grounded(vehicle) && velocity.y < 0.06;
        // 轮子越过方块接缝可能暂时失去接地信号，不要提前结束滑跑。
        boolean lifting = rolling && !grounded && speed >= rotationSpeed * 0.9 && velocity.y > 0.08;
        if (grounded || rolling && !lifting && origin.y < wingLaunchPoint.y + 1.25) {
            wingClimbing = false;
            if (plan == null) {
                rolling = false;
                wingReachedOnDeparture = false;
                brakeWing(vehicle);
                return;
            }
            if (vehicle.isInFluidType() || vehicle.getMainEngineDamaged() || vehicle.getSubEngineDamaged()) {
                abortWingTakeoff(vehicle, pilot, now, "wing_not_ready");
                return;
            }
            if (now < runwayRetryAt) {
                brakeWing(vehicle);
                return;
            }
            if (!rolling) {
                if (speed > 0.12) {
                    brakeWing(vehicle);
                    return;
                }
                wingRunwayWidth = WingRunway.halfWidth(vehicle);
                wingLaunchPoint = new Vec3(origin.x, localSurface, origin.z);
                wingLaunchTrack = Double.isFinite(localSurface)
                        ? WingRunway.departureTrack(vehicle, wingLaunchPoint, nose, wingRunwayWidth) : null;
                if (wingLaunchTrack == null) {
                    abortWingTakeoff(vehicle, pilot, now, "wing_runway_blocked");
                    return;
                }
                wingRollStarted = now;
                nextRunwayCheck = now + 5;
                rolling = true;
                wingReachedOnDeparture = nearbyMove;
            }
            double rolled = origin.subtract(wingLaunchPoint).dot(wingLaunchTrack);
            boolean rotate = speed >= rotationSpeed;
            if (rolled >= (rotate ? WingRunway.DEPARTURE_LENGTH - 5 : WingRunway.DEPARTURE_DECISION)
                    || now - wingRollStarted >= 100) {
                abortWingTakeoff(vehicle, pilot, now, "wing_too_slow");
                return;
            }
            if (now >= nextRunwayCheck) {
                nextRunwayCheck = now + 5;
                int first = Math.max(1, Mth.floor(rolled));
                if (first > WingRunway.DEPARTURE_LENGTH ||
                        !WingRunway.clearStrip(vehicle, wingLaunchPoint, wingLaunchTrack, first,
                                WingRunway.DEPARTURE_LENGTH, wingRunwayWidth, true)) {
                    abortWingTakeoff(vehicle, pilot, now, "wing_runway_blocked");
                    return;
                }
            }
            vehicle.setGearUp(false);
            float yaw = advanceYaw(vehicle, bearing(wingLaunchTrack), 4);
            setAttitude(vehicle, yaw, approach(vehicle.getXRot(), rotate ? -13 : 0, 3), 0);
            if (Math.abs(Mth.wrapDegrees(yaw - bearing(wingLaunchTrack))) > 3) {
                // 先对正附近的跑道，再松刹车给油，避免带着侧滑冲出跑道。
                brakeWing(vehicle);
                return;
            }
            wingTakeoffNotice(pilot, "wing_rolling", ChatFormatting.GREEN);
            if (rotate) {
                vehicle.setMouseMoveSpeedY(-6);
                wingVerticalSpeed = 0.26;
            }
            vehicle.setSprintInputDown(true);
            throttle(vehicle, Mth.clamp(2.45F / Math.max(0.2F, engine.getSpeedRate()), 1.8F, 2.95F));
            return;
        }
        if (rolling) wingClimbing = true;
        rolling = false;
        if (wingClimbing && Double.isFinite(localSurface) && origin.y - localSurface >= 17) wingClimbing = false;
        if (wingClimbing && wingLaunchTrack != null) {
            Vec3 climb = origin.add(wingLaunchTrack.scale(45)).add(0, 19, 0);
            cruiseWing(vehicle, engine, new FlightPlan(climb, wingLaunchTrack, 1.38, null), climb, WING_CLEARANCE);
            return;
        }
        cruiseWing(vehicle, engine, plan, point, WING_CLEARANCE);
    }

    private void abortWingTakeoff(VehicleEntity vehicle, VehicleDriver pilot, long now, String reason) {
        rolling = false;
        wingReachedOnDeparture = false;
        runwayRetryAt = now + 40;
        brakeWing(vehicle);
        wingTakeoffNotice(pilot, reason, ChatFormatting.YELLOW);
    }

    private void wingTakeoffNotice(VehicleDriver pilot, String key, ChatFormatting color) {
        if (key.equals(wingTakeoffNotice)) return;
        wingTakeoffNotice = key;
        Player owner = pilot.getOwner();
        if (owner != null) VehicleDriver.message(owner, key, color);
    }

    private void cruiseWing(VehicleEntity vehicle, EngineInfo.Aircraft engine, FlightPlan plan, Vec3 point, double clearance) {
        Vec3 origin = vehicle.position();
        Vec3 velocity = vehicle.getDeltaMovement();
        Vec3 nose = heading(vehicle.getYRot());
        double speed = velocity.horizontalDistance();
        double localSurface = surface(vehicle, origin);
        if (!Double.isFinite(localSurface)) {
            // 刚跨到未加载区时维持空速与爬升，不把高度未知当成可下降。
            throttle(vehicle, 1.45F);
            if (speed >= 0.52) wingVerticalSpeed = 0.27;
            steerWing(vehicle, velocity, nose, -12, 1.2F, 12);
            return;
        }
        Vec3 track = plan == null ? orbitTrack(vehicle, point, Math.max(42, speed * 35))
                : plan.track != null ? plan.track : horizontal(point.subtract(origin)).normalize();
        if (track.lengthSqr() < 0.01) track = nose;
        double altitude = origin.y - localSurface;
        Vec3 drift = horizontal(velocity).normalize();
        if (drift.lengthSqr() < 0.01) drift = nose;
        double lookAhead = Mth.clamp(speed * 34, 24, 55);
        double forwardSurface = groundAhead(vehicle, origin, drift, lookAhead, localSurface);
        double intendedSurface = groundAhead(vehicle, origin, track, lookAhead * 0.7, localSurface);
        if (Double.isNaN(forwardSurface) || Double.isNaN(intendedSurface)) {
            Vec3 left = drift.yRot(0.9F);
            Vec3 right = drift.yRot(-0.9F);
            track = Double.isNaN(groundAhead(vehicle, origin, left, lookAhead * 0.75, localSurface)) ? right : left;
        }
        double highest = Math.max(localSurface, Math.max(Double.isNaN(forwardSurface) ? localSurface : forwardSurface,
                Double.isNaN(intendedSurface) ? localSurface : intendedSurface));
        double height = clampAltitude(vehicle, Math.max(highest + clearance, point.y));
        if (!Double.isFinite(forwardSurface) || !Double.isFinite(intendedSurface)) {
            height = clampAltitude(vehicle, Math.max(height, origin.y + 3));
        }
        boolean climbingOut = altitude < 10 || wingClimbing;
        boolean nearStall = speed < 0.62;
        float pitch = (float) Mth.clamp((origin.y - height) * 0.75 + velocity.y * 22, -23, 12);
        if (climbingOut || nearStall) pitch = Math.min(-11, pitch);
        if (speed >= 0.52) wingVerticalSpeed = Mth.clamp((height - origin.y) * 0.055, -0.38, 0.36);
        Vec3 aim = plan == null ? null : plan.aim;
        double terrainMargin = origin.y - highest;
        if (aim != null && !climbingOut && velocity.y < -0.12 && terrainMargin < 17) wingPullUp = true;
        if (aim != null && !wingPullUp && !climbingOut && terrainMargin > 17 && !nearStall
                && Double.isFinite(forwardSurface) && Double.isFinite(intendedSurface)) {
            wingAimWeapon = forwardWeapon(vehicle, aim);
            if (wingAimWeapon != null) {
                Vec3 muzzle = vehicle.getShootPos(wingAimWeapon, 1.0F);
                Vec3 bore = vehicle.getShootVec(wingAimWeapon, 1.0F);
                Vec3 toward = aim.subtract(muzzle);
                float boreYaw = Mth.wrapDegrees(bearing(toward) - bearing(bore));
                float wantedPitch = vehicle.getXRot() + diveAngle(muzzle, aim) - diveAngle(Vec3.ZERO, bore);
                if (Math.abs(boreYaw) < 34 && wantedPitch < 31 && wantedPitch > -20) {
                    track = heading(vehicle.getYRot() + boreYaw);
                    pitch = Mth.clamp(wantedPitch, -16, 29);
                    // 可以压低机头，但只在离地够高时顺势下降；接近最低高度就拉平。
                    double dive = -Math.sin(Math.toRadians(Math.max(0, pitch))) * 0.48;
                    wingVerticalSpeed = Math.max(dive, Mth.clamp((18 - terrainMargin) * 0.055, -0.28, 0.28));
                    attackAligned = true;
                }
            }
        }
        vehicle.setGearUp(altitude > 9 && !wingClimbing);
        steerWing(vehicle, velocity, track, pitch, climbingOut ? 1.1F : 2.3F, attackAligned ? 10 : 24);
        double desiredSpeed = plan != null && Double.isFinite(plan.speed) ? plan.speed : 1.5;
        float power = cruisePower(engine, desiredSpeed, speed);
        throttle(vehicle, climbingOut || nearStall ? Math.max(1.25F, power) : power);
    }

    private static float cruisePower(EngineInfo.Aircraft engine, double desiredSpeed, double speed) {
        double rate = Math.max(0.25, engine.getSpeedRate());
        return (float) Mth.clamp((0.79 * desiredSpeed + (desiredSpeed - speed) * 0.75) / rate, 0.10, 1.75);
    }

    private static void steerWing(VehicleEntity vehicle, Vec3 velocity, Vec3 track, float pitch, float turnRate, float maxBank) {
        double speed = velocity.horizontalDistance();
        Vec3 nose = heading(vehicle.getYRot());
        Vec3 drift = horizontal(velocity).normalize();
        float yaw = advanceYaw(vehicle, track.lengthSqr() < 0.01 ? vehicle.getYRot() : bearing(track), turnRate);
        float bank = Mth.clamp(-Mth.wrapDegrees(yaw - vehicle.getYRot()) * 9, -maxBank, maxBank);
        float pitchStep = approach(vehicle.getXRot(), pitch, 1.8F);
        setAttitude(vehicle, yaw, pitchStep, approach(vehicle.getRoll(), bank, 1.7F));
        vehicle.setMouseMoveSpeedY(Mth.clamp((pitch - pitchStep) * 1.2F, -12, 12));
        // 在转弯时给原本的前进惯性少量引导；不改升降速度，也不凭空生成速度。
        if (speed > 0.3 && drift.dot(nose) > 0.35) {
            Vec3 aligned = horizontal(velocity).lerp(heading(yaw).scale(speed), 0.055);
            vehicle.setDeltaMovement(aligned.x, velocity.y, aligned.z);
        }
    }

    public Entity attackTarget() { return attackTarget; }

    public boolean isLanding() { return landingInProgress; }

    public void fire(VehicleEntity vehicle, VehicleDriver pilot) {
        if (!attackAligned || !pilot.canAcceptFlightOrders() || !pilot.canFightFromVehicle()) return;
        Entity target = attackTarget;
        if (target == null || !target.isAlive() || target.level() != vehicle.level()
                || target instanceof LivingEntity living && !pilot.canFireAtTarget(living)
                || target instanceof VehicleEntity hull && !pilot.canShootAircraftHull(hull)) return;
        if (isFixedWing(vehicle)) {
            fireWing(vehicle, pilot, target);
            return;
        }
        Vec3 aim = DriverVehicleControl.aimPoint(target);
        int seats = 1;
        for (int seatIndex = 0; seatIndex < seats; seatIndex++) {
            if (seatIndex > 0 && vehicle.getNthEntity(seatIndex) != null) continue;
            if (!MountedHands.hasSeatWeapon(vehicle, seatIndex)) continue;
            var seat = vehicle.getSeat(seatIndex);
            for (String name : seat.weapons()) {
                if (name == null) continue;
                var gun = vehicle.getGunData(name);
                if (gun == null || !gun.canShoot(vehicle.getAmmoSupplier())) continue;
                Vec3 muzzle = vehicle.getShootPos(name, 1.0F);
                Vec3 direction = aim.subtract(muzzle);
                if (direction.lengthSqr() < 1.0E-4D || vehicle.getShootVec(name, 1.0F).dot(direction) <= 0) continue;
                if (isHelicopter(vehicle) && !DriverVehicleControl.clearShot(pilot, muzzle, aim,
                        target instanceof VehicleEntity hull ? hull : null)) continue;
                SuperbWarfareCompat.fire(vehicle, pilot, name, target.getUUID(), aim);
                return;
            }
        }
    }

    private static String forwardWeapon(VehicleEntity vehicle, Vec3 aim) {
        String fallback = null;
        Vec3 nose = vehicle.getViewVector(1.0F);
        for (int index = 0; index < vehicle.getMaxPassengers(); index++) {
            if (index > 0 && vehicle.getNthEntity(index) != null || !MountedHands.hasSeatWeapon(vehicle, index)) continue;
            for (String name : vehicle.getSeat(index).weapons()) {
                if (name == null) continue;
                var gun = vehicle.getGunData(name);
                if (gun == null || vehicle.getShootVec(name, 1.0F).normalize().dot(nose) < 0.86
                        || aim.distanceToSqr(vehicle.getShootPos(name, 1.0F)) > 84 * 84) continue;
                DriverVehicleControl.beginReload(vehicle, name, gun);
                if (gun.canShoot(vehicle.getAmmoSupplier())) return name;
                if (fallback == null) fallback = name;
            }
        }
        return fallback;
    }

    private void fireWing(VehicleEntity vehicle, VehicleDriver pilot, Entity target) {
        String name = wingAimWeapon;
        if (name == null || landingInProgress || vehicle.onGround()) return;
        VehicleEntity hull = target instanceof VehicleEntity other ? other
                : target.getVehicle() instanceof VehicleEntity mount ? mount : null;
        if (hull != null && !pilot.canShootAircraftHull(hull)) return;
        long now = vehicle.level().getGameTime();
        var gun = vehicle.getGunData(name);
        if (gun == null || now < nextWingShot.getOrDefault(name, Long.MIN_VALUE)
                || !gun.canShoot(vehicle.getAmmoSupplier())) return;
        Vec3 muzzle = vehicle.getShootPos(name, 1.0F);
        Vec3 aim = wingTargetPoint(target);
        Vec3 toward = aim.subtract(muzzle);
        Vec3 bore = vehicle.getShootVec(name, 1.0F).normalize();
        double range = toward.length();
        if (range < 8 || range > 84 || bore.dot(toward.scale(1 / range)) < Math.cos(Math.toRadians(4))) return;
        if (!DriverVehicleControl.clearShot(pilot, muzzle, aim, hull)
                || !DriverVehicleControl.clearShot(pilot, muzzle, muzzle.add(bore.scale(range)), hull)) return;
        int rpm = Math.max(1, vehicle.vehicleWeaponRpm(name));
        nextWingShot.put(name, now + SuperbWarfareCompat.shotDelay(gun) + Math.max(1, (1200 + rpm - 1) / rpm));
        SuperbWarfareCompat.fire(vehicle, pilot, name, hull == null ? target.getUUID() : hull.getUUID(), aim);
    }

    private static void throttle(VehicleEntity vehicle, float power) {
        vehicle.setForwardInputDown(!vehicle.getEngineStart());
        vehicle.setPower(approach(vehicle.getPower(), power, 0.055F));
    }

    private static double groundAhead(VehicleEntity vehicle, Vec3 origin, Vec3 direction, double distance, double ground) {
        for (double i = Math.min(4, distance); i > 0 && i <= distance; i += 4) {
            double y = surface(vehicle, origin.add(direction.scale(i)));
            if (Double.isNaN(y)) return y;
            ground = Math.max(ground, y);
        }
        return ground;
    }

    static double surface(VehicleEntity vehicle, Vec3 point) {
        BlockPos p = BlockPos.containing(point);
        if (!vehicle.level().getWorldBorder().isWithinBounds(p)) return Double.NaN;
        // 有加载请求不代表地形已生成，不能在服务器主线程上等整块地形生成。
        var chunk = vehicle.level().getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
        return chunk == null ? Double.NaN : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX() & 15, p.getZ() & 15) + 1;
    }

    private static double clampAltitude(VehicleEntity vehicle, double height) {
        return Math.min(height, vehicle.level().getMaxBuildHeight() - 6);
    }

    private static Vec3 horizontal(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    private static Vec3 sideOf(Vec3 forward) { return new Vec3(-forward.z, 0, forward.x); }
    private static double horizontalDistance(Vec3 a, Vec3 b) { return a.subtract(b).horizontalDistance(); }
    private static float diveAngle(Vec3 origin, Vec3 aim) {
        Vec3 delta = aim.subtract(origin);
        return (float) -Math.toDegrees(Math.atan2(delta.y, Math.max(1.0, delta.horizontalDistance())));
    }
    private static Vec3 heading(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0, Math.cos(radians));
    }
    private static float bearing(Vec3 direction) { return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)); }
    private static float advanceYaw(VehicleEntity vehicle, float desired, float rate) {
        return vehicle.getYRot() + Mth.clamp(Mth.wrapDegrees(desired - vehicle.getYRot()), -rate, rate);
    }
    private static float approach(float current, float desired, float rate) {
        return current + Mth.clamp(desired - current, -rate, rate);
    }
    private static void setAttitude(VehicleEntity vehicle, float yaw, float pitch, float roll) {
        vehicle.setYRot(yaw);
        vehicle.setXRot(pitch);
        vehicle.setZRot(roll);
    }
}

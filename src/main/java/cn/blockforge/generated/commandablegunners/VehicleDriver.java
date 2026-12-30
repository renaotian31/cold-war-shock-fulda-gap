package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.mixin.GroundPatrolGoalAccess;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.action.Action;
import ydmsama.hundred_years_war.main.entity.action.UnloadAction;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.entities.BaseTaczCombatEntity;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;
import ydmsama.hundred_years_war.main.entity.entities.tags.LightUnit;
import ydmsama.hundred_years_war.main.entity.entities.tags.RangedUnit;
import ydmsama.hundred_years_war.main.entity.goals.CommandedGoal;
import ydmsama.hundred_years_war.main.entity.goals.FollowEntityGoal;
import ydmsama.hundred_years_war.main.entity.goals.FormMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.goals.PrioritizedGoal;
import ydmsama.hundred_years_war.main.entity.goals.TargetAttackGoal;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;
import ydmsama.hundred_years_war.main.entity.utils.AttackStrategy;
import ydmsama.hundred_years_war.main.entity.utils.CombatSurfaceTarget;
import ydmsama.hundred_years_war.main.entity.utils.ManualOrderAdmission;
import ydmsama.hundred_years_war.main.entity.navigation.BaseCombatNavigation;
import ydmsama.hundred_years_war.main.utils.CombatTargetingHelper;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class VehicleDriver extends BaseTaczCombatEntity implements LightUnit, RangedUnit, GroundVehicleOperator {
    private static final EntityDataAccessor<Byte> POSTURE = SynchedEntityData.defineId(VehicleDriver.class, EntityDataSerializers.BYTE);
    final UnitStance stance = new UnitStance(POSTURE);

    @Override protected void m_8097_() {
        super.m_8097_();
        getEntityData().define(POSTURE, UnitStance.STAND);
    }

    static final double BOARDING_RANGE = 10.0;
    private static final int AUTO_BOARD_INTERVAL = 20;
    private static final int AUTO_BOARD_COOLDOWN = 200;
    private static final double AUTO_BOARD_SEARCH_RANGE = 32.0D;
    private static final float WEAPON_RANGE = 64.0F;
    private static final double ROTOR_SEARCH_RANGE = 80.0;
    private static final double ROTOR_TRACK_RANGE = 128.0;
    private static final String M9A4 = "tacz:m9a4";
    private Entity rotorAutoTarget;
    private long nextRotorSearch;
    private VehicleEntity turretOrderVehicle;
    private GroundAttack retainedTurretOrder;

    record GroundAttack(Entity target, boolean allowEmpty) {}
    private final DriverMoveControl driverControl;
    private VehicleEntity boardingVehicle;
    final RotorBoarding rotorBoarding = new RotorBoarding();
    private UUID landingForDismount;
    private UUID unloadCommander;
    private boolean exitAfterLanding;
    private boolean unloadInfantry;
    private final Set<UUID> requestedRotorExits = new HashSet<>();
    private long rotorDismountDeadline;
    private int settledLandingTicks;
    private UUID climbingAfterUnload;
    private double climbTargetY;
    private long autoBoardBlockedUntil;
    private long nextPistolShot;
    private ArmorStand pistolAim;

    public VehicleDriver(EntityType<? extends VehicleDriver> type, Level level) {
        super(type, level);
        driverControl = new DriverMoveControl(this);
        moveControl = driverControl;
    }

    @Override public void move(net.minecraft.world.entity.MoverType type, Vec3 delta) {
        super.move(type, BuildingTraffic.guard(this, type, delta));
    }

    @Override protected void jumpFromGround() {
        if (!BuildingTraffic.preventJump(this)) super.jumpFromGround();
    }

    public static AttributeSupplier.Builder createDriverAttributes() {
        return TaczMercenaryEntity.createTaczMercenaryAttributes();
    }

    void enlist(Player player, BlockPos pos) {
        SquadRecruitment.enlist(this, player, pos);
        // 招募令完成装备初始化后，再戴上对应兵种的头盔，避免被装备等级清空。
        m_8061_(EquipmentSlot.HEAD, new ItemStack(defaultHelmet()));
    }

    @Override public UUID getOwnerUUID() { return super.m_21805_(); }
    @Override public Item getScrollType() {
        var pilot = GeneratedMod.Pilot.of(getType());
        if (pilot != null) return pilot.order.get();
        return getType() == GeneratedMod.SOVIET_DRIVER.get() ? GeneratedMod.SOVIET_DRIVER_ORDER.get()
                : GeneratedMod.DRIVER_ORDER.get();
    }
    @Override protected String getEquipmentJsonPath() { return null; }
    @Override protected boolean allowEquipmentReplacement() { return false; }
    @Override protected void m_8099_() {
        super.m_8099_();
        goalSelector.addGoal(1, new CombatRepositionGoal(this, 5.0D, false));
    }

    @Override protected void setDefaultEquipment() {
        m_8061_(EquipmentSlot.MAINHAND, createFallbackTaczMainhand());
        m_8061_(EquipmentSlot.HEAD, new ItemStack(defaultHelmet()));
        if (getType() == GeneratedMod.SOVIET_DRIVER.get()) {
            m_8061_(EquipmentSlot.CHEST, new ItemStack(GeneratedMod.SOVIET_HARNESS.get()));
        }
    }

    @Override public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        if (landingForDismount != null) {
            tag.putUUID("LandingForDismount", landingForDismount);
            if (unloadCommander != null) tag.putUUID("RotorUnloadCommander", unloadCommander);
            tag.putBoolean("RotorExitAfterLanding", exitAfterLanding);
            tag.putBoolean("RotorUnloadInfantry", unloadInfantry);
            var exits = new ListTag();
            for (UUID uuid : requestedRotorExits) exits.add(NbtUtils.createUUID(uuid));
            tag.put("RotorPassengerExits", exits);
        }
        if (climbingAfterUnload != null) {
            tag.putUUID("RotorClimbingAfterUnload", climbingAfterUnload);
            tag.putDouble("RotorClimbTargetY", climbTargetY);
        }
    }

    @Override public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        landingForDismount = tag.hasUUID("LandingForDismount") ? tag.getUUID("LandingForDismount") : null;
        unloadCommander = tag.hasUUID("RotorUnloadCommander") ? tag.getUUID("RotorUnloadCommander") : null;
        exitAfterLanding = !tag.contains("RotorExitAfterLanding") || tag.getBoolean("RotorExitAfterLanding");
        unloadInfantry = tag.contains("RotorUnloadInfantry") ? tag.getBoolean("RotorUnloadInfantry") : !exitAfterLanding;
        requestedRotorExits.clear();
        for (Tag exit : tag.getList("RotorPassengerExits", Tag.TAG_INT_ARRAY)) {
            if (exit instanceof net.minecraft.nbt.IntArrayTag uuid && uuid.getAsIntArray().length == 4)
                requestedRotorExits.add(NbtUtils.loadUUID(exit));
        }
        rotorDismountDeadline = 0;
        settledLandingTicks = 0;
        climbingAfterUnload = tag.hasUUID("RotorClimbingAfterUnload") ? tag.getUUID("RotorClimbingAfterUnload") : null;
        climbTargetY = tag.getDouble("RotorClimbTargetY");
        // 给旧存档里胸甲槽空着的苏军驾驶员补发，不替换玩家已经配好的装备。
        if (!level().isClientSide && getType() == GeneratedMod.SOVIET_DRIVER.get()
                && getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                && getIntrinsicEquipment(EquipmentSlot.CHEST).isEmpty()
                && getSuspendedExternalEquipment(EquipmentSlot.CHEST).isEmpty()) {
            setIntrinsicEquipment(EquipmentSlot.CHEST, new ItemStack(GeneratedMod.SOVIET_HARNESS.get()));
            m_8061_(EquipmentSlot.CHEST, getIntrinsicEquipment(EquipmentSlot.CHEST));
        }
    }

    private Item defaultHelmet() {
        var pilot = GeneratedMod.Pilot.of(getType());
        if (pilot != null) return pilot.helmet.get();
        return getType() == GeneratedMod.SOVIET_DRIVER.get() ? GeneratedMod.SOVIET_DRIVER_HELMET.get()
                : GeneratedMod.NATO_DRIVER_HELMET.get();
    }

    private PilotAircraftControl.Kind aircraftSpecialty() {
        var pilot = GeneratedMod.Pilot.of(getType());
        return pilot == null ? null : pilot.aircraft;
    }

    public boolean canPilot(VehicleEntity vehicle) {
        var specialty = aircraftSpecialty();
        return specialty != null && specialty == PilotAircraftControl.Kind.of(vehicle);
    }

    private boolean mayDrive(VehicleEntity vehicle) {
        if (canPilot(vehicle)) return true;
        return aircraftSpecialty() != null ? GroundVehicleOperator.isUnarmoredGroundVehicle(vehicle)
                : GroundVehicleOperator.isDriverGroundVehicle(vehicle);
    }

    @Override protected ItemStack createFallbackTaczMainhand() {
        return level().isClientSide || UnitDisarm.lostMainhand(this) ? ItemStack.EMPTY
                : TaczIntegration.createGunItemStack(M9A4, 17, true);
    }

    @Override protected ItemStack getIntrinsicEquipment(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND && UnitDisarm.lostMainhand(this)
                ? ItemStack.EMPTY : super.getIntrinsicEquipment(slot);
    }

    ItemStack stripIssuedDrop(ItemStack stack) { return clearIntrinsicMarker(stack); }

    @Override public float getAttackReach() { return drivenVehicle() == null ? super.getAttackReach() : WEAPON_RANGE; }

    @Override public boolean canFireAtTarget(LivingEntity target) {
        if (!SquadCombat.eligible(this, target) || !super.canFireAtTarget(target)) return false;
        if (MarchFire.firingInPlace(this) && (!hasLineOfSight(target)
                || SquadCombat.protectedLivingInLine(this, getEyePosition(), target.getEyePosition()))) return false;
        return isPassenger() || !SquadCombat.obstructsShot(this, target, getEyePosition());
    }

    @Override public boolean tryStartExternalCompatAttack(LivingEntity target) {
        if (hullOrder() != null || isPassenger() || !SquadCombat.canFight(this) || !canFireAtTarget(target)
                || !isTargetWithinAttackRange(target) || !TaczIntegration.isGunItem(getMainHandItem())) {
            setAttackCoolDown(10);
            return true;
        }
        return super.tryStartExternalCompatAttack(target);
    }

    @Override public void performRangedAttack(LivingEntity target, float distanceFactor) {
        tryStartExternalCompatAttack(target);
    }

    void firePistolAtHull(VehicleEntity hull) {
        if (isPassenger()) return;
        Vec3 aim = DriverVehicleControl.aimPoint(hull);
        getLookControl().setLookAt(aim.x, aim.y, aim.z, 30, 30);
        if (level().getGameTime() < nextPistolShot || distanceToSqr(hull) > 24 * 24
                 || !TaczIntegration.isGunItem(getMainHandItem())
                 || !DriverVehicleControl.clearShot(this, getEyePosition(), aim, null)) return;
        // 百年战争的手枪只接受生物的眼睛坐标；此瞄点不加入世界。
        if (pistolAim == null) pistolAim = new ArmorStand(level(), aim.x, aim.y, aim.z);
        pistolAim.setPos(aim.x, aim.y - pistolAim.getEyeHeight(), aim.z);
        lookAt(pistolAim, 30, 30);
        super.tryStartExternalCompatAttack(pistolAim);
        nextPistolShot = level().getGameTime() + Math.max(5, getAttackCoolDown());
    }

    @Override protected boolean shouldAimGun() { return !isPassenger() && (hullOrder() != null || super.shouldAimGun()); }
    @Override public boolean allowsRangedCombatMovement() {
        return drivenVehicle() == null && !MarchFire.firingInPlace(this) && super.allowsRangedCombatMovement();
    }
    @Override public boolean allowsAutomaticReturnToHome() {
        return !MarchFire.firingInPlace(this) && super.allowsAutomaticReturnToHome();
    }
    @Override public boolean shouldSuppressWanderBehavior() {
        return MarchFire.firingInPlace(this) || super.shouldSuppressWanderBehavior();
    }
    @Override public boolean doHurtTarget(Entity target) { return false; }

    @Override public boolean m_6469_(DamageSource source, float amount) {
        boolean damaged = super.m_6469_(source, amount);
        if (damaged) onVehicleAttacked(source);
        return damaged;
    }

    public void onVehicleAttacked(DamageSource source) { SquadCombat.retaliate(this, source); }

    @Override
    protected PathNavigation m_6037_(Level level) {
        return new DriverNavigation(this, level);
    }

    @Override
    public boolean isValidTarget(LivingEntity target) {
        return SquadCombat.eligible(this, target) && (drivenVehicle() != null
                ? isKnownCombatTarget(target) : super.isValidTarget(target));
    }

    @Override
    protected boolean shouldRestrictMountedCombatToAttackReach() {
        return drivenVehicle() == null && super.shouldRestrictMountedCombatToAttackReach();
    }

    boolean canFightFromVehicle() {
        return isAlive() && !isNoAi() && !isArmyRecallFrozen() && canExecuteCombatLogic()
                && getAttackStrategy() != AttackStrategy.CEASE_FIRE
                && (!shouldMoveOnly() || hullOrder() != null || vehicleAttackOrder() != null
                     || retainedTurretOrder(drivenVehicle()) != null);
    }

    VehicleAttackGoal hullOrder() {
        var current = getCurrentCommandedGoal();
        return current != null && current.goal instanceof VehicleAttackGoal order ? order : null;
    }

    boolean canTargetHull(VehicleEntity hull, boolean allowEmpty) {
        if (hull == null || hull == getVehicle() || !hull.isAlive() || hull.isWreck() || hull.level() != level()) return false;
        Entity occupant = hull.getNthEntity(0);
        if (occupant == null) return allowEmpty && hull.getPassengers().isEmpty();
        return occupant instanceof LivingEntity pilot && SquadCombat.eligible(this, pilot)
                && !SquadCombat.protectedVehicle(this, hull)
                && !CombatTargetingHelper.isCombatTargetingDisabled(this, pilot)
                && !CombatTargetingHelper.isBlacklistedTarget(this, pilot)
                && (ServerRelationHelper.isEnemyRelation(this, pilot) || isKnownCombatTarget(pilot));
    }

    LivingEntity vehicleAttackOrder() {
        var current = getCurrentCommandedGoal();
        if (current != null && current.goal instanceof TargetAttackGoal attack
                && attack.getCommandMarkerEntity() instanceof LivingEntity ordered
                && SquadCombat.eligible(this, ordered)
                && !CombatTargetingHelper.isCombatTargetingDisabled(this, ordered)
                && !CombatTargetingHelper.isBlacklistedTarget(this, ordered)) return ordered;
        LivingEntity marked = getHywTarget();
        return SquadCombat.eligible(this, marked) && isCurrentForcedAttackTarget(marked) ? marked : null;
    }

    boolean canKeepTurretOrder(VehicleEntity vehicle) {
        return aircraftSpecialty() == null && vehicle != null && !PilotAircraftControl.isAircraft(vehicle)
                && DriverVehicleControl.hasTurningWeapon(vehicle, this);
    }

    private boolean validGroundAttack(GroundAttack attack) {
        if (attack == null) return false;
        if (attack.target() instanceof VehicleEntity hull) return canTargetHull(hull, attack.allowEmpty());
        return attack.target() instanceof LivingEntity living && SquadCombat.eligible(this, living)
                && !CombatTargetingHelper.isCombatTargetingDisabled(this, living)
                && !CombatTargetingHelper.isBlacklistedTarget(this, living)
                && (!(living.getVehicle() instanceof VehicleEntity hull) || canTargetHull(hull, false));
    }

    GroundAttack retainedTurretOrder(VehicleEntity vehicle) {
        if (retainedTurretOrder == null) return null;
        if (turretOrderVehicle != vehicle || !validGroundAttack(retainedTurretOrder)) {
            clearRetainedTurretOrder();
            return null;
        }
        var current = getCurrentCommandedGoal();
        return (current == null || GroundVehicleOperator.isGroundMoveOrder(current.goal)) && canKeepTurretOrder(vehicle)
                ? retainedTurretOrder : null;
    }

    // 只有地面移动能接管车身而不取消点名攻击；停止、跟随等命令仍走原来的清理流程。
    public void replaceCommandsForGroundMove() {
        VehicleEntity vehicle = drivenVehicle();
        GroundAttack keep = null;
        if (canKeepTurretOrder(vehicle) && canFightFromVehicle()) {
            VehicleAttackGoal hull = hullOrder();
            LivingEntity ordered = vehicleAttackOrder();
            if (hull != null) keep = new GroundAttack(hull.hull, hull.allowsEmpty());
            else if (ordered != null) keep = new GroundAttack(ordered, false);
            else keep = retainedTurretOrder(vehicle);
            if (!validGroundAttack(keep)) keep = null;
        }
        clearCommandedGoals();
        if (keep != null) {
            retainedTurretOrder = keep;
            turretOrderVehicle = vehicle;
        }
    }

    private void clearRetainedTurretOrder() {
        retainedTurretOrder = null;
        turretOrderVehicle = null;
    }

    @Override public void checkAndUpdateTarget() {
        MarchFire.update(this);
        super.checkAndUpdateTarget();
    }

    @Override public boolean shouldMoveOnly() {
        return !MarchFire.active(this) && super.shouldMoveOnly();
    }

    @Override public void clearGoalQueue() {
        MarchFire.clear(this);
        clearRetainedTurretOrder();
        super.clearGoalQueue();
    }

    @Override public void executeNextGoal() {
        super.executeNextGoal();
        MarchFire.afterNextGoal(this);
        var current = getCurrentCommandedGoal();
        if (current == null) return;
        if (!GroundVehicleOperator.isGroundMoveOrder(current.goal)) {
            clearRetainedTurretOrder();
        } else if (usesFlightNavigation(drivenVehicle(), current.goal) && commandedFlightPoint() != null) {
            // 保留百年战争的命令队列和地图标记，但不让步兵寻路提前判定飞机已到达。
            goalSelector.removeGoal(current.goal);
        }
    }

    @Override public void setAttackStrategy(AttackStrategy strategy) {
        if (strategy == AttackStrategy.CEASE_FIRE) clearRetainedTurretOrder();
        super.setAttackStrategy(strategy);
    }

    public LivingEntity vehicleCombatTarget() {
        if (!canFightFromVehicle()) return null;
        LivingEntity ordered = vehicleAttackOrder();
        LivingEntity target = ordered != null ? ordered : SquadCombat.currentTarget(this);
        return target != null && distanceToSqr(target) <= WEAPON_RANGE * WEAPON_RANGE ? target : null;
    }

    public VehicleEntity drivenVehicle() {
        VehicleEntity vehicle = GroundVehicleOperator.occupiedDriverSeat(this);
        return vehicle != null && mayDrive(vehicle) ? vehicle : null;
    }

    @Override public boolean isPassengerOnUncontrolledVehicle() {
        return drivenVehicle() == null && super.isPassengerOnUncontrolledVehicle();
    }

    @Override public Entity getCollisionSizeTarget() {
        VehicleEntity vehicle = drivenVehicle();
        return vehicle != null ? vehicle : super.getCollisionSizeTarget();
    }

    @Override
    public void m_8119_() {
        super.m_8119_();
        stance.afterMovement(this);
        if (level().isClientSide || !isAlive()) return;
        takeVacantRotorControls();
        if (landingForDismount != null && tickAircraftDismount()) return;
        if (climbingAfterUnload != null) {
            VehicleEntity aircraft = drivenVehicle();
            if (aircraft == null || !climbingAfterUnload.equals(aircraft.getUUID())) climbingAfterUnload = null;
        }
        VehicleAttackGoal order = hullOrder();
        if (order != null) {
            if (!order.valid()) {
                goalSelector.removeGoal(order);
                order.executeNext();
            }
            return;
        }
        if (isPassenger() || isNoAi() || isShiftKeyDown() || isArmyRecallFrozen()
                || tickCount % AUTO_BOARD_INTERVAL != 0 || level().getGameTime() < autoBoardBlockedUntil
                || commandHold() || getFollowVehicleTarget() != null || getCurrentCommandedGoal() != null) return;
        Player owner = getOwner();
        if (owner == null || owner.isSpectator() || owner.level() != level()) return;
        seekVehicle(owner.getUUID(), AUTO_BOARD_SEARCH_RANGE);
    }

    private VehicleEntity seekVehicle(UUID allowedLastDriver, double range) {
        var candidates = level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(range),
                v -> distanceToSqr(v) <= range * range && canBoard(allowedLastDriver, v));
        candidates.sort(Comparator.<VehicleEntity>comparingInt(v -> !canPilot(v) ? 2 : v.getNthEntity(0) == null ? 0 : 1)
                .thenComparingDouble(this::distanceToSqr));
        for (VehicleEntity vehicle : candidates) {
            if (distanceToSqr(vehicle) <= BOARDING_RANGE * BOARDING_RANGE) {
                if (mountVehicle(vehicle)) return vehicle;
            } else {
                Path path = getNavigation().createPath(vehicle.blockPosition(), 2);
                if (path != null && path.canReach() && getNavigation().moveTo(path, 1.0D)) return vehicle;
            }
        }
        return null;
    }

    @Override public boolean hasEntityControlUiMountAction() { return !isPassenger(); }

    @Override
    public boolean handleEntityControlUiMount(Player player) {
        if (!hasEntityControlUiMountAction() || !isAlive() || !ServerRelationHelper.hasControlOver(player, this)
                || player.isSpectator() || player.level() != level() || level().isClientSide) return false;
        if (seekVehicle(player.getUUID(), BOARDING_RANGE) != null) {
            message(player, "boarded", ChatFormatting.GREEN);
            return true;
        }
        if (RotorBoarding.orderNearby(player, this)) {
            message(player, "rotor_pickup", ChatFormatting.GREEN);
            return true;
        }
        message(player, "no_vehicle", ChatFormatting.RED);
        return false;
    }

    @Override
    protected boolean m_7341_(Entity vehicle) {
        // 只放行通过上车检查的卓越前线载具，避免其他骑乘入口绕过机型限制。
        if (vehicle instanceof VehicleEntity aircraft) {
            return !isShiftKeyDown() && (aircraft == boardingVehicle
                    || getFollowVehicleTarget() == aircraft && rotorPilot(aircraft) != null
                    && RotorBoarding.mayBoard(aircraft, this));
        }
        return super.m_7341_(vehicle);
    }

    private boolean mountVehicle(VehicleEntity vehicle) {
        return mountCrewSeat(vehicle, -1);
    }

    /** -1 表示普通登车；定向配员允许副驾和炮手使用指定的非驾驶座。 */
    boolean mountCrewSeat(VehicleEntity vehicle, int requested) {
        if (requested >= 0 && (!mayDrive(vehicle) || requested >= vehicle.getMaxPassengers()
                || vehicle.getNthEntity(requested) != null)) return false;
        boardingVehicle = vehicle;
        try {
            if (!m_7998_(vehicle, false)) return false;
        } finally {
            boardingVehicle = null;
        }
        int seat = vehicle.getSeatIndex(this);
        boolean rotor = canPilot(vehicle) && PilotAircraftControl.isHelicopter(vehicle);
        int target = requested >= 0 ? requested : seat > 0 && vehicle.getNthEntity(0) == null ? 0 : seat;
        if (seat != target && vehicle.changeSeat(this, target)) seat = target;
        if (seat < 0 || requested >= 0 && vehicle.getNthEntity(requested) != this
                || requested <= 0 && !rotor && drivenVehicle() != vehicle) {
            m_8127_();
            return false;
        }
        if (seat == 0) DriverVehicleSupply.refill(vehicle);
        clearCommandedGoals();
        stopActiveMovementIntent();
        return true;
    }

    private boolean canBoard(UUID allowedLastDriver, VehicleEntity vehicle) {
        if (canPilot(vehicle)) {
            if (vehicle.getMainEngineDamaged() || vehicle.getSubEngineDamaged()) return false;
            if (!PilotAircraftControl.isHelicopter(vehicle)) {
                return (vehicle.onGround() || PilotAircraftControl.isParked(vehicle))
                        && GroundVehicleOperator.hasAvailableDriverSeat(allowedLastDriver, vehicle);
            }
            if (!PilotAircraftControl.isSettledOnLand(vehicle) || !mayBoardRotor(allowedLastDriver, vehicle)) return false;
            if (vehicle.getNthEntity(0) instanceof VehicleDriver pilot && pilot.isUnloadingRotorPassengers(vehicle)) return false;
            for (int seat = 0; seat < vehicle.getMaxPassengers(); seat++) {
                if (vehicle.getNthEntity(seat) == null) return true;
            }
            return false;
        }
        return GroundVehicleOperator.canBoard(allowedLastDriver, vehicle, aircraftSpecialty() != null);
    }

    private static boolean mayBoardRotor(UUID player, VehicleEntity aircraft) {
        if (!aircraft.isAlive() || aircraft.isWreck() || SuperbWarfareCompat.locked(aircraft)
                || SuperbWarfareCompat.beingTowed(aircraft)) return false;
        Entity primary = aircraft.getNthEntity(0);
        if (primary instanceof Player driver) return player.equals(driver.getUUID());
        if (primary instanceof VehicleDriver pilot) return player.equals(pilot.getOwnerUUID());
        return GroundVehicleOperator.canAccessVehicle(player, aircraft);
    }

    private void takeVacantRotorControls() {
        if (!(getVehicle() instanceof VehicleEntity aircraft) || !canPilot(aircraft)
                || !PilotAircraftControl.isHelicopter(aircraft) || aircraft.isWreck()
                || aircraft.getSeatIndex(this) <= 0 || aircraft.getNthEntity(0) != null
                || isNoAi() || isArmyRecallFrozen()) return;
        // 副座可留在原位；只有主驾确实空出时，才换到卓越前线支持操纵的座位。
        aircraft.changeSeat(this, 0);
    }

    static VehicleDriver rotorPilot(VehicleEntity aircraft) {
        if (!PilotAircraftControl.isHelicopter(aircraft)) return null;
        Entity primary = aircraft.getNthEntity(0);
        if (primary instanceof VehicleDriver pilot && pilot.isAlive() && pilot.canPilot(aircraft)) return pilot;
        return null;
    }

    public boolean canUnloadRotorPassengers() {
        VehicleEntity aircraft = drivenVehicle();
        return PilotAircraftControl.isHelicopter(aircraft) && aircraft.getPassengers().stream()
                .anyMatch(rider -> rider instanceof BaseCombatEntity && rider.isAlive() && !VehicleCrew.isRotorCrew(aircraft, rider));
    }

    @Override public List<Action> getActions() {
        List<Action> actions = super.getActions();
        if (!canUnloadRotorPassengers()) return actions;
        var expanded = new ArrayList<>(actions);
        expanded.add(new UnloadAction());
        return expanded;
    }

    public boolean orderRotorUnload(ServerPlayer player, Vec3 point, boolean cancel, boolean queue) {
        VehicleEntity aircraft = drivenVehicle();
        if (!PilotAircraftControl.isHelicopter(aircraft)) return false;
        if (!player.isAlive() || player.isSpectator() || player.level() != level()
                || !ServerRelationHelper.hasControlOver(player, this)) return true;
        if (cancel) {
            getGoalQueue().removeIf(entry -> entry.goal instanceof FlightWaypoint leg && leg.directUnload
                    && entry != getCurrentCommandedGoal());
            var current = getCurrentCommandedGoal();
            if (current != null && current.goal instanceof FlightWaypoint leg && leg.directUnload)
                finishFlightLeg(current, false);
            return true;
        }
        if (!canUnloadRotorPassengers() || isNoAi() || isArmyRecallFrozen()
                || point == null || !Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)) return true;
        BlockPos target = BlockPos.containing(point);
        if (!level().getWorldBorder().isWithinBounds(target) || level().isOutsideBuildHeight(target)
                || !ManualOrderAdmission.canMove(this, CombatSurfaceTarget.ground(target))) return true;
        if (!queue) resetRotorDismount();
        new FlightWaypoint(this, target, 0, false, new PassengerStop(player, aircraft, RoutePreview.Kind.UNLOAD), true)
                .issue(player, this, queue);
        return true;
    }

    /** 空值表示不是直升机指令，仍走原来的下车逻辑。 */
    public static Boolean routeRotorDismount(Player commander, BaseCombatEntity unit) {
        if (!(unit.getVehicle() instanceof VehicleEntity aircraft) || !PilotAircraftControl.isHelicopter(aircraft)
                || aircraft.isWreck()) return null;
        if (commander == null || !commander.isAlive() || commander.isSpectator() || commander.level() != unit.level()
                || !ServerRelationHelper.hasControlOver(commander, unit)) return false;
        Entity primary = aircraft.getNthEntity(0);
        VehicleDriver pilot = rotorPilot(aircraft);
        if (pilot == null || !ServerRelationHelper.hasControlOver(commander, pilot)) {
            // 不能替其他玩家操纵飞机；若已经停稳，只让选中的非主驾单位下机。
            if (unit != primary && PilotAircraftControl.isSettledOnLand(aircraft)
                    && !SuperbWarfareCompat.beingTowed(aircraft)) return PassengerStop.dismount(unit, aircraft);
            message(commander, "rotor_no_landing_pilot", ChatFormatting.YELLOW);
            return false;
        }
        if (unit == pilot && aircraft.getPassengers().size() != 1) {
            message(commander, "rotor_other_riders", ChatFormatting.YELLOW);
            return false;
        }
        return pilot.requestAircraftDismount(aircraft, commander, unit);
    }

    @Override
    public boolean canUseLeaveVehicleAction() {
        Entity vehicle = getVehicle();
        return super.canUseLeaveVehicleAction() && (vehicle.getPassengers().size() == 1
                || vehicle instanceof VehicleEntity aircraft && (PilotAircraftControl.isHelicopter(aircraft)
                || canPilot(aircraft) && PilotAircraftControl.isFixedWing(aircraft) && aircraft.getNthEntity(0) == this));
    }

    boolean leaveLandedAircraft() {
        // 此时已到地面，不能再调用会发起降落的覆盖方法。
        return super.leaveVehicleAction();
    }

    @Override
    public boolean leaveVehicleAction() {
        if (level().isClientSide || !(getVehicle() instanceof VehicleEntity aircraft) || aircraft.isWreck())
            return super.leaveVehicleAction();
        if (PilotAircraftControl.isHelicopter(aircraft)) {
            // 玩家命令由两个下车命令入口直接转交；不能把自动下车当成玩家命令。
            return false;
        }
        if (canPilot(aircraft) && PilotAircraftControl.isFixedWing(aircraft))
            return requestAircraftDismount(aircraft, getOwner(), this);
        return super.leaveVehicleAction();
    }

    private boolean requestAircraftDismount(VehicleEntity aircraft, Player commander, BaseCombatEntity selected) {
        if (!isAlive() || isNoAi() || isArmyRecallFrozen() || drivenVehicle() != aircraft
                || !selected.isAlive() || selected.isArmyRecallFrozen() || !selected.canUseLeaveVehicleAction()) return false;
        UUID issuer = commander == null ? null : commander.getUUID();
        if (isLandingForDismount(aircraft)) {
            if (!java.util.Objects.equals(issuer, unloadCommander)) return false;
        } else {
            rotorAutoTarget = null;
            rotorBoarding.cancel(aircraft);
            resetRotorDismount();
            climbingAfterUnload = null;
            landingForDismount = aircraft.getUUID();
            unloadCommander = issuer;
        }
        if (selected == this) {
            clearCommandedGoals();
            clearFollowTargets();
            clearMoveCommandState();
            stopActiveMovementIntent();
            setForceAttackTarget(false);
            setHywTarget(null);
            setTarget(null);
            exitAfterLanding = true;
            unloadInfantry = false;
        } else {
            requestedRotorExits.add(selected.getUUID());
        }
        return true;
    }

    private boolean tickAircraftDismount() {
        VehicleEntity aircraft = drivenVehicle();
        if (!isLandingForDismount(aircraft)) {
            resetRotorDismount();
            return false;
        }
        boolean rotor = PilotAircraftControl.isHelicopter(aircraft);
        Player commander = unloadCommander != null && level() instanceof ServerLevel server
                ? server.getServer().getPlayerList().getPlayer(unloadCommander) : null;
        if (rotor) {
            long now = level().getGameTime();
            if (rotorDismountDeadline == 0) rotorDismountDeadline = now + 30 * 20;
            if (unloadCommander == null || commander == null || !commander.isAlive() || commander.isSpectator()
                    || commander.level() != level() || !ServerRelationHelper.hasControlOver(commander, this)
                    || isNoAi() || isArmyRecallFrozen()) {
                resetRotorDismount();
                return false;
            }
            if (now >= rotorDismountDeadline || SuperbWarfareCompat.beingTowed(aircraft)) {
                message(commander, "rotor_landing_failed", ChatFormatting.YELLOW);
                resetRotorDismount();
                return false;
            }
        }
        if (!PilotAircraftControl.isSettledOnLand(aircraft)) {
            settledLandingTicks = 0;
            return true;
        }
        if (++settledLandingTicks < 5) return true;
        aircraft.setPower(0);
        if (!rotor) {
            aircraft.setEngineStart(false);
            aircraft.setEngineStartOver(false);
            super.leaveVehicleAction();
            return true;
        }
        if (exitAfterLanding) {
            if (aircraft.getPassengers().size() != 1) {
                message(commander, "rotor_other_riders", ChatFormatting.YELLOW);
            } else if (!PassengerStop.dismount(this, aircraft)) return true;
            resetRotorDismount();
            return true;
        }
        boolean waiting = false;
        for (Entity rider : List.copyOf(aircraft.getPassengers())) {
            if (rider == this || !(rider instanceof BaseCombatEntity unit) || !unit.isAlive()
                    || !(requestedRotorExits.contains(unit.getUUID()) || unloadInfantry && !VehicleCrew.isRotorCrew(aircraft, unit))
                    || !ServerRelationHelper.hasControlOver(commander, unit)) continue;
            if (!PassengerStop.dismount(unit, aircraft)) waiting = true;
        }
        if (waiting) return true;
        resetRotorDismount();
        return true;
    }

    private void resetRotorDismount() {
        landingForDismount = null;
        unloadCommander = null;
        exitAfterLanding = false;
        unloadInfantry = false;
        requestedRotorExits.clear();
        rotorDismountDeadline = 0;
        settledLandingTicks = 0;
    }

    boolean isLandingForDismount(VehicleEntity aircraft) {
        return PilotAircraftControl.isAircraft(aircraft) && landingForDismount != null
                && landingForDismount.equals(aircraft.getUUID());
    }

    boolean isUnloadingRotorPassengers(VehicleEntity aircraft) {
        var current = getCurrentCommandedGoal();
        return isLandingForDismount(aircraft) || current != null && current.goal instanceof FlightWaypoint leg
                && leg.stop != null && leg.stop.unloading() && leg.stop.matches(aircraft);
    }

    void beginRotorClimb(VehicleEntity aircraft) {
        climbingAfterUnload = aircraft.getUUID();
        climbTargetY = aircraft.getY() + 12;
    }

    double rotorClimbTarget(VehicleEntity aircraft) {
        if (!aircraft.getUUID().equals(climbingAfterUnload)) return Double.NaN;
        if (aircraft.getY() < climbTargetY) return climbTargetY;
        climbingAfterUnload = null;
        return Double.NaN;
    }

    @Override
    public void m_8127_() {
        if (!level().isClientSide && getVehicle() instanceof VehicleEntity vehicle) {
            resetRotorDismount();
            climbingAfterUnload = null;
            rotorAutoTarget = null;
            clearRetainedTurretOrder();
            autoBoardBlockedUntil = level().getGameTime() + AUTO_BOARD_COOLDOWN;
            if (drivenVehicle() == vehicle) {
                var current = getCurrentCommandedGoal();
                if (current != null && usesFlightNavigation(vehicle, current.goal)
                        && GroundVehicleOperator.isGroundMoveOrder(current.goal)) {
                    // 意外下机时恢复原来的地面移动任务；正常降落下机会先清掉命令。
                    goalSelector.addGoal(current.priority, current.goal);
                }
                rotorBoarding.cancel(vehicle);
                DriverVehicleControl.release(vehicle);
                if (canPilot(vehicle)) PilotAircraftControl.release(vehicle);
                stopActiveMovementIntent();
            }
        }
        super.m_8127_();
    }

    @Override public ItemStack getPickResult() { return new ItemStack(getScrollType()); }

    static void message(Player player, String key, ChatFormatting color) {
        player.displayClientMessage(Component.translatable("message.commandable_gunners.driver." + key).withStyle(color), true);
    }

    // 车内优先读取百年战争已接受的命令，不必等步兵导航产出路径点。
    Vec3 commandedDrivePoint() {
        return GroundVehicleOperator.commandedDrivePoint(this, () -> vehicleCombatTarget() != null);
    }

    private static boolean usesFlightNavigation(VehicleEntity vehicle, Goal goal) {
        return PilotAircraftControl.isFixedWing(vehicle)
                || goal instanceof FlightWaypoint && PilotAircraftControl.isHelicopter(vehicle);
    }

    Vec3 commandedFlightPoint() {
        var current = getCurrentCommandedGoal();
        if (current == null || current.goal instanceof FollowEntityGoal || current.goal instanceof TargetAttackGoal) return null;
        if (usesFlightNavigation(drivenVehicle(), current.goal) && GroundVehicleOperator.isGroundMoveOrder(current.goal)) {
            // 对飞机，玩家点击的位置是航点；不用拐到步兵寻路修正后的落脚点。
            BlockPos requested = current.goal instanceof MoveToBlockGoal move ? move.getRequestedCommandPosition()
                    : current.goal instanceof FormMoveGoal formation ? formation.getRequestedCommandPosition() : null;
            if (requested != null) return SableEntityRotationCompat.projectCommandPositionToWorld(
                    level(), Vec3.atBottomCenterOf(requested));
        }
        return GroundVehicleOperator.commandedDrivePoint(this, () -> false);
    }

    Entity commandedFlightEntity() {
        var current = getCurrentCommandedGoal();
        Entity target;
        if (current != null && current.goal instanceof FollowEntityGoal follow) {
            target = follow.getCommandMarkerEntity();
        } else if (current == null) {
            // 百年战争只用排队目标来设置跟随对象，随后会结束那条目标；持续跟随读这里。
            target = getActiveFollowTargetEntity();
        } else {
            return null;
        }
        if (target == null || target == this || !target.isAlive() || target.level() != level()
                || target instanceof Player player && player.isSpectator()) return null;
        if (target.getVehicle() instanceof VehicleEntity mount) target = mount;
        return target == getVehicle() || target instanceof VehicleEntity mount && mount.isWreck() ? null : target;
    }

    boolean canAcceptFlightOrders() {
        return isAlive() && !isNoAi() && !isArmyRecallFrozen() && !commandHold() && landingForDismount == null;
    }

    boolean hasExplicitAircraftAttackOrder() {
        var current = getCurrentCommandedGoal();
        return hullOrder() != null || vehicleAttackOrder() != null
                || current != null && current.goal instanceof TargetAttackGoal;
    }

    Entity aircraftAttackTarget() {
        return aircraftAttackTarget(drivenVehicle(), true);
    }

    Entity aircraftAttackTarget(VehicleEntity aircraft, boolean atControls) {
        if (!canAcceptFlightOrders() || !canFightFromVehicle()) return null;
        VehicleAttackGoal hull = hullOrder();
        if (hull != null) return hull.valid() ? hull.hull : null;
        LivingEntity ordered = vehicleAttackOrder();
        if (ordered != null) return ordered;
        var goal = getCurrentCommandedGoal();
        if (!PilotAircraftControl.isHelicopter(aircraft) || atControls && commandedFlightPoint() != null && !isMoveAttackCommandActive()
                || goal != null && goal.goal instanceof TargetAttackGoal) {
            rotorAutoTarget = null;
            return null;
        }
        return rotorGroundTarget(aircraft);
    }

    private Entity rotorGroundTarget(VehicleEntity aircraft) {
        if (rotorAutoTarget != null && aircraft.distanceToSqr(rotorAutoTarget) <= ROTOR_TRACK_RANGE * ROTOR_TRACK_RANGE
                && validRotorGroundTarget(rotorAutoTarget)) return rotorAutoTarget;
        rotorAutoTarget = null;
        long now = level().getGameTime();
        if (now < nextRotorSearch) return null;
        nextRotorSearch = now + 12;
        var area = aircraft.getBoundingBox().inflate(ROTOR_SEARCH_RANGE, ROTOR_SEARCH_RANGE, ROTOR_SEARCH_RANGE);
        double best = ROTOR_SEARCH_RANGE * ROTOR_SEARCH_RANGE;
        for (VehicleEntity hull : level().getEntitiesOfClass(VehicleEntity.class, area, v -> v != aircraft)) {
            double distance = aircraft.distanceToSqr(hull);
            if (distance < best && validRotorGroundTarget(hull)
                    && DriverVehicleControl.visibleFromVehicle(aircraft, this, hull)) {
                best = distance;
                rotorAutoTarget = hull;
            }
        }
        for (LivingEntity enemy : level().getEntitiesOfClass(LivingEntity.class, area,
                living -> !(living.getVehicle() instanceof VehicleEntity))) {
            double distance = aircraft.distanceToSqr(enemy);
            if (distance < best && validRotorGroundTarget(enemy)
                    && DriverVehicleControl.visibleFromVehicle(aircraft, this, enemy)) {
                best = distance;
                rotorAutoTarget = enemy;
            }
        }
        return rotorAutoTarget;
    }

    private boolean validRotorGroundTarget(Entity target) {
        if (target instanceof VehicleEntity hull) {
            boolean empty = hull.getPassengers().isEmpty();
            return canTargetHull(hull, empty) && PilotAircraftControl.isGroundTarget(hull)
                    && (!empty || hostileEmptyHull(hull));
        }
        return target instanceof LivingEntity enemy && !(enemy.getVehicle() instanceof VehicleEntity)
                && SquadCombat.eligible(this, enemy) && PilotAircraftControl.isGroundTarget(enemy.getRootVehicle())
                && isKnownCombatTarget(enemy);
    }

    boolean hostileEmptyHull(VehicleEntity hull) {
        if (!hull.getPassengers().isEmpty()) return false;
        Entity previous = hull.getLastDriver();
        if (previous != null) return previous != this && !isAlliedTo(previous)
                && !ServerRelationHelper.isRelationProtected(this, previous)
                && ServerRelationHelper.isEnemyRelation(this, previous);
        // 没有上任驾驶员的车不自动攻击；玩家仍可手动点名。
        String lastDriver = hull.getLastDriverUUID();
        if (lastDriver == null || lastDriver.length() != 36) return false;
        try {
            return ServerRelationHelper.isEnemyRelationByUUID(ServerRelationHelper.getRelationUUID(this), UUID.fromString(lastDriver));
        } catch (IllegalArgumentException invalidId) {
            return false;
        }
    }

    boolean canShootAircraftHull(VehicleEntity hull) {
        VehicleAttackGoal order = hullOrder();
        if (!hull.getPassengers().isEmpty()) return canTargetHull(hull, false);
        if (!(getVehicle() instanceof VehicleEntity aircraft) || !canPilot(aircraft)) return false;
        if (order != null) return order.hull == hull && order.valid();
        return PilotAircraftControl.isHelicopter(aircraft) && rotorAutoTarget == hull && validRotorGroundTarget(hull);
    }

    void completeFlightMove(PrioritizedGoal expectedOrder) {
        finishFlightLeg(expectedOrder, true);
    }

    private void finishFlightLeg(PrioritizedGoal expectedOrder, boolean arrived) {
        var current = getCurrentCommandedGoal();
        if (current == null || current != expectedOrder || !(current.goal instanceof CommandedGoal command)) return;
        goalSelector.removeGoal(current.goal);
        // 地面目标的停止回调也可能已推进队列，不能再弹出下一条。
        if (getCurrentCommandedGoal() != current) return;
        stopCrossDomainMovement();
        if (arrived) markMoveCommandArrived();
        command.executeNext();
        if (arrived && command instanceof FlightWaypoint waypoint) waypoint.arrived(this);
    }

    @Override
    public double getDefaultArrivalDistance() {
        VehicleEntity vehicle = drivenVehicle();
        return vehicle == null ? super.getDefaultArrivalDistance() : GroundVehicleOperator.arrivalRadius(vehicle);
    }

    @Override public GroundPatrolGoalAccess activeGroundPatrol() {
        return GroundVehicleOperator.runningPatrol(this, goalSelector);
    }

    Vec3 steeringPoint() {
        return driverControl.freshWaypoint();
    }

    private static final class DriverNavigation extends BaseCombatNavigation {
        private final VehicleDriver driver;

        DriverNavigation(VehicleDriver driver, Level level) {
            super(driver, level);
            this.driver = driver;
        }

        @Override protected Vec3 getTempMobPos() {
            VehicleEntity vehicle = driver == null ? null : driver.drivenVehicle();
            return vehicle == null ? super.getTempMobPos() : vehicle.position();
        }
    }

    private static final class DriverMoveControl extends FootMoveControl {
        private final VehicleDriver driver;
        private Vec3 waypoint;
        private long waypointTime;

        DriverMoveControl(VehicleDriver driver) {
            super(driver);
            this.driver = driver;
        }

        @Override public void clearMoveTarget() {
            super.clearMoveTarget();
            waypoint = null;
        }

        Vec3 freshWaypoint() {
            return driver.level().getGameTime() - waypointTime <= 2 ? waypoint : null;
        }

        @Override public void m_8126_() {
            if (driver.drivenVehicle() == null) {
                super.m_8126_();
                return;
            }
            pace.tick(driver);
            if (hasWanted()) {
                waypoint = new Vec3(getWantedX(), getWantedY(), getWantedZ());
                waypointTime = driver.level().getGameTime();
            } else {
                waypoint = null;
            }
            super.clearMoveTarget();
            driver.setSpeed(0.0F);
            driver.setZza(0.0F);
            driver.setXxa(0.0F);
        }
    }
}

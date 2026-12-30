package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.mixin.GroundPatrolGoalAccess;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;
import ydmsama.hundred_years_war.main.entity.entities.TaczMercenaryEntity;
import ydmsama.hundred_years_war.main.entity.navigation.BaseCombatNavigation;

import java.util.Comparator;

/** 两个兵种沿用百年战争的军队归属、命令与装备交互。 */
public abstract class CommandableGunner extends TaczMercenaryEntity implements GroundVehicleOperator {
    private static final EntityDataAccessor<Byte> POSTURE = SynchedEntityData.defineId(CommandableGunner.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> TRENCH_DIGGING = SynchedEntityData.defineId(CommandableGunner.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<CompoundTag> COVER_DESTINATION = SynchedEntityData.defineId(CommandableGunner.class, EntityDataSerializers.COMPOUND_TAG);
    final UnitStance stance = new UnitStance(POSTURE);
    CoverOrders.Assignment coverOrder;
    boolean coverStandPending;

    public boolean isTrenchDigging() { return isAlive() && getEntityData().get(TRENCH_DIGGING); }
    void setTrenchDigging(boolean value) { getEntityData().set(TRENCH_DIGGING, value); }
    void resetTrenchAttack() { resetTaczAttackState(); }

    @Override protected void m_8097_() {
        super.m_8097_();
        getEntityData().define(POSTURE, UnitStance.STAND);
        getEntityData().define(TRENCH_DIGGING, false);
        getEntityData().define(COVER_DESTINATION, new CompoundTag());
    }

    void setCoverDestination(CoverLayout.Slot slot) {
        var tag = new CompoundTag();
        if (slot != null) {
            if (coverOrder != null && coverOrder.ready && coverOrder.escort != null) {
                // 客户端按插值后的脚下位置显示，避免网络坐标和站位包错开一帧就收回探头。
                tag.putBoolean("Escort", true);
            } else {
                Vec3 point = slot.at();
                tag.putDouble("X", point.x); tag.putDouble("Y", point.y); tag.putDouble("Z", point.z);
            }
            if (slot.fixedSight()) {
                tag.putByte("Stance", slot.stance());
                tag.putFloat("Yaw", slot.yaw());
            }
        }
        getEntityData().set(COVER_DESTINATION, tag);
    }

    public net.minecraft.world.phys.AABB reservedCoverSpace() {
        Vec3 point = coverDestination();
        var tag = getEntityData().get(COVER_DESTINATION);
        return point == null ? null : CoverLayout.footprint(this, point, tag.getByte("Stance"), tag.getFloat("Yaw"));
    }

    public Vec3 coverDestination() {
        var tag = getEntityData().get(COVER_DESTINATION);
        if (tag.getBoolean("Escort")) return position();
        return tag.contains("X") ? new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")) : null;
    }

    public boolean atCoverDestination() {
        Vec3 dest = coverDestination();
        return dest != null && position().distanceToSqr(dest) < .12 * .12;
    }

    public boolean peeking() {
        return stance != null && stance.extended() && atCoverDestination() && onGround() && isAlive() && !isPassenger();
    }

    public boolean usingCoverSight() {
        if (peeking()) return true;
        byte posture = UnitStance.of(this);
        if (posture == UnitStance.STAND || !onGround() || !atCoverDestination()) return false;
        byte requested = getEntityData().get(COVER_DESTINATION).getByte("Stance");
        return posture == UnitStance.CRAWL && requested == UnitStance.CRAWL
                || posture == UnitStance.CROUCH && requested == UnitStance.SLIT_CROUCH;
    }

    /** 正蹲和卧射沿用各自的眼高；只有探头需要额外侧移视点。 */
    public Vec3 firingEye() {
        if (peeking()) {
            var tag = getEntityData().get(COVER_DESTINATION);
            return CoverLean.muzzle(level(), this, position(), tag.getFloat("Yaw"), tag.getByte("Stance"));
        }
        if (UnitStance.of(this) == UnitStance.CROUCH && usingCoverSight()) {
            return position().add(0, UnitStance.CROUCH_EYE, 0);
        }
        return getEyePosition();
    }

    /** 墙边先瞄上胸，再试眼睛；中心被墙角切掉时，只在目标实际碰撞箱内找露出的肩部。 */
    public Vec3 firingAim(Entity target) {
        Vec3 eyes = target.getEyePosition();
        if (!(target instanceof LivingEntity) || level() != target.level() || this instanceof LauncherGunner
                || !usingCoverSight() || UnitStance.of(this) == UnitStance.CRAWL) return eyes;
        Vec3 from = firingEye();
        var box = target.getBoundingBox();
        Vec3 chest = box.getCenter().add(0, box.getYsize() * .20, 0);
        if (clearCoverSight(from, chest)) return chest;
        if (!peeking() || clearCoverSight(from, eyes)) return eyes;
        Vec3 lateral = from.subtract(position()).multiply(1, 0, 1).normalize();
        double reach = Math.min(box.getXsize(), box.getZsize()) * .375;
        Vec3 near = chest.add(lateral.scale(reach));
        if (clearCoverSight(from, near)) return near;
        Vec3 far = chest.subtract(lateral.scale(reach));
        return clearCoverSight(from, far) ? far : eyes;
    }

    private boolean clearCoverSight(Vec3 from, Vec3 to) {
        return !VehicleCover.blocksFace(this, from, to) && CoverLayout.clear(level(), this, from, to);
    }

    @Override public boolean hasLineOfSight(Entity target) {
        if (!usingCoverSight()) return !VehicleCover.blocksFace(this, getEyePosition(), target.getEyePosition())
                && super.hasLineOfSight(target);
        if (level() != target.level() || distanceToSqr(target) > 128 * 128) return false;
        return clearCoverSight(firingEye(), firingAim(target));
    }

    private static final double BOARDING_RANGE = 10.0D;
    private VehicleEntity boardingVehicle;

    CommandableGunner(EntityType<? extends CommandableGunner> type, Level level) {
        super(type, level);
        moveControl = new FootMoveControl(this);
    }

    @Override public void m_8119_() {
        super.m_8119_();
        stance.afterMovement(this);
        if (!level().isClientSide) CoverOrders.tick(this);
    }

    @Override public void move(net.minecraft.world.entity.MoverType type, Vec3 delta) {
        Vec3 step = BuildingTraffic.guard(this, type, delta);
        super.move(type, this instanceof EngineerUnit engineer ? WireClearance.guard(engineer, type, step) : step);
    }

    @Override protected void jumpFromGround() {
        if (!TrenchWork.controlling(this) && !BuildingTraffic.preventJump(this)) super.jumpFromGround();
    }

    @Override protected void doPush(Entity other) {
        if (!DefenseWork.shareTransit(this, other) && !CoverOrders.shareTransit(this, other)
                && !TrenchWork.shareWork(this, other) && (!(other instanceof CommandableGunner gunner)
                || !TrenchWork.shareWork(gunner, this))) super.doPush(other);
    }

    @Override public void addCustomGoal(int priority, net.minecraft.world.entity.ai.goal.Goal goal) {
        if (!CoverOrders.supersedes(this, priority, goal)) super.addCustomGoal(priority, goal);
    }

    @Override public void clearCommandedGoals() {
        CoverOrders.cancel(this);
        super.clearCommandedGoals();
    }

    @Override public void clearGoalQueue() {
        CoverOrders.cancel(this);
        MarchFire.clear(this);
        super.clearGoalQueue();
    }

    @Override public void executeNextGoal() {
        super.executeNextGoal();
        MarchFire.afterNextGoal(this);
    }

    @Override public void checkAndUpdateTarget() {
        MarchFire.update(this);
        super.checkAndUpdateTarget();
    }

    @Override public boolean shouldMoveOnly() {
        return !MarchFire.active(this) && super.shouldMoveOnly();
    }

    @Override public final VehicleEntity drivenVehicle() {
        VehicleEntity vehicle = GroundVehicleOperator.occupiedDriverSeat(this);
        return vehicle != null && GroundVehicleOperator.isUnarmoredGroundVehicle(vehicle) ? vehicle : null;
    }

    @Override public boolean hasEntityControlUiMountAction() { return isAlive() && !isPassenger(); }

    @Override public boolean handleEntityControlUiMount(Player player) {
        if (!hasEntityControlUiMountAction() || !GroundVehicleOperator.canOrderBoarding(player, this)
                || isArmyRecallFrozen() || isNoAi() || isShiftKeyDown()) return false;
        double maxDistance = BOARDING_RANGE * BOARDING_RANGE;
        VehicleEntity vehicle = level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(BOARDING_RANGE),
                candidate -> distanceToSqr(candidate) <= maxDistance
                        && GroundVehicleOperator.canBoard(player.getUUID(), candidate, true))
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (vehicle != null) {
            if (player instanceof net.minecraft.server.level.ServerPlayer commander
                    && TrenchWork.departForVehicle(commander, this, vehicle.blockPosition(),
                    () -> handleEntityControlUiMount(player))) return true;
            boardingVehicle = vehicle;
            try {
                if (GroundVehicleOperator.takeDriverSeat(this, vehicle)) {
                    if (vehicle.hasEnergyStorage()) vehicle.setEnergy(vehicle.getMaxEnergy());
                    resetTaczAttackState();
                    GroundVehicleOperator.message(player, "boarded", ChatFormatting.GREEN);
                    return true;
                }
            } finally {
                boardingVehicle = null;
            }
        }
        if (RotorBoarding.orderNearby(player, this)) {
            GroundVehicleOperator.message(player, "rotor_pickup", ChatFormatting.GREEN);
            return true;
        }
        GroundVehicleOperator.message(player, "no_unarmored_vehicle", ChatFormatting.RED);
        return false;
    }

    @Override protected boolean m_7341_(Entity vehicle) {
        return vehicle == boardingVehicle ? !isShiftKeyDown() : super.m_7341_(vehicle);
    }

    @Override public void m_8127_() {
        VehicleEntity vehicle = drivenVehicle();
        if (!level().isClientSide && vehicle != null) {
            DriverVehicleControl.release(vehicle);
            stopActiveMovementIntent();
        }
        super.m_8127_();
    }

    @Override public boolean isPassengerOnUncontrolledVehicle() {
        return drivenVehicle() == null && super.isPassengerOnUncontrolledVehicle();
    }

    @Override public Entity getCollisionSizeTarget() {
        VehicleEntity vehicle = drivenVehicle();
        return vehicle == null ? super.getCollisionSizeTarget() : vehicle;
    }

    @Override public boolean allowsRangedCombatMovement() {
        return drivenVehicle() == null && !TrenchWork.assigned(this) && !CoverOrders.active(this)
                && !MarchFire.firingInPlace(this) && super.allowsRangedCombatMovement();
    }

    @Override public boolean allowsAutomaticReturnToHome() {
        return !CoverOrders.active(this) && !MarchFire.firingInPlace(this) && super.allowsAutomaticReturnToHome();
    }

    @Override public boolean shouldSuppressWanderBehavior() {
        return CoverOrders.active(this) || MarchFire.firingInPlace(this) || super.shouldSuppressWanderBehavior();
    }

    @Override public double getDefaultArrivalDistance() {
        VehicleEntity vehicle = drivenVehicle();
        return vehicle == null ? super.getDefaultArrivalDistance() : GroundVehicleOperator.arrivalRadius(vehicle);
    }

    @Override protected String getEquipmentJsonPath() { return null; }

    @Override protected PathNavigation m_6037_(Level level) { return new GunnerNavigation(this, level); }

    @Override public GroundPatrolGoalAccess activeGroundPatrol() {
        return GroundVehicleOperator.runningPatrol(this, goalSelector);
    }

    Vec3 drivingWaypoint() {
        return getMoveControl() instanceof FootMoveControl control ? control.drivingWaypoint() : null;
    }

    private static final class GunnerNavigation extends BaseCombatNavigation {
        private final CommandableGunner unit;

        GunnerNavigation(CommandableGunner unit, Level level) {
            super(unit, level);
            this.unit = unit;
        }

        @Override protected Vec3 getTempMobPos() {
            VehicleEntity vehicle = unit == null ? null : unit.drivenVehicle();
            return vehicle == null ? super.getTempMobPos() : vehicle.position();
        }

        @Override protected void m_7636_() {
            if (unit.drivenVehicle() != null || !(getPath() instanceof VehicleFootpath detour)) {
                super.m_7636_();
                return;
            }
            Vec3 feet = unit.position();
            Vec3 next = detour.getNextEntityPos(unit);
            // 绕车或绕楼时不能提前切过拐角。
            if (feet.subtract(next).horizontalDistanceSqr() <= 0.28D * 0.28D
                    && Math.abs(feet.y - getGroundY(next)) < 0.65D && detour.canAdvanceFrom(unit)) detour.advance();
            if (!detour.nextSegmentClear(unit)) {
                stop();
                return;
            }
            if (!detour.isDone()) doStuckDetection(feet);
        }
    }

    @Override protected void m_8099_() {
        super.m_8099_();
        goalSelector.addGoal(0, new TrenchWork.WorkGoal(this));
        goalSelector.addGoal(CoverOrders.COVER_PRIORITY, new CoverOrders.CoverGoal(this));
        goalSelector.addGoal(1, new CombatRepositionGoal(this, 6.0D, true));
    }

    @Override public boolean m_6469_(DamageSource source, float amount) {
        boolean damaged = super.m_6469_(source, amount);
        if (damaged) SquadCombat.retaliate(this, source);
        return damaged;
    }

    @Override public boolean canFireAtTarget(LivingEntity target) {
        if (isTrenchDigging() || TrenchWork.assigned(this)) return false;
        VehicleEntity vehicle = drivenVehicle();
        if (vehicle != null) {
            var seat = vehicle.getSeat(0);
            if (seat == null || seat.getBanHand() || seat.getHidePassenger() || vehicle.isEnclosed(0)) return false;
        }
        if (!SquadCombat.eligible(this, target)) return false;
        boolean fixed = stance.leaning() || coverOrder != null && coverOrder.ready && coverOrder.slot.fixedSight();
        if (fixed && !usingCoverSight()) return false;
        Vec3 from = firingEye();
        if (fixed || MarchFire.firingInPlace(this)) {
            Vec3 aim = firingAim(target);
            if (!clearCoverSight(from, aim) || SquadCombat.protectedLivingInLine(this, from, aim)) return false;
        } else if (VehicleCover.blocksFace(this, from, target.getEyePosition())) return false;
        return super.canFireAtTarget(target) && !SquadCombat.obstructsShot(this, target, from);
    }

    @Override
    protected final void setDefaultEquipment() {
        if (!UnitDisarm.lostMainhand(this)) setDefaultWeapon();
        var helmet = GeneratedMod.isDesertGunner(getType()) ? GeneratedMod.DESERT_PASGT_HELMET : GeneratedMod.PASGT_HELMET;
        var chest = this instanceof UsSniper ? GeneratedMod.ALICE_LOAD_BEARING_EQUIPMENT : GeneratedMod.PASGT_CHESTPLATE;
        var spec = GeneratedMod.warsawInfantry(getType());
        if (spec != null) {
            helmet = switch (spec) {
                case SUMMER_SNIPER, SUMMER_AIR_DEFENSE, SUMMER_ANTI_TANK -> GeneratedMod.SOVIET_SUMMER_HELMET;
                case TTSKOO_MACHINE_GUNNER, TTSKOO_SNIPER -> GeneratedMod.SOVIET_CAMO_HELMET;
                default -> GeneratedMod.SOVIET_HELMET;
            };
            chest = spec.isTtskoo() ? GeneratedMod.B5_ARMOR : originalWarsawChest(spec);
        } else if (getType() == GeneratedMod.SOVIET.get() || getType() == GeneratedMod.SOVIET_ENGINEER.get()) {
            helmet = GeneratedMod.SOVIET_HELMET;
            chest = GeneratedMod.SOVIET_FRAG_VEST;
        } else if (getType() == GeneratedMod.SOVIET_MACHINE_GUNNER.get()) {
            helmet = GeneratedMod.SOVIET_CAMO_HELMET;
            chest = GeneratedMod.SOVIET_CHESTPLATE;
        } else if (GeneratedMod.isSummerGunner(getType())) {
            helmet = GeneratedMod.SOVIET_SUMMER_HELMET;
            chest = GeneratedMod.SOVIET_CHESTPLATE;
        } else if (GeneratedMod.isSovietMedic(getType())) {
            helmet = getType() == GeneratedMod.SOVIET_SUMMER_MEDIC.get()
                    ? GeneratedMod.SOVIET_SUMMER_HELMET : GeneratedMod.SOVIET_HELMET;
            chest = getType() == GeneratedMod.SOVIET_MEDIC.get()
                    ? GeneratedMod.SOVIET_FRAG_VEST : GeneratedMod.SOVIET_CHESTPLATE;
        }
        m_8061_(EquipmentSlot.HEAD, new ItemStack(helmet.get()));
        m_8061_(EquipmentSlot.CHEST, new ItemStack(chest.get()));
        if (GeneratedMod.isUsMedic(getType())) {
            // 医疗包占用护腿槽，外观仍挂在背上，能和胸甲同时装备。
            m_8061_(EquipmentSlot.LEGS, new ItemStack(GeneratedMod.US_MEDICAL_PACK.get()));
        } else if (GeneratedMod.isSovietMedic(getType())) {
            m_8061_(EquipmentSlot.LEGS, new ItemStack(GeneratedMod.SOVIET_MEDICAL_PACK.get()));
        }
    }

    private static RegistryObject<Item> originalWarsawChest(GeneratedMod.WarsawInfantry spec) {
        return switch (spec) {
            case SNIPER, SUMMER_SNIPER, TTSKOO_SNIPER -> GeneratedMod.SOVIET_HARNESS;
            case TTSKOO_MACHINE_GUNNER, SUMMER_AIR_DEFENSE, SUMMER_ANTI_TANK -> GeneratedMod.SOVIET_CHESTPLATE;
            default -> GeneratedMod.SOVIET_FRAG_VEST;
        };
    }

    @Override public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        CoverOrders.removeTemporaryHold(this, tag);
    }

    @Override public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        if (level().isClientSide) return;
        var spec = GeneratedMod.warsawInfantry(getType());
        if (spec == null || !spec.isTtskoo()) return;
        var slot = EquipmentSlot.CHEST;
        var oldItem = originalWarsawChest(spec).get();
        var original = getIntrinsicEquipment(slot);
        if (!original.is(oldItem)) return;

        // 更新配发装备；只替换正在穿的原配胸甲，保留玩家的换装与隐藏状态。
        var worn = getItemBySlot(slot);
        boolean wearingOriginal = worn.is(oldItem) && isIntrinsicEquipmentStack(worn);
        var replacement = new ItemStack(GeneratedMod.B5_ARMOR.get());
        replacement.setDamageValue((wearingOriginal ? worn : original).getDamageValue());
        setIntrinsicEquipment(slot, replacement);
        if (wearingOriginal) m_8061_(slot, getIntrinsicEquipment(slot));
    }

    protected void setDefaultWeapon() {
        super.setDefaultEquipment();
    }

    @Override protected ItemStack getIntrinsicEquipment(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND && UnitDisarm.lostMainhand(this)
                ? ItemStack.EMPTY : super.getIntrinsicEquipment(slot);
    }

    final ItemStack stripIssuedDrop(ItemStack stack) { return clearIntrinsicMarker(stack); }

    final void rememberIssuedGun(ItemStack held) {
        if (!held.isEmpty() && isIntrinsicEquipmentStack(held)) setIntrinsicEquipment(EquipmentSlot.MAINHAND, held);
    }

    @Override protected boolean showIntrinsicArmorByDefault() { return true; }

    protected abstract boolean isAssignedGun(ItemStack stack);

    @Override
    protected boolean canUseEquipmentInteraction(ItemStack stack) {
        return super.canUseEquipmentInteraction(stack) && (stack == null || stack.isEmpty()
                || determineEquipmentSlot(stack) != EquipmentSlot.MAINHAND || isAssignedGun(stack));
    }

    final boolean enlist(Player player, BlockPos pos) {
        SquadRecruitment.enlist(this, player, pos);
        return isAssignedGun(getMainHandItem());
    }
}

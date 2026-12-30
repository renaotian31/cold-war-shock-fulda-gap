package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuilderWorkManager;
import cn.blockforge.generated.entity_walls.GarrisonManager;
import cn.blockforge.generated.entity_walls.UnitRallyGoal;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class EngineerUnit extends Rifleman {
    private static final EntityDataAccessor<Boolean> BUILDING =
            SynchedEntityData.defineId(EngineerUnit.class, EntityDataSerializers.BOOLEAN);
    private final ItemStack hammer = new ItemStack(GeneratedMod.IRON_SLEDGEHAMMER.get());

    EngineerUnit(EntityType<? extends EngineerUnit> type, Level level) {
        super(type, level);
    }

    public RtsFaction side() {
        return getType() == GeneratedMod.SOVIET_ENGINEER.get() ? RtsFaction.WARSAW : RtsFaction.NATO;
    }
    public ItemStack hammer() { return hammer; }
    public boolean isBuilding() { return isAlive() && getEntityData().get(BUILDING); }

    @Override protected void m_8099_() {
        super.m_8099_();
        goalSelector.addGoal(-1, new DefenseWork.WorkGoal(this));
    }

    @Override public boolean allowsAutomaticReturnToHome() {
        return !DefenseWork.controls(this) && super.allowsAutomaticReturnToHome();
    }
    @Override public boolean allowsRangedCombatMovement() {
        return !DefenseWork.controls(this) && super.allowsRangedCombatMovement();
    }
    @Override public boolean shouldSuppressWanderBehavior() {
        return DefenseWork.controls(this) || super.shouldSuppressWanderBehavior();
    }

    private static final String BUILD_SITE = "ew_builder_job_site";

    public boolean hasBuildingOrder() { return getPersistentData().hasUUID(BUILD_SITE); }

    Object buildingSiteKey() {
        return hasBuildingOrder() ? getPersistentData().get(BUILD_SITE) : null;
    }

    public boolean takingBuildDetour() {
        return getMoveControl() instanceof FootMoveControl control && control.detouringTo(buildingSiteKey());
    }

    public void prepareBuildApproach() {
        if (DefenseWork.controls(this)) return;
        clearCommandedGoals();
        clearGoalQueue();
        setCommandHold(false);
        setHywTarget(null);
        setTarget(null);
        stopActiveMovementIntent();
        resetTaczAttackState();
        UnitStance.standToRun(this);
    }

    public void endBuildApproach() {
        UnitRallyGoal.clear(this);
        clearCommandedGoals();
        clearGoalQueue();
        stopActiveMovementIntent();
        getEntityData().set(BUILDING, false);
    }

    @Override public boolean canFireAtTarget(LivingEntity target) {
        return !isBuilding() && !DefenseWork.controls(this) && super.canFireAtTarget(target);
    }

    @Override protected void m_8097_() {
        super.m_8097_();
        getEntityData().define(BUILDING, false);
    }

    @Override public void m_8119_() {
        super.m_8119_();
        if (!level().isClientSide) getEntityData().set(BUILDING,
                BuilderWorkManager.isBuilderFixed(this) || DefenseWork.hammering(this));
    }

    @Override protected String getDefaultGunId() { return side() == RtsFaction.WARSAW ? AKM : M16A4; }

    @Override public Item getScrollType() {
        return (side() == RtsFaction.WARSAW ? GeneratedMod.SOVIET_ENGINEER_ORDER : GeneratedMod.US_ENGINEER_ORDER).get();
    }

    public boolean canWorkAt(Entity site) {
        if (!isAlive() || isPassenger() || DefenseWork.controls(this) || GarrisonManager.isGarrisonForbidden(this)) return false;
        // 施工只看地基能否施工，不比较兵种和地基的阵营；不会把工程兵当成献祭材料。
        var mode = BuilderWorkManager.workModeFor(site);
        return mode == BuilderWorkManager.WorkMode.BUILD || mode == BuilderWorkManager.WorkMode.SPEEDUP;
    }
}

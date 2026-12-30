package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.projectile.IglaMissileEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModItems;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.utils.CombatTargetingHelper;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

public final class LauncherGunner extends Rifleman {
    private static final EntityDataAccessor<Integer> AIMED_VEHICLE = SynchedEntityData.defineId(
            LauncherGunner.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BLAST_DEATH = SynchedEntityData.defineId(
            LauncherGunner.class, EntityDataSerializers.BOOLEAN);
    // 两个已兼容的《卓越前线》版本都没把载具殉爆加入原版爆炸标签。
    private static final ResourceKey<DamageType> VEHICLE_EXPLOSION = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("superbwarfare", "vehicle_explosion"));
    private static final String BLAST_DEATH_TAG = "CgLauncherBlastDeath";
    private static final String RELOAD_TICKS = "CgIglaReloadTicks";
    private ItemStack launcher = ItemStack.EMPTY;
    private long reloadUntil;
    private LauncherGoal.Automatic automaticLauncher;

    enum Role { AIR, RPG, NATO, STINGER }
    private final Role role;
    private static final EntityDataAccessor<Long> RELOAD_END = SynchedEntityData.defineId(
            LauncherGunner.class, EntityDataSerializers.LONG);

    LauncherGunner(EntityType<? extends Rifleman> type, Level level, Role role) {
        super(type, level);
        this.role = role;
    }

    public boolean airDefense() { return role == Role.AIR || stinger(); }
    public boolean stinger() { return role == Role.STINGER; }
    public boolean natoAntiTank() { return role == Role.NATO; }

    @Override protected String getDefaultGunId() {
        return switch (role) {
            case NATO -> "tacz:hk_mp5a5";
            case STINGER -> super.getDefaultGunId();
            case AIR, RPG -> AKM;
        };
    }

    @Override public net.minecraft.world.item.Item getScrollType() {
        boolean desert = GeneratedMod.isDesertGunner(getType());
        return switch (role) {
            case STINGER -> (desert ? GeneratedMod.US_DESERT_AIR_DEFENSE_ORDER : GeneratedMod.US_AIR_DEFENSE_ORDER).get();
            case NATO -> (desert ? GeneratedMod.US_DESERT_ANTI_TANK_ORDER : GeneratedMod.US_ANTI_TANK_ORDER).get();
            case AIR, RPG -> super.getScrollType();
        };
    }

    public float swapProgress(float partial) {
        long remaining = getEntityData().get(RELOAD_END) - level().getGameTime();
        return natoAntiTank() && remaining > 0 ? Mth.clamp(1 - (remaining - partial) / AntiTankLauncher.RELOAD_TICKS, 0, 1) : 1;
    }

    @Override protected void m_8097_() {
        super.m_8097_();
        getEntityData().define(AIMED_VEHICLE, -1);
        getEntityData().define(RELOAD_END, 0L);
        getEntityData().define(BLAST_DEATH, false);
    }

    public boolean blastKilled() { return getEntityData().get(BLAST_DEATH); }

    @Override protected void dropAllDeathLoot(DamageSource source) {
        // 已确认死亡，即使关闭战利品掉落，也要同步发射器的外观。
        getEntityData().set(BLAST_DEATH, source.is(DamageTypeTags.IS_EXPLOSION) || source.is(VEHICLE_EXPLOSION));
        super.dropAllDeathLoot(source);
    }

    // 步枪一直保留在原装备槽，换武器不会丢失弹匣、玩家给的配件或掉落记录。
    public ItemStack launcherStack() {
        if (launcher.isEmpty()) launcher = new ItemStack(switch (role) {
            case AIR -> ModItems.IGLA_9K38.get();
            case RPG -> ModItems.RPG.get();
            case NATO -> GeneratedMod.ANTI_TANK_LAUNCHER.get();
            case STINGER -> GeneratedMod.STINGER_LAUNCHER.get();
        });
        return launcher;
    }

    public boolean launcherRaised() {
        return getEntityData().get(AIMED_VEHICLE) >= 0;
    }

    void aimLauncherAt(VehicleEntity hull) {
        getEntityData().set(AIMED_VEHICLE, hull == null ? -1 : hull.getId());
    }

    @Override public ItemStack getMainHandItem() {
        // 客户端由专用绘制层展示发射器；普通手持层暂不画出步枪。
        return level().isClientSide && launcherRaised() && !isTrenchDigging() ? ItemStack.EMPTY : super.getMainHandItem();
    }

    LauncherGoal launcherOrder() {
        var current = getCurrentCommandedGoal();
        return current != null && current.goal instanceof LauncherGoal order ? order : null;
    }

    @Override protected void m_8099_() {
        super.m_8099_();
        automaticLauncher = new LauncherGoal.Automatic(this);
        goalSelector.addGoal(0, automaticLauncher);
    }

    void resetRifleAttack() { resetTaczAttackState(); }

    private boolean usingLauncherTactics() {
        return launcherOrder() != null || automaticLauncher != null && automaticLauncher.engaged();
    }

    @Override public void m_8119_() {
        super.m_8119_();
        if (!level().isClientSide && launcherRaised() && (!usingLauncherTactics() || !canUseLauncher())) {
            aimLauncherAt(null);
        }
    }

    @Override public void checkAndUpdateTarget() {
        if (!usingLauncherTactics()) super.checkAndUpdateTarget();
    }

    @Override public boolean canFireAtTarget(LivingEntity target) {
        return !usingLauncherTactics() && super.canFireAtTarget(target);
    }

    @Override protected boolean shouldAimGun() {
        return !usingLauncherTactics() && super.shouldAimGun();
    }

    @Override protected Vec3 getDecoupledVisualTargetPosition() {
        if (launcherRaised() && level().getEntity(getEntityData().get(AIMED_VEHICLE)) instanceof VehicleEntity hull) {
            return aimPoint(hull);
        }
        return super.getDecoupledVisualTargetPosition();
    }

    public static boolean isAirTarget(VehicleEntity hull) {
        var type = hull.getVehicleType();
        return type == VehicleType.AIRPLANE || type == VehicleType.HELICOPTER || type == VehicleType.DRONE
                || type.name().equals("AIRSHIP") || PilotAircraftControl.isAircraft(hull);
    }

    public boolean acceptsVehicle(VehicleEntity hull) {
        return !airDefense() || isAirTarget(hull);
    }

    boolean canTargetVehicle(VehicleEntity hull, boolean allowEmpty) {
        if (hull == getVehicle() || !hull.isAlive() || hull.isWreck() || hull.level() != level() || !acceptsVehicle(hull)) return false;
        Entity occupant = hull.getNthEntity(0);
        if (occupant == null) return allowEmpty && hull.getPassengers().isEmpty();
        return occupant instanceof LivingEntity pilot && SquadCombat.eligible(this, pilot)
                && !SquadCombat.protectedVehicle(this, hull)
                && !CombatTargetingHelper.isCombatTargetingDisabled(this, pilot)
                && !CombatTargetingHelper.isBlacklistedTarget(this, pilot)
                && (ServerRelationHelper.isEnemyRelation(this, pilot) || isKnownCombatTarget(pilot));
    }

    boolean canUseLauncher() {
        return !isPassenger() && !UnitDisarm.lostMainhand(this) && SquadCombat.canFight(this);
    }

    static Vec3 aimPoint(VehicleEntity hull) {
        Vec3 fallback = hull.getBoundingBox().getCenter();
        Vec3 best = fallback;
        double nearest = Double.POSITIVE_INFINITY;
        for (OBB part : hull.getOBBs()) {
            if (part.part != OBB.Part.BODY) continue;
            Vec3 center = new Vec3(part.center.x, part.center.y, part.center.z);
            double distance = fallback.distanceToSqr(center);
            if (distance < nearest) {
                nearest = distance;
                best = center;
            }
        }
        return best;
    }

    GunData launcherData() {
        GunData data = GunData.from(launcherStack());
        if (data != null && !data.initialized()) {
            data.initialize();
            if (!airDefense()) data.selectedAmmoType.set(1);
        }
        return data;
    }

    boolean launcherReady(long now) { return now >= reloadUntil; }

    void launcherSound(SoundEvent sound) {
        if (sound != null) playSound(sound, 1.0F, 1.0F);
    }

    void launchAt(GunData data, VehicleEntity hull, Vec3 origin, Vec3 direction, long now) {
        if (!(level() instanceof ServerLevel server) || direction.lengthSqr() < 1.0E-6) return;
        // 士兵自带补充弹药，但仍然遵守发射器的换弹时间。
        int cost = data.get(GunProp.AMMO_COST_PER_SHOOT);
        if (data.ammo.get() < cost) data.ammo.set(cost);
        data.isEmpty.set(false);
        data.closeHammer.set(false);
        data.shootTimer.set(0);
        if (!data.canShoot(this)) return;
        if (airDefense()) {
            // IglaItem 的玩家发射流程忽略显式方向并额外抬高弹道。
            // 士兵直接发射同一种游戏飞弹，保留其原生追踪、碰撞、伤害和诱饵判定。
            var missile = new IglaMissileEntity(this, server, data.get(GunProp.DAMAGE).floatValue(),
                    data.get(GunProp.EXPLOSION_DAMAGE).floatValue(), data.get(GunProp.EXPLOSION_RADIUS).floatValue());
            missile.setPos(origin.x, origin.y, origin.z);
            missile.setTargetUuid(hull.getUUID().toString());
            missile.setLife(data.get(GunProp.PROJECTILE_LIFE));
            missile.shoot(direction.x, direction.y, direction.z, LauncherGoal.AIR_LAUNCH_SPEED, 0.0F);
            if (!server.addFreshEntity(missile)) return;
            data.ammo.set(data.ammo.get() - cost);
            data.item.playFireSounds(data, this, true);
            data.save();
            server.sendParticles(ParticleTypes.CLOUD, origin.x, origin.y, origin.z, 12, 0.18, 0.18, 0.18, 0.02);
        } else {
            data.shoot(new ShootParameters(this, this, server, origin, direction, data, 1.0, true, null, null));
        }
        reloadUntil = now + Math.max(1, data.get(GunProp.EMPTY_RELOAD_TIME));
        if (natoAntiTank()) getEntityData().set(RELOAD_END, reloadUntil);
        launcherSound(data.get(GunProp.SOUND_INFO).getReloadEmpty());
    }

    @Override public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        tag.putInt(RELOAD_TICKS, (int) Math.max(0, reloadUntil - level().getGameTime()));
        if (blastKilled()) tag.putBoolean(BLAST_DEATH_TAG, true);
    }

    @Override public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        getEntityData().set(BLAST_DEATH, tag.getBoolean(BLAST_DEATH_TAG));
        reloadUntil = level().getGameTime() + Mth.clamp(tag.getInt(RELOAD_TICKS), 0, 1200);
        if (!level().isClientSide && natoAntiTank()) getEntityData().set(RELOAD_END, reloadUntil);
    }
}

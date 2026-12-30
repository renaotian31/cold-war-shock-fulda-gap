package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.value.AttachmentType;
import com.atsuishio.superbwarfare.item.gun.sniper.SvdItem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

public final class SovietSniper extends Rifleman {
    static final String GUN_ID = "superbwarfare:svd";
    private static final ResourceLocation SVD = new ResourceLocation(GUN_ID);
    // 卓越前线 SVD 的 Scope2 对应原装 PSO-1 分划，不是通用狙击镜 Scope3。
    private static final int PSO_1 = 2;
    private static final EntityDataAccessor<Boolean> AIMING =
            SynchedEntityData.defineId(SovietSniper.class, EntityDataSerializers.BOOLEAN);
    private ItemStack rangeReference;

    SovietSniper(EntityType<? extends Rifleman> type, Level level) {
        super(type, level);
    }

    @Override protected void m_8097_() {
        super.m_8097_();
        getEntityData().define(AIMING, false);
    }

    public static boolean hasPso(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof SvdItem && stack.hasTag()
                && stack.getTag().getCompound("Attachments").getInt(AttachmentType.SCOPE.getAttachmentName()) == PSO_1;
    }

    public static boolean isIssuedPso(ItemStack stack) {
        return stack != null && hasPso(stack) && stack.getTag().getBoolean("HywIntrinsicItem");
    }

    public boolean shouldShowAimPose() { return getEntityData().get(AIMING); }
    @Override public boolean usesExternalCompatAttack() { return true; }
    @Override protected boolean isAssignedGun(ItemStack stack) { return hasPso(stack); }

    @Override protected void setDefaultWeapon() {
        m_8061_(EquipmentSlot.MAINHAND, createFallbackTaczMainhand());
    }

    @Override protected ItemStack createFallbackTaczMainhand() {
        if (level().isClientSide || UnitDisarm.lostMainhand(this)) return ItemStack.EMPTY;
        if (!(ForgeRegistries.ITEMS.getValue(SVD) instanceof SvdItem item)) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        GunData gun = GunData.from(stack);
        gun.initialize();
        gun.attachment.set(AttachmentType.SCOPE, PSO_1);
        gun.attachment.set(AttachmentType.MAGAZINE, 1);
        gun.ammo.set(gun.get(GunProp.MAGAZINE));
        gun.save();
        return hasPso(stack) ? stack : ItemStack.EMPTY;
    }

    @Override public void m_8119_() {
        super.m_8119_();
        if (level().isClientSide) return;
        ItemStack held = getMainHandItem();
        boolean active = isAlive() && !isArmyRecallFrozen() && isAssignedGun(held);
        LivingEntity target = active ? getHywTarget() : null;
        getEntityData().set(AIMING, target != null && target.isAlive());
        if (active) InfantryGun.tick(this, held);
    }

    @Override public boolean tryStartExternalCompatAttack(LivingEntity target) {
        return InfantryGun.fire(this, target, true);
    }

    @Override public float getAttackReach() {
        if (!isAssignedGun(getMainHandItem())) return super.getAttackReach();
        if (rangeReference == null || rangeReference.isEmpty()) {
            rangeReference = TaczIntegration.createGunItemStack(AKM, 0, false);
        }
        return applyGlobalRangedAttackRangeMultiplier(TaczIntegration.getAttackReach(rangeReference)) + 10.0F;
    }

    @Override public boolean canFireAtTarget(LivingEntity target) {
        return isTargetWithinAttackRange(target) && super.canFireAtTarget(target);
    }
}

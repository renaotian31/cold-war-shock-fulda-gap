package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

/** 由百年战争负责下令和选目标，由卓越前线负责 M60 的射击。 */
public final class MachineGunner extends CommandableGunner {
    private static final ResourceLocation M60 = new ResourceLocation("superbwarfare", "m_60");
    private static final EntityDataAccessor<Boolean> SHOW_AIM_POSE =
            SynchedEntityData.defineId(MachineGunner.class, EntityDataSerializers.BOOLEAN);

    public static boolean isM60Stack(ItemStack stack) {
        return !stack.isEmpty() && M60.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public MachineGunner(EntityType<? extends MachineGunner> type, Level level) {
        super(type, level);
    }

    @Override
    protected void m_8097_() {
        super.m_8097_();
        getEntityData().define(SHOW_AIM_POSE, false);
    }

    public boolean shouldShowAimPose() {
        return getEntityData().get(SHOW_AIM_POSE) && isM60Stack(getMainHandItem());
    }

    @Override public Item getScrollType() {
        return (GeneratedMod.isDesertGunner(getType())
                ? GeneratedMod.DESERT_MACHINE_GUNNER_ORDER : GeneratedMod.MACHINE_GUNNER_ORDER).get();
    }
    @Override public boolean usesExternalCompatAttack() { return true; }
    @Override public float getAttackReach() { return applyGlobalRangedAttackRangeMultiplier(36.0F); }

    @Override
    protected boolean isAssignedGun(ItemStack stack) {
        return isM60Stack(stack);
    }

    @Override
    protected void setDefaultWeapon() {
        m_8061_(EquipmentSlot.MAINHAND, createFallbackTaczMainhand());
    }

    @Override
    protected ItemStack createFallbackTaczMainhand() {
        if (UnitDisarm.lostMainhand(this)) return ItemStack.EMPTY;
        Item item = ForgeRegistries.ITEMS.getValue(M60);
        if (item == null || level().isClientSide) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (!isAssignedGun(stack)) return ItemStack.EMPTY;
        GunData gun = GunData.from(stack);
        gun.initialize();
        gun.ammo.set(gun.get(GunProp.MAGAZINE));
        gun.save();
        return stack;
    }

    @Override
    public void m_8119_() {
        super.m_8119_();
        if (level().isClientSide) return;
        ItemStack held = getMainHandItem();
        boolean active = isAlive() && !isArmyRecallFrozen() && isAssignedGun(held);
        LivingEntity target = active ? getHywTarget() : null;
        getEntityData().set(SHOW_AIM_POSE, target != null && target.isAlive());
        if (active) InfantryGun.tick(this, held);
    }

    @Override
    public boolean tryStartExternalCompatAttack(LivingEntity target) {
        return InfantryGun.fire(this, target, false);
    }
}

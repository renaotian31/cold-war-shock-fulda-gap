package cn.blockforge.generated.commandablegunners;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

public class Rifleman extends CommandableGunner {
    protected static final String M16A4 = "tacz:m16a4";

    public Rifleman(EntityType<? extends Rifleman> type, Level level) {
        super(type, level);
    }

    // TaCZ 默认枪包中 AKM 的内部编号是 ak47。
    protected static final String AKM = "tacz:ak47";
    private static final String RPK = "tacz:rpk";

    private boolean usesRpk() {
        return getType() == GeneratedMod.SOVIET_MACHINE_GUNNER.get()
                || getType() == GeneratedMod.SOVIET_SUMMER_MACHINE_GUNNER.get();
    }

    @Override protected String getDefaultGunId() {
        var spec = GeneratedMod.warsawInfantry(getType());
        if (spec != null) return spec.gun;
        if (usesRpk()) return RPK;
        if (getType() == GeneratedMod.SOVIET.get() || getType() == GeneratedMod.SOVIET_SUMMER_RIFLEMAN.get()
                || getType() == GeneratedMod.SOVIET_MEDIC.get() || getType() == GeneratedMod.SOVIET_SUMMER_MEDIC.get()) return AKM;
        return M16A4;
    }
    @Override protected int getDefaultAmmoCount() {
        var spec = GeneratedMod.warsawInfantry(getType());
        return spec != null ? spec.ammo : usesRpk() ? 40 : 30;
    }
    @Override public Item getScrollType() {
        var spec = GeneratedMod.warsawInfantry(getType());
        if (spec != null) return spec.order.get();
        if (getType() == GeneratedMod.US_MEDIC.get()) return GeneratedMod.US_MEDIC_ORDER.get();
        if (getType() == GeneratedMod.US_DESERT_MEDIC.get()) return GeneratedMod.US_DESERT_MEDIC_ORDER.get();
        if (getType() == GeneratedMod.SOVIET_SUMMER_RIFLEMAN.get()) return GeneratedMod.SOVIET_SUMMER_RIFLEMAN_ORDER.get();
        if (getType() == GeneratedMod.SOVIET_SUMMER_MACHINE_GUNNER.get()) return GeneratedMod.SOVIET_SUMMER_MACHINE_GUNNER_ORDER.get();
        if (getType() == GeneratedMod.SOVIET_MEDIC.get()) return GeneratedMod.SOVIET_MEDIC_ORDER.get();
        if (getType() == GeneratedMod.SOVIET_SUMMER_MEDIC.get()) return GeneratedMod.SOVIET_SUMMER_MEDIC_ORDER.get();
        if (getType() == GeneratedMod.SOVIET.get()) return GeneratedMod.SOVIET_ORDER.get();
        if (getType() == GeneratedMod.SOVIET_MACHINE_GUNNER.get()) return GeneratedMod.SOVIET_MACHINE_GUNNER_ORDER.get();
        return (GeneratedMod.isDesertGunner(getType()) ? GeneratedMod.DESERT_RIFLEMAN_ORDER : GeneratedMod.ORDER).get();
    }

    @Override
    protected boolean isAssignedGun(ItemStack stack) {
        // TaCZ 的多种枪共用物品类型，具体型号由 GunId 决定。
        return TaczIntegration.isGunItem(stack) && stack.hasTag()
                && getDefaultGunId().equals(stack.getTag().getString("GunId"));
    }

    @Override
    protected ItemStack createFallbackTaczMainhand() {
        if (UnitDisarm.lostMainhand(this)) return ItemStack.EMPTY;
        ItemStack gun = TaczIntegration.createGunItemStack(getDefaultGunId(), getDefaultAmmoCount(), isDefaultGunAmmoInBarrel());
        return isAssignedGun(gun) ? gun : ItemStack.EMPTY;
    }

    @Override
    public boolean tryStartExternalCompatAttack(LivingEntity target) {
        // 其他模组或指令绕过正常换装时，也不能用别的武器开火。
        if (!isAssignedGun(getMainHandItem()) || !SquadCombat.canFight(this) || !canFireAtTarget(target)) {
            setAttackCoolDown(10);
            return true;
        }
        return super.tryStartExternalCompatAttack(target);
    }

    // 百年战争发行版的 readAdditionalSaveData，读档和回收后重新部署都会经过这里。
    @Override
    public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        if (level().isClientSide) return;

        ItemStack issued = getIntrinsicEquipment(EquipmentSlot.MAINHAND);
        if (!issued.isEmpty() && !isAssignedGun(issued)) {
            ItemStack replacement = createFallbackTaczMainhand();
            if (replacement.isEmpty()) return;
            setIntrinsicEquipment(EquipmentSlot.MAINHAND, replacement);
            // 只更新自带武器，不覆盖玩家交给士兵的物品。
            if (isIntrinsicEquipmentStack(getMainHandItem())) {
                m_8061_(EquipmentSlot.MAINHAND, getIntrinsicEquipment(EquipmentSlot.MAINHAND));
                resetTaczAttackState();
            }
        }
    }
}

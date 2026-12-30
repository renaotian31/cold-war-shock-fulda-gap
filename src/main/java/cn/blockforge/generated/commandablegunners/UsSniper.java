package cn.blockforge.generated.commandablegunners;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import ydmsama.hundred_years_war.main.entity.utils.json.EquipmentOption;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

import java.util.Map;

public final class UsSniper extends Rifleman {
    private static final String M700 = "tacz:m700";
    private static final String CONTENDER = "tacz:scope_contender";
    private static final float RANGE_BONUS = 10.0F;
    private static final EquipmentOption SCOPED_M700 = new EquipmentOption() {
        @Override public String getId() { return M700; }
        @Override public int getAmmoCount() { return 5; }
        @Override public boolean isAmmoInBarrel() { return true; }
        @Override public String getFireMode() { return "SEMI"; }
        @Override public Map<String, String> getAttachments() { return Map.of("scope", CONTENDER); }
    };

    // 只用于读取默认步枪的射程；不放入任何装备槽，也不随单位存档。
    private ItemStack rangeReference;

    public UsSniper(EntityType<? extends UsSniper> type, Level level) {
        super(type, level);
    }

    @Override protected String getDefaultGunId() { return M700; }

    @Override public Item getScrollType() {
        return (getType() == GeneratedMod.US_DESERT_SNIPER.get()
                ? GeneratedMod.US_DESERT_SNIPER_ORDER : GeneratedMod.US_SNIPER_ORDER).get();
    }

    @Override protected void setDefaultWeapon() {
        m_8061_(EquipmentSlot.MAINHAND, createFallbackTaczMainhand());
    }

    @Override protected ItemStack createFallbackTaczMainhand() {
        if (UnitDisarm.lostMainhand(this)) return ItemStack.EMPTY;
        ItemStack gun = TaczIntegration.createGunItemStack(SCOPED_M700);
        return isAssignedGun(gun) ? gun : ItemStack.EMPTY;
    }

    @Override protected boolean isAssignedGun(ItemStack stack) {
        // TaCZ 把已安装的瞄具写成完整物品；招募时检验实际装好的瞄具，而不只检查枪名。
        return super.isAssignedGun(stack) && CONTENDER.equals(stack.getTag()
                .getCompound("AttachmentSCOPE").getCompound("tag").getString("AttachmentId"));
    }

    @Override public float getAttackReach() {
        if (!isAssignedGun(getMainHandItem())) return super.getAttackReach();
        if (rangeReference == null || rangeReference.isEmpty()) {
            rangeReference = TaczIntegration.createGunItemStack(M16A4, 0, false);
        }
        // 和步枪兵共用 TaCZ 射程读取及百年战争的倍率，最后再加固定的 10 格。
        return applyGlobalRangedAttackRangeMultiplier(TaczIntegration.getAttackReach(rangeReference)) + RANGE_BONUS;
    }

    @Override public boolean canFireAtTarget(LivingEntity target) {
        return isTargetWithinAttackRange(target) && super.canFireAtTarget(target);
    }
}

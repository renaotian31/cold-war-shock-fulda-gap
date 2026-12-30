package cn.blockforge.generated.commandablegunners;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingEvent;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.List;

final class MedicalPack extends PasgtArmor {
    static final String US_ID = "us_medical_pack";
    static final String SOVIET_ID = "soviet_medical_pack";
    private static final Type EQUIPMENT_TYPE = Type.LEGGINGS;
    private final String id;
    private static final double RADIUS = 5.0D;
    private static final int PULSE_INTERVAL = 20;
    private static final int HEALING_AMPLIFIER = 1; // 效果等级从 0 开始：1 是瞬间治疗 II。

    private static final ArmorMaterial FABRIC = new ArmorMaterial() {
        @Override public int getDurabilityForType(Type type) { return 0; }
        @Override public int getDefenseForType(Type type) { return 0; }
        @Override public float getToughness() { return 0F; }
        @Override public float getKnockbackResistance() { return 0F; }
        @Override public int getEnchantmentValue() { return 0; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
        @Override public String getName() { return GeneratedMod.MOD_ID + ":medical_pack"; }
    };

    MedicalPack() {
        this(US_ID);
    }

    private MedicalPack(String id) {
        // DeferredRegister 通过无参构造注册美军包；苏军包由同一类的专用工厂创建。
        super(FABRIC, EQUIPMENT_TYPE, id);
        this.id = id;
    }

    static MedicalPack soviet() {
        return new MedicalPack(SOVIET_ID);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.commandable_gunners." + id, (int) RADIUS)
                .withStyle(ChatFormatting.GRAY));
    }

    static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity wearer = event.getEntity();
        if (wearer.level().isClientSide || (wearer.tickCount + wearer.getId()) % PULSE_INTERVAL != 0
                || !isMedicalPack(wearer.getItemBySlot(EQUIPMENT_TYPE.getSlot()))
                || !wearer.isAlive() || wearer.isSpectator()
                || (wearer instanceof BaseCombatEntity unit && unit.isArmyRecallFrozen())) return;

        for (BaseCombatEntity ally : wearer.level().getEntitiesOfClass(BaseCombatEntity.class,
                wearer.getBoundingBox().inflate(RADIUS), unit -> unit != wearer && unit.isAlive()
                        && !unit.isArmyRecallFrozen() && unit.getHealth() < unit.getMaxHealth()
                        && !unit.isInvertedHealAndHarm() && wearer.distanceToSqr(unit) <= RADIUS * RADIUS
                        && isAlly(wearer, unit))) {
            MobEffects.HEAL.applyInstantenousEffect(wearer, wearer, ally, HEALING_AMPLIFIER, 1.0D);
        }
    }

    private static boolean isMedicalPack(ItemStack stack) {
        return stack.is(GeneratedMod.US_MEDICAL_PACK.get()) || stack.is(GeneratedMod.SOVIET_MEDICAL_PACK.get());
    }

    private static boolean isAlly(LivingEntity wearer, BaseCombatEntity unit) {
        if (ServerRelationHelper.hasSameRelationOwner(wearer, unit)) return true;
        return !ServerRelationHelper.isEnemyRelation(wearer, unit)
                && (wearer.isAlliedTo(unit) || ServerRelationHelper.isControlRelation(wearer, unit)
                    || (ServerRelationHelper.isFriendlyRelation(wearer, unit)
                        && !ServerRelationHelper.isEnemyRelation(unit, wearer)));
    }
}

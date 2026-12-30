package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.PasgtArmorModel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

class PasgtArmor extends ArmorItem {
    private static final ArmorMaterial MATERIAL = new ArmorMaterial() {
        @Override public int getDurabilityForType(Type type) {
            return switch (type) {
                case HELMET -> 260;
                case CHESTPLATE -> 320;
                case LEGGINGS -> 300;
                case BOOTS -> 240;
            };
        }

        @Override public int getDefenseForType(Type type) {
            return switch (type) {
                case HELMET -> 2;
                case CHESTPLATE -> 7;
                case LEGGINGS -> 5;
                case BOOTS -> 2;
            };
        }

        @Override public float getToughness() { return 1F; }
        @Override public float getKnockbackResistance() { return 0F; }
        @Override public int getEnchantmentValue() { return 11; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(Items.LEATHER); }
        @Override public String getName() { return "pasgt"; }
    };

    private final String modelId;

    PasgtArmor(Type type, String modelId) {
        this(MATERIAL, type, modelId);
    }

    PasgtArmor(ArmorMaterial material, Type type, String modelId) {
        super(material, type, new Properties().stacksTo(1));
        this.modelId = modelId;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        // Item 的构造器会在 modelId 初始化之前注册客户端扩展，因此这里延迟取值。
        consumer.accept(PasgtArmorModel.extension(() -> modelId));
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return GeneratedMod.MOD_ID + ":textures/models/armor/" + modelId + ".png";
    }
}

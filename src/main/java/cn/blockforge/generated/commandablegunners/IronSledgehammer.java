package cn.blockforge.generated.commandablegunners;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class IronSledgehammer {
    private IronSledgehammer() {}

    // 只在原来已经识别破墙锤的入口把两种物品视为等价。
    public static boolean matchesCrusher(ItemStack stack, Item crusher) {
        return stack.is(crusher) || stack.is(GeneratedMod.IRON_SLEDGEHAMMER.get());
    }
}

package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class HelipadItem extends WallItem {
    public final int side;

    HelipadItem(int side) {
        super(new Properties(), WallSize.SIEGE_WORKSHOP, side == Helipad.WARSAW ? Helipad.WARSAW_TYPE : Helipad.NATO_TYPE);
        this.side = side;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.commandable_gunners.helipad").withStyle(ChatFormatting.GRAY));
    }
}

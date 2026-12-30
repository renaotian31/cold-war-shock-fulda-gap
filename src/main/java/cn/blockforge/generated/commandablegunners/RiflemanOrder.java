package cn.blockforge.generated.commandablegunners;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import ydmsama.hundred_years_war.main.item.BaseScrollItem;

import java.util.function.Supplier;

/** 兼容百年战争回收士兵时使用的卷轴类型和存档格式。 */
public final class RiflemanOrder<T extends CommandableGunner> extends BaseScrollItem<T> {
    public RiflemanOrder(Supplier<EntityType<T>> type) {
        super(new Item.Properties().stacksTo(1), type, 0);
    }

    // 原模组发行版中的 Item.use。回收卷轴必须走原来的恢复流程，不能重新发枪。
    @Override
    public InteractionResultHolder<ItemStack> m_7203_(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.hasTag() && stack.getTag().contains("EntityData", Tag.TAG_COMPOUND)) {
            return super.m_7203_(level, player, hand);
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        BlockPos ground = hit.getBlockPos();
        BlockPos pos = ground.above();
        if (hit.getDirection() != Direction.UP || !level.mayInteract(player, ground)
                || !player.mayUseItemAt(pos, Direction.UP, stack)
                || !level.getWorldBorder().isWithinBounds(pos) || level.isOutsideBuildHeight(pos.above())
                || !level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) {
            return fail(player, stack, "message.commandable_gunners.space");
        }
        T unit = getEntityType().create(level);
        if (unit == null) return fail(player, stack, "spawn");
        unit.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player.getYRot(), 0.0F);
        if (!level.noCollision(unit, unit.getBoundingBox()) || level.containsAnyLiquid(unit.getBoundingBox())
                || !level.getEntities(unit, unit.getBoundingBox(), e -> e.isAlive() && e.isPickable()).isEmpty()) {
            return fail(player, stack, "message.commandable_gunners.space");
        }
        String orderKey = stack.getDescriptionId();
        if (!unit.enlist(player, pos)) return fail(player, stack, orderKey + ".gun");
        if (!level.addFreshEntity(unit)) return fail(player, stack, "message.commandable_gunners.spawn");
        if (!player.getAbilities().instabuild) stack.shrink(1);
        SquadRecruitment.feedback(player, orderKey + ".summoned");
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> fail(Player player, ItemStack stack, String messageKey) {
        player.displayClientMessage(Component.translatable(messageKey)
                .withStyle(ChatFormatting.RED), true);
        return InteractionResultHolder.fail(stack);
    }
}

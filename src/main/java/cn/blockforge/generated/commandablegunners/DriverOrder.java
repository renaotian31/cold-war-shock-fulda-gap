package cn.blockforge.generated.commandablegunners;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import ydmsama.hundred_years_war.main.item.BaseScrollItem;

import java.util.function.Supplier;

public final class DriverOrder extends BaseScrollItem<VehicleDriver> {
    public DriverOrder(Supplier<EntityType<VehicleDriver>> type) {
        super(new net.minecraft.world.item.Item.Properties().stacksTo(1), type, 0);
    }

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
        VehicleDriver unit = getEntityType().create(level);
        if (unit == null) return fail(player, stack, "message.commandable_gunners.spawn");
        unit.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player.getYRot(), 0.0F);
        if (!level.noCollision(unit, unit.getBoundingBox()) || level.containsAnyLiquid(unit.getBoundingBox())
                || !level.getEntities(unit, unit.getBoundingBox(), e -> e.isAlive() && e.isPickable()).isEmpty()) {
            return fail(player, stack, "message.commandable_gunners.space");
        }
        unit.enlist(player, pos);
        if (!level.addFreshEntity(unit)) return fail(player, stack, "message.commandable_gunners.spawn");
        SquadRecruitment.feedback(player, getDescriptionId() + ".summoned");
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> fail(Player player, ItemStack stack, String key) {
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
        return InteractionResultHolder.fail(stack);
    }
}

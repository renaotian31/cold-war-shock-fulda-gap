package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.VehicleCrew;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 开箱和写入部署器成功后才记录操作者，不按离载具最近的玩家猜归属。 */
@Pseudo
@Mixin(targets = {"com.atsuishio.superbwarfare.block.ContainerBlock",
        "com.atsuishio.superbwarfare.block.LuckyContainerBlock",
        "com.atsuishio.superbwarfare.block.VehicleDeployerBlock"}, remap = false)
abstract class VehicleDeploymentMixin {
    @Inject(method = "m_6227_", at = @At("RETURN"))
    private void cg$rememberOperator(BlockState state, Level level, BlockPos pos, Player player,
                                     InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (!level.isClientSide && cir.getReturnValue().consumesAction()) {
            VehicleCrew.remember(level.getBlockEntity(pos), player);
        }
    }
}

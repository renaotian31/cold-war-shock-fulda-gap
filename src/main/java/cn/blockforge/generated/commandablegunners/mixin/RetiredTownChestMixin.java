package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.TownCenterEntity;
import cn.blockforge.generated.entity_walls.TownResourceChestBlock;
import cn.blockforge.generated.entity_walls.UndeadFortressEntity;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 资源箱仍是生产、退款和存档使用的仓库，只停用玩家菜单。 */
@Mixin(value = TownResourceChestBlock.class, remap = false)
abstract class RetiredTownChestMixin {
    // 直接点方块：保留原来的客户端交互和服务端残块修复，不进入开箱分支。
    @Inject(method = "m_6227_", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/TownResourceChestBlockEntity;m_7525_(Lnet/minecraft/world/entity/player/Player;)Z"), cancellable = true)
    private void cg$skipBlockMenu(CallbackInfoReturnable<InteractionResult> cir) {
        cir.setReturnValue(InteractionResult.CONSUME);
    }

    // 直接点建筑：保留归属校验、绑定及旧存档迁移。交互视为已处理，避免触发开箱失败提示。
    @Mixin(value = TownCenterEntity.class, remap = false)
    abstract static class Town {
        @Inject(method = {"openResourceChestFor", "openStrongholdChest"}, at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/player/Player;m_5893_(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;"),
                cancellable = true, require = 2)
        private void cg$skipTownMenu(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(true);
        }
    }

    @Mixin(value = UndeadFortressEntity.class, remap = false)
    abstract static class Fortress {
        @Inject(method = {"openResourceChestFor", "openStrongholdChestFor"}, at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/player/Player;m_5893_(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;"),
                cancellable = true, require = 2)
        private void cg$skipFortressMenu(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(true);
        }
    }
}

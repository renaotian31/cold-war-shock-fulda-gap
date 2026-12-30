package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.SpecialEventManager;
import cn.blockforge.generated.entity_walls.SpecialEventTable;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SpecialEventManager.class, remap = false)
abstract class SpecialEventMixin {
    // 同时关闭每日抽签、延迟剧情和选项结算，不只是拦截弹窗。
    @Inject(method = {"onNewDay", "onLevelTick", "openNotice", "handleChoice"}, at = @At("HEAD"), cancellable = true)
    private static void cg$stopStoryEvents(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = {"forceFire", "handlerAvailable",
            "openDialogue(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Ljava/util/UUID;Ljava/lang/String;)Z"},
            at = @At("HEAD"), cancellable = true)
    private static void cg$rejectStoryEvents(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "handlerIds", at = @At("HEAD"), cancellable = true)
    private static void cg$emptyHandlers(CallbackInfoReturnable<List<String>> cir) {
        cir.setReturnValue(List.of());
    }

    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private static void cg$skipDraw(CallbackInfoReturnable<SpecialEventTable.Row> cir) {
        cir.setReturnValue(null);
    }

    // 即使旧配置重新启用了某一行，也不恢复剧情。炮击剧情等独立入口也查这张表。
    @Mixin(value = SpecialEventTable.class, remap = false)
    abstract static class Table {
        @Inject(method = "rows", at = @At("HEAD"), cancellable = true)
        private static void cg$emptyRows(CallbackInfoReturnable<List<SpecialEventTable.Row>> cir) {
            cir.setReturnValue(List.of());
        }

        @Inject(method = "byId", at = @At("HEAD"), cancellable = true)
        private static void cg$noStoryEvent(CallbackInfoReturnable<SpecialEventTable.Row> cir) {
            cir.setReturnValue(null);
        }
    }
}

package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.InfantryTrainingPolicy;
import cn.blockforge.generated.entity_walls.PolicyEventManager;
import java.util.List;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PolicyEventManager.class, remap = false)
abstract class PolicyEventMixin {
    // 不再生成事件、结算奖励或执行旧存档里的限时事件政策。
    @Inject(method = {"registerCapital", "registerFirstBarracks", "creditMineGold", "tryOpen", "onNewDay",
            "onLevelTick", "settleTownStrangers", "settleInfantryTrainingPolicy", "settleLaborPolicy"},
            at = @At("HEAD"), cancellable = true)
    private static void cg$skipPolicyEvents(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = {"managementTaskRows", "managementInfoRows"}, at = @At("HEAD"), cancellable = true)
    private static void cg$clearStoryTasks(CallbackInfoReturnable<List<String>> cir) {
        cir.setReturnValue(List.of());
    }

    @Inject(method = "applyCurrentInfantryPolicy", at = @At("HEAD"), cancellable = true)
    private static void cg$removePolicyBonus(Mob mob, CallbackInfo ci) {
        InfantryTrainingPolicy.refresh(mob, 0);
        ci.cancel();
    }

    @Inject(method = {"isWorkerLocked", "slaveryActive"}, at = @At("HEAD"), cancellable = true)
    private static void cg$unlockWorkers(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}

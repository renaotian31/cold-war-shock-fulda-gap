package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.CinderellaVisitEvent;
import cn.blockforge.generated.entity_walls.JaePresence;
import cn.blockforge.generated.entity_walls.JointAnnihilationEvent;
import cn.blockforge.generated.entity_walls.LordDialogueManager;
import cn.blockforge.generated.entity_walls.LuciaEntity;
import cn.blockforge.generated.entity_walls.LuciaNightVisit;
import cn.blockforge.generated.entity_walls.LuciaSacrifice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 不经过每日抽奖入口的独立剧情。 */
final class StorySideEventsMixin {
    private StorySideEventsMixin() {}

    @Mixin(value = CinderellaVisitEvent.class, remap = false)
    abstract static class Visit {
        @Inject(method = {"forceFire", "reopen", "resetFor"}, at = @At("HEAD"), cancellable = true)
        private static void cg$disableVisit(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(false);
        }

        @Inject(method = "retryDaysLeft", at = @At("HEAD"), cancellable = true)
        private static void cg$hideOldVisitTask(CallbackInfoReturnable<Long> cir) {
            cir.setReturnValue(0L);
        }
    }

    @Mixin(value = JointAnnihilationEvent.class, remap = false)
    abstract static class Joint {
        // 阻止旧存档里尚未出发的联军开战，不改地图上既有的建筑和单位。
        @Inject(method = "onServerTick", at = @At("HEAD"), cancellable = true)
        private static void cg$stopCampaign(CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(value = LordDialogueManager.class, remap = false)
    abstract static class Lords {
        @Inject(method = {"queueDialogue(Lnet/minecraft/server/MinecraftServer;Ljava/util/UUID;Lcn/blockforge/generated/entity_walls/LordDialogueManager$Lord;ZLcn/blockforge/generated/entity_walls/RaiderSubtype;Z)V",
                "queueKatherineArrival", "pushPendingDialogue", "handleChoice"}, at = @At("HEAD"), cancellable = true)
        private static void cg$stopLordStory(CallbackInfo ci) {
            ci.cancel();
        }

        @Inject(method = "launchGuddyArtilleryNow", at = @At("HEAD"), cancellable = true)
        private static void cg$disableArtilleryStory(CallbackInfoReturnable<LordDialogueManager.GuddyArtilleryResult> cir) {
            cir.setReturnValue(LordDialogueManager.GuddyArtilleryResult.DISABLED);
        }
    }

    @Mixin(value = JaePresence.class, remap = false)
    abstract static class Jae {
        @Inject(method = "debugSpawnIntro", at = @At("HEAD"), cancellable = true)
        private static void cg$disableManualIntroduction(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(false);
        }

        @Inject(method = "spawnIntroJae", at = @At("HEAD"), cancellable = true)
        private static void cg$stopIntroduction(CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(value = LuciaEntity.class, remap = false)
    abstract static class Arrest {
        // 没有剧情选择后，战败直接走原有的战斗结算，不进入等待处置状态。
        @Redirect(method = "m_6667_(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/LuciaEntity;isArrested()Z"))
        private boolean cg$skipArrestStory(LuciaEntity lucia) {
            return true;
        }
    }

    @Mixin(value = LuciaNightVisit.class, remap = false)
    abstract static class NightVisit {
        @Inject(method = "spawnFor", at = @At("HEAD"), cancellable = true)
        private static void cg$skipNightVisit(CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(value = LuciaSacrifice.class, remap = false)
    abstract static class Sacrifice {
        @Inject(method = "canRescue", at = @At("HEAD"), cancellable = true)
        private static void cg$skipSacrifice(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(false);
        }
    }
}

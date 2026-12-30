package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.LuciaEntity;
import cn.blockforge.generated.entity_walls.ModNetwork;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModNetwork.class, remap = false)
abstract class AdvisorTutorialMixin {
    // 保留角色和战斗效果，仅跳过叙事用的对话与镜头。
    @Inject(method = {"sendAdvisorChapter", "sendKatherineSceneChunk", "sendKatherineSceneStart",
            "sendKatherineEggGreeting", "sendLuciaArrival", "sendJaeArrival", "sendCinderellaArrival",
            "sendSnackArrival", "sendJaeDialogueTo", "sendUndeadOmenTo", "sendDominationTauntTo",
            "sendLuciaArrestPromptTo"}, at = @At("HEAD"), cancellable = true)
    private static void cg$skipStoryPresentation(CallbackInfo ci) {
        ci.cancel();
    }

    // 原先要等玩家关闭出生剧情才继续；跳过时沿用同一确认逻辑。
    @Inject(method = "sendLuciaBirthPromptTo", at = @At("HEAD"), cancellable = true)
    private static void cg$finishBirthWithoutPrompt(ServerPlayer player, int id, CallbackInfo ci) {
        ci.cancel();
        LuciaEntity.onBirthPromptClosed(player, id);
    }
}

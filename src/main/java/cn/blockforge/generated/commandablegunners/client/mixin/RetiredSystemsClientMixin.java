package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.entity_walls.AltarUpgrades;
import cn.blockforge.generated.entity_walls.client.AltarMenuClient;
import cn.blockforge.generated.entity_walls.client.BlacksmithMenuClient;
import cn.blockforge.generated.entity_walls.client.ManagementBookScreen;
import cn.blockforge.generated.entity_walls.client.ResearchCenterMenuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ManagementBookScreen.class, remap = false)
abstract class RetiredSystemsClientMixin {
    @Shadow private int tab;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void cg$startOnDiplomacy(CallbackInfo ci) {
        tab = 2;
    }

    // 旧界面约定 0、1 是任务与信息，2、3 是外交与信件。跳过前两项但不变更原编号。
    @ModifyConstant(method = "drawTabs", constant = @Constant(intValue = 0, ordinal = 0),
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lcn/blockforge/generated/entity_walls/client/ManagementBookScreen;unreadLetters()I")))
    private int cg$firstDrawnTab(int original) {
        return 2;
    }

    @ModifyConstant(method = "m_6375_", constant = @Constant(intValue = 0, ordinal = 0),
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lcn/blockforge/generated/entity_walls/client/ManagementBookScreen;top()I")))
    private int cg$firstClickableTab(int original) {
        return 2;
    }

    @Mixin(value = {ResearchCenterMenuClient.class, BlacksmithMenuClient.class}, remap = false)
    abstract static class Sites {
        @Inject(method = {"applies", "handleClick"}, at = @At("HEAD"), cancellable = true)
        private static void cg$noResearchMenu(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(false);
        }

        @Inject(method = "render", at = @At("HEAD"), cancellable = true)
        private static void cg$noResearchIcons(CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(value = AltarMenuClient.class, remap = false)
    abstract static class Altar {
        // 只移除研发格，不影响召唤和建筑升级。
        @Redirect(method = {"render", "handleClick"}, at = @At(value = "FIELD", opcode = 178,
                target = "Lcn/blockforge/generated/entity_walls/AltarUpgrades;MENU:[Lcn/blockforge/generated/entity_walls/AltarUpgrades;"))
        private static AltarUpgrades[] cg$noAltarResearchIcons() {
            return new AltarUpgrades[0];
        }
    }
}

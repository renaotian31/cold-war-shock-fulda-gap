package cn.blockforge.generated.commandablegunners.client.mixin;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.config.ClientModConfig;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.ui.TextRtsHud;
import ydmsama.hundred_years_war.client.settlement.SettlementPixelDraw;

/** 只移除 RTS 操作说明区；选择状态、建筑菜单、受袭消息及声音不走这些入口。 */
@Mixin(value = TextRtsHud.class, remap = false)
abstract class RtsTipsMixin {
    @Inject(method = {"renderActions", "renderShortcuts", "renderControls"}, at = @At("HEAD"), cancellable = true)
    private static void cg$hideInstructions(GuiGraphics gui, List<Component> lines, CallbackInfo ci) {
        ci.cancel();
    }

    // 不让已经隐藏的提示区继续占用鼠标交互或布局位置。
    @Inject(method = "visibleActions", at = @At("HEAD"), cancellable = true)
    private static void cg$noActionBox(CallbackInfoReturnable<SettlementPixelDraw.Box> cir) {
        cir.setReturnValue(null);
    }

    @Mixin(value = ClientModConfig.class, remap = false)
    abstract static class KeyHints {
        @Inject(method = "shouldShowRtsKeyHints", at = @At("HEAD"), cancellable = true)
        private static void cg$hideKeyHints(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(false);
        }
    }

    @Mixin(value = Gui.class, remap = false)
    abstract static class CityHint {
        // 有些版本通过操作栏发送迁址引导；只匹配这些提示，不屏蔽整个消息栏。
        @Inject(method = {"m_93063_", "setOverlayMessage"}, at = @At("HEAD"), cancellable = true)
        private void cg$hideRelocation(Component message, boolean animate, CallbackInfo ci) {
            if (!Freecam.isEnabled() || message == null) return;
            String text = message.getString().toLowerCase(Locale.ROOT);
            if (text.contains("攻击") || text.contains("受袭") || text.contains("attack")) return;
            if (text.contains("转移城市中心") || text.contains("转移城镇中心") || text.contains("移动城市中心")
                    || text.contains("移动城镇中心") || text.contains("迁移城市中心") || text.contains("迁移城镇中心")
                    || text.contains("relocate town center") || text.contains("move town center")
                    || text.contains("move city center") || text.contains("relocate city center")) ci.cancel();
        }
    }
}

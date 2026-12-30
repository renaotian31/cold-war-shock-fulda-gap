package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.EnemyUnitPacket;
import cn.blockforge.generated.commandablegunners.RtsOrders;
import cn.blockforge.generated.commandablegunners.client.BarbedWireClient;
import cn.blockforge.generated.commandablegunners.client.RouteOverlay;
import cn.blockforge.generated.commandablegunners.client.RtsCardLayoutScreen;
import cn.blockforge.generated.commandablegunners.client.TacticalMapScreen;
import cn.blockforge.generated.commandablegunners.client.TrenchClient;
import cn.blockforge.generated.commandablegunners.client.SandbagWallClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;

/** 先于百年战争的 V 键炮击处理。未选中本模组士兵时不占用炮击键。 */
@Mixin(value = KeyboardHandler.class, priority = 1500, remap = false)
abstract class RtsKeysMixin {
    @Inject(method = {"m_90893_(JIIII)V", "keyPress(JIIII)V"}, at = @At("HEAD"), cancellable = true)
    private void commandableGunners$rts(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        if (key == GLFW.GLFW_KEY_ESCAPE && action == GLFW.GLFW_PRESS) {
            var mc = Minecraft.getInstance();
            if (mc.getWindow().getWindow() == window && (BarbedWireClient.cancel(mc) || SandbagWallClient.cancel(mc)
                    || TrenchClient.cancel(mc))) ci.cancel();
            return;
        }
        boolean ctrl = key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL;
        boolean transfer = key == GLFW.GLFW_KEY_L || key == GLFW.GLFW_KEY_U;
        boolean tab = key == GLFW.GLFW_KEY_TAB;
        boolean layout = key == GLFW.GLFW_KEY_F8;
        if ((!tab && !ctrl && key != GLFW.GLFW_KEY_V && !transfer && !layout) || action == GLFW.GLFW_RELEASE) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getWindow().getWindow() != window) return;
        if (layout) {
            if (action == GLFW.GLFW_PRESS && RtsCardLayoutScreen.open(mc)) ci.cancel();
            return;
        }
        boolean map = mc.screen instanceof TacticalMapScreen;
        if (mc.screen != null && !map) return;
        if (tab) {
            if (!map && !TacticalMapScreen.available(mc)) return;
            if (action == GLFW.GLFW_PRESS) {
                if (map) mc.screen.onClose();
                else mc.setScreen(new TacticalMapScreen(mc.level));
            }
            ci.cancel();
            return;
        }
        if (!Freecam.isEnabled() || Freecam.isPlayerControlEnabled()) return;
        if (transfer) {
            if (!RouteOverlay.recording()) return;
            if (action == GLFW.GLFW_PRESS) (key == GLFW.GLFW_KEY_L ? RtsOrders.Key.LOAD : RtsOrders.Key.UNLOAD).send();
            ci.cancel();
            return;
        }
        if (!ctrl && SelectionHandler.getInstance().getSelectedEntities().stream().noneMatch(EnemyUnitPacket::supports)) return;
        if (action == GLFW.GLFW_PRESS) (ctrl ? RtsOrders.Key.ROUTE : RtsOrders.Key.POSTURE).send();
        ci.cancel();
    }
}

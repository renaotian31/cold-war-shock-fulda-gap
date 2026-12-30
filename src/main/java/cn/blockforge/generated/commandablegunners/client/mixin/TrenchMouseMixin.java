package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.BarbedWireClient;
import cn.blockforge.generated.commandablegunners.client.SandbagWallClient;
import cn.blockforge.generated.commandablegunners.client.TrenchClient;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RtsBuildClientEvents.class, remap = false)
abstract class TrenchMouseMixin {
    @Shadow private static boolean buildButtonLeftDown;
    @Shadow private static boolean buildButtonPressConsumed;
    @Shadow private static boolean leftButtonDown;
    @Shadow private static boolean rightButtonDown;

    @Inject(method = "handleBuildButton(JII)Z", at = @At("HEAD"), cancellable = true)
    private static void cg$trenchButton(long window, int button, int action, CallbackInfoReturnable<Boolean> cir) {
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().getWindow()
                || !BarbedWireClient.mouse(mc, button, action) && !SandbagWallClient.mouse(mc, button, action)
                && !TrenchClient.mouse(mc, button, action)) return;
        // 按住时，原面板还会轮询鼠标。同步它的按键状态，不让它把这次按住当成又点了一次。
        boolean down = action != GLFW.GLFW_RELEASE;
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            buildButtonLeftDown = buildButtonPressConsumed = leftButtonDown = down;
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            rightButtonDown = down;
        }
        cir.setReturnValue(true);
    }
}

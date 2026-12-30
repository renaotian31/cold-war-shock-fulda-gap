package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.CoverClient;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 战术面板在 MouseHandler.onPress 之前分流实体鼠标事件。这里认领整次点击，
// 由同一个路由器扣住松键，避免和百年战争在 onPress 的开头争抢执行顺序。
@Mixin(value = RtsBuildClientEvents.class, priority = 1600, remap = false)
abstract class CoverMouseMixin {
    @Shadow private static boolean rightButtonDown;

    @Inject(method = "handleBuildButton(JII)Z", at = @At("HEAD"), cancellable = true)
    private static void cg$coverOrder(long window, int button, int action, CallbackInfoReturnable<Boolean> cir) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().getWindow() || !CoverClient.mouse(mc, action)) return;
        rightButtonDown = action != GLFW.GLFW_RELEASE;
        cir.setReturnValue(true);
    }
}

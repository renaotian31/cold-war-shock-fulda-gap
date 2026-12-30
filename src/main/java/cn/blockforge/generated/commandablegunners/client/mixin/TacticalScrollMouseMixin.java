package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.TacticalListScroll;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MouseHandler.class, priority = 1500, remap = false)
abstract class TacticalScrollMouseMixin {
    // 先于自由镜头读取滚轮；生产栏以外仍交给原来的镜头操作。
    @Inject(method = {"m_91526_(JDD)V", "onScroll(JDD)V"}, at = @At("HEAD"), cancellable = true)
    private void cg$scrollList(long window, double horizontal, double vertical, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (window == mc.getWindow().getWindow() && TacticalListScroll.wheel(mc, vertical)) ci.cancel();
    }
}

package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.entity_walls.client.RtsProductionBar;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RtsProductionBar.class, remap = false)
abstract class ManagementShortcutMixin {
    // 图标、悬停提示和左键点击共用此判断；只隐藏快捷入口，不改任务或科技逻辑。
    @Inject(method = "isManagementVisible", at = @At("HEAD"), cancellable = true)
    private static void cg$hideManagementShortcut(Minecraft mc, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}

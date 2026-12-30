package cn.blockforge.generated.commandablegunners.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 前线战斗包可选；取消载具调试默认的 F6，仍可用其他键位手动打开。 */
@Pseudo
@Mixin(targets = "frontline.combat.fcp.client.debug.VehicleDebugRenderer", remap = false)
abstract class FcpVehicleDebugKeyMixin {
    @Shadow @Final public static KeyMapping TOGGLE_KEY;
    @Shadow public static boolean enabled;

    @ModifyConstant(method = "<clinit>", constant = @Constant(intValue = GLFW.GLFW_KEY_F6), require = 0)
    private static int commandableGunners$leaveDebugUnbound(int original) {
        return InputConstants.UNKNOWN.getValue();
    }

    @Inject(method = "onClientTick(Lnet/minecraftforge/event/TickEvent$ClientTickEvent;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void commandableGunners$clearSavedDebugKey(TickEvent.ClientTickEvent event, CallbackInfo ci) {
        if (!TOGGLE_KEY.getKey().equals(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F6))) return;
        // 旧设置可能仍把 F6 绑定给调试键；先清掉已排队的按键，再更新这一个绑定。
        while (TOGGLE_KEY.consumeClick()) {
            // consumeClick 每次只移除一次按键。
        }
        TOGGLE_KEY.setDown(false);
        TOGGLE_KEY.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
        enabled = false;
        ci.cancel();
    }
}

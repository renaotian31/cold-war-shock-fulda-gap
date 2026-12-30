package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.FormationRules;
import cn.blockforge.generated.commandablegunners.VehicleClearance;
import cn.blockforge.generated.commandablegunners.VehicleFormation;
import cn.blockforge.generated.commandablegunners.client.CoverClient;
import cn.blockforge.generated.commandablegunners.client.VehicleArrows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import org.lwjgl.glfw.GLFW;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.freecam.formation.FormationDragHandler;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.DraggedFormationLayout;

@Mixin(value = FormationDragHandler.class, remap = false)
abstract class VehicleFormationDragMixin {
    @Shadow private static List<BaseCombatEntity> getSelectedCombatEntities() { throw new AssertionError(); }

    @Inject(method = "begin", at = @At("HEAD"), cancellable = true)
    private static void cg$begin(CallbackInfoReturnable<Boolean> ci) {
        // 先让掩体蓝标认领，避免同一次右键既派兵进掩体又派车移动。
        if (CoverClient.mouse(Minecraft.getInstance(), GLFW.GLFW_PRESS)) {
            ci.setReturnValue(true);
            return;
        }
        FormationDragHandler.cancel();
        if (VehicleArrows.begin()) ci.setReturnValue(true);
        else if (!FormationRules.allows(getSelectedCombatEntities())) ci.setReturnValue(false);
    }

    // 确认载具预览后不再发送原来的普通移动命令；短按仍按原流程处理。
    @Inject(method = "finish()Z", at = @At("HEAD"), cancellable = true)
    private static void cg$finish(CallbackInfoReturnable<Boolean> ci) {
        if (CoverClient.mouse(Minecraft.getInstance(), GLFW.GLFW_RELEASE) || VehicleArrows.finish()) ci.setReturnValue(true);
    }

    // 纯步兵仍沿用原本的拖拽排法，但车身占据的位置不再显示可用虚影。
    @Inject(method = "isSafe", at = @At("RETURN"), cancellable = true)
    private static void cg$checkFootGhost(ClientLevel level, BaseCombatEntity unit, DraggedFormationLayout.Slot slot,
                                          double y, CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ() || !VehicleFormation.foot(unit)) return;
        double width = Math.max(.1, slot.width() * .5);
        var space = new AABB(slot.x() - width, y, slot.z() - width, slot.x() + width, y + slot.height(), slot.z() + width);
        if (!VehicleClearance.clear(level, space)) ci.setReturnValue(false);
    }

    @Inject(method = "cancel()V", at = @At("TAIL"))
    private static void cg$clearVehiclePreview(CallbackInfo ci) {
        VehicleArrows.clear();
    }
}

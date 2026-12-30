package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.FormationRules;
import cn.blockforge.generated.commandablegunners.VehicleClearance;
import cn.blockforge.generated.commandablegunners.VehicleFormation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.FormationManager;
import ydmsama.hundred_years_war.main.entity.utils.DraggedFormationLayout;

@Mixin(value = FormationManager.class, remap = false)
abstract class FormationRulesMixin {
    @Inject(method = {"formAtSelectionDensityCenter", "formAtCurrentCenter"}, at = @At("HEAD"), cancellable = true)
    private static void cg$group(List<BaseCombatEntity> units, String type, float yaw, CallbackInfo ci) {
        if (!FormationRules.allows(units)) ci.cancel();
    }

    @Inject(method = "createCombinedFormation", at = @At("HEAD"), cancellable = true)
    private static void cg$combine(List<BaseCombatEntity> units, float yaw, CallbackInfoReturnable<Boolean> ci) {
        if (!FormationRules.allows(units)) ci.setReturnValue(false);
    }

    @Inject(method = "createDraggedFormation(Ljava/util/List;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;I)V", at = @At("HEAD"), cancellable = true)
    private static void cg$drag(List<BaseCombatEntity> units, BlockPos start, BlockPos end, int spacing, CallbackInfo ci) {
        if (!FormationRules.allows(units)) ci.cancel();
    }

    @Inject(method = "createDraggedCombinedFormation", at = @At("HEAD"), cancellable = true)
    private static void cg$dragCombined(List<BaseCombatEntity> units, BlockPos start, BlockPos end, float yaw, CallbackInfo ci) {
        if (!FormationRules.allows(units)) ci.cancel();
    }

    @Inject(method = "findDraggedFormationSurface", at = @At("RETURN"), cancellable = true)
    private static void cg$checkFootDestination(Level level, BaseCombatEntity unit, DraggedFormationLayout.Slot slot,
                                                BlockPos intended, CallbackInfoReturnable<BlockPos> ci) {
        if (level == null || !VehicleFormation.foot(unit) || ci.getReturnValue() == null) return;
        var actual = ci.getReturnValue();
        double width = Math.max(.1, slot.width() * .5);
        double x = actual.getX() + .5, z = actual.getZ() + .5, y = actual.getY();
        var space = new AABB(x - width, y, z - width, x + width, y + slot.height(), z + width);
        // 原版找不到方块碰撞时仍会返回候选格；不能把被车辆占据的格子派给士兵。
        if (!VehicleClearance.clear(level, space)) ci.setReturnValue(unit.blockPosition());
    }
}

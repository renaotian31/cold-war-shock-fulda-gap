package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.EngineerUnit;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.GarrisonManager;
import cn.blockforge.generated.entity_walls.GarrisonRoster;
import cn.blockforge.generated.entity_walls.HywSelectionBridge;
import cn.blockforge.generated.entity_walls.ModNetwork;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import cn.blockforge.generated.entity_walls.client.RtsTowerCommandClientEvents;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RtsTowerCommandClientEvents.class, remap = false)
abstract class EngineerOrderClientMixin {
    @Shadow private static boolean attackTargeting;
    @Shadow private static boolean garrisonTargeting;
    @Shadow private static boolean bombardTargeting;
    @Shadow private static int skillAimMode;
    @Shadow private static boolean isShiftDownNow() { throw new AssertionError(); }
    @Shadow private static void announce(Entity site, int count, boolean queued) { throw new AssertionError(); }
    @Shadow private static List<LivingEntity> selectedSiteCrew(Entity site) { throw new AssertionError(); }
    @Shadow private static boolean isSelectableHywUnit(LivingEntity unit) { throw new AssertionError(); }

    @Redirect(method = {"canWorkAt", "selectedSiteWorkers"}, require = 2, at = @At(value = "INVOKE", target =
            "Lcn/blockforge/generated/entity_walls/client/RtsTowerCommandClientEvents;isSelectableHywUnit(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean cg$selectedEngineerCanWork(LivingEntity unit) {
        if (!(unit instanceof EngineerUnit engineer)) return isSelectableHywUnit(unit);
        var player = Minecraft.getInstance().player;
        return player != null && player.getUUID().equals(engineer.getOwnerUUID()) && engineer.isAlive()
                && !engineer.isPassenger() && !GarrisonManager.isGarrisonForbidden(engineer)
                && !GarrisonRoster.isParkedClient(engineer.getUUID());
    }

    @Inject(method = "processMousePress", at = @At("HEAD"), cancellable = true)
    private static void cg$sendOnlyWorkOrder(Minecraft mc, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT || mc.player == null || mc.screen != null
                || mc.options.hideGui || attackTargeting || garrisonTargeting || bombardTargeting || skillAimMode != 0
                || RtsBuildClientEvents.selectedWallItem() != null) return;
        var selection = HywSelectionBridge.liveSelection();
        if (selection == null || selection.stream().noneMatch(EngineerUnit.class::isInstance)) return;
        Entity site = RtsBuildClientEvents.selectedMouseBuilding();
        if (site == null) return;
        String owner = FactionTags.clientDataOf(site).owner;
        if (!owner.isEmpty() && !owner.equals(mc.player.getGameProfile().getName())) return;
        var crew = selectedSiteCrew(site);
        if (crew.stream().noneMatch(EngineerUnit.class::isInstance)) return;
        boolean append = isShiftDownNow();
        ModNetwork.sendRtsBuildOrder(site.getId(), crew, false, append);
        announce(site, crew.size(), append);
        // 吞掉这次右键，避免同一次点击又把普通移动命令发给工程兵。
        cir.setReturnValue(true);
    }
}

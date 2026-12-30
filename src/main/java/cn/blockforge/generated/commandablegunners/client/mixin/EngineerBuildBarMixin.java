package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.BarbedWireClient;
import cn.blockforge.generated.commandablegunners.client.EngineerBuildBar;
import cn.blockforge.generated.commandablegunners.client.SandbagWallClient;
import cn.blockforge.generated.commandablegunners.client.TacticalPanel;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RtsBuildClientEvents.class, remap = false)
public abstract class EngineerBuildBarMixin {
    @Shadow private static boolean rtsActive;
    @Shadow private static boolean buildButtonPressConsumed;
    @Shadow private static boolean leftButtonDown;
    @Shadow private static RtsBuildEntry selectedEntry;
    @Shadow private static void refreshMaterials() { throw new AssertionError(); }
    @Shadow private static void syncMaterialsSnapshot() { throw new AssertionError(); }
    @Shadow private static int guiMouseX(Minecraft mc) { throw new AssertionError(); }
    @Shadow private static int guiMouseY(Minecraft mc) { throw new AssertionError(); }
    @Shadow private static boolean selectEntry(RtsBuildEntry entry) { throw new AssertionError(); }
    @Shadow private static void sendSelectedPlacement() { throw new AssertionError(); }

    @Inject(method = "setLegacyBuildMode", at = @At("HEAD"), cancellable = true)
    private static void cg$disableLegacyBuildMode(boolean enabled, CallbackInfo ci) {
        ci.cancel();
    }

    // 仍同步自由视角是否开启，但不从前置模组读取旧建造模式开关。
    @ModifyArg(method = "resolveHywStateReflection", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents;findBooleanState([Ljava/lang/String;[Ljava/lang/String;)Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents$ReflectedBooleanState;"), index = 0)
    private static String[] cg$skipLegacyBuildModeLookup(String[] classes) {
        return new String[0];
    }

    @Inject(method = "refreshHywModeState", at = @At("RETURN"))
    private static void cg$refreshEngineerSelection(CallbackInfo ci) {
        var current = EngineerBuildBar.unit();
        var next = rtsActive ? EngineerBuildBar.selectedEngineer(Minecraft.getInstance()) : null;
        var blueprint = EngineerBuildBar.blueprint();
        if (next != current) {
            if (blueprint != null) RtsBuildClientEvents.resetPlacementOrientation();
            selectedEntry = null;
            blueprint = null;
            if (next != null) refreshMaterials();
        }
        EngineerBuildBar.select(next, blueprint);
        if (next != null) selectedEntry = blueprint;
    }

    @Inject(method = "isPlacementActive", at = @At("RETURN"), cancellable = true)
    private static void cg$useOriginalPreview(CallbackInfoReturnable<Boolean> cir) {
        if (EngineerBuildBar.unit() != null) cir.setReturnValue(EngineerBuildBar.blueprint() != null);
    }

    @Inject(method = "isUnitCommandModeActive", at = @At("RETURN"), cancellable = true)
    private static void cg$keepUnitOrders(CallbackInfoReturnable<Boolean> cir) {
        if (EngineerBuildBar.unit() != null) cir.setReturnValue(EngineerBuildBar.blueprint() == null);
    }

    @Inject(method = "renderOverlay", at = @At("HEAD"))
    private static void cg$syncEngineerMaterials(ForgeGui forge, GuiGraphics gui, float partial, int width, int height,
                                                 CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (TacticalPanel.active(mc) && EngineerBuildBar.unit() != null && EngineerBuildBar.blueprint() == null) {
            syncMaterialsSnapshot();
        }
    }

    // 已选蓝图时沿用建造模式的预览和面板，但不再画它的分类菜单。
    @Inject(method = "renderOverlay", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcn/blockforge/generated/entity_walls/client/HeroTacticalPanelClient;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/entity/LivingEntity;II)V"), cancellable = true)
    private static void cg$skipCategories(ForgeGui forge, GuiGraphics gui, float partial, int width, int height, CallbackInfo ci) {
        if (EngineerBuildBar.unit() != null && TacticalPanel.active(Minecraft.getInstance())) ci.cancel();
    }

    @Inject(method = "capturePhysicalMouseEdges", at = @At("HEAD"), cancellable = true)
    private static void cg$useEngineerClicks(Minecraft mc, CallbackInfo ci) {
        if (EngineerBuildBar.unit() != null && TacticalPanel.active(mc)) ci.cancel();
    }

    // 在旧按钮和地面命令之前拦截菜单点击，并让原路由一并吞掉对应的鼠标释放。
    @Inject(method = "handleBuildButton", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/client/HeroTacticalPanelClient;buildButtonHovered(IIII)Z"), cancellable = true)
    private static void cg$clickEngineerMenu(long window, int button, int action, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (!TacticalPanel.active(mc) || !TacticalPanel.acceptsClicks() || Freecam.isCameraControlActive()) return;
        var engineer = EngineerBuildBar.unit();
        if (engineer == null) return;
        var screen = mc.getWindow();
        int width = screen.getGuiScaledWidth(), top = TacticalPanel.panelTop(screen.getGuiScaledHeight());
        int mx = guiMouseX(mc), my = guiMouseY(mc);
        if (!EngineerBuildBar.overGrid(width, top, mx, my)) return;
        var page = EngineerBuildBar.pageAt(width, top, mx, my);
        if (page != null) {
            EngineerBuildBar.open(page);
            selectedEntry = null;
            RtsBuildClientEvents.resetPlacementOrientation();
        } else if (EngineerBuildBar.sandbagHit(width, top, mx, my) || EngineerBuildBar.wireHit(width, top, mx, my)
                || EngineerBuildBar.dragonHit(width, top, mx, my)) {
            if (!EngineerBuildBar.sandbagHit(width, top, mx, my)) {
                SandbagWallClient.clear();
                BarbedWireClient.arm(mc, EngineerBuildBar.dragonHit(width, top, mx, my));
            } else {
                BarbedWireClient.clear();
                SandbagWallClient.arm(mc);
            }
            selectedEntry = null;
            RtsBuildClientEvents.resetPlacementOrientation();
        } else {
            var entry = EngineerBuildBar.hit(width, top, mx, my);
            if (entry != null) {
                var previous = selectedEntry;
                selectEntry(entry);
                EngineerBuildBar.select(engineer, selectedEntry);
                if (previous != selectedEntry) RtsBuildClientEvents.resetPlacementOrientation();
            }
        }
        buildButtonPressConsumed = leftButtonDown = true;
        cir.setReturnValue(true);
    }

    @Inject(method = "handleMousePress", at = @At("HEAD"), cancellable = true)
    private static void cg$clickBlueprint(long window, int button, int action, CallbackInfoReturnable<Boolean> cir) {
        if (action != GLFW.GLFW_PRESS || (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT && button != GLFW.GLFW_MOUSE_BUTTON_LEFT)) return;
        Minecraft mc = Minecraft.getInstance();
        var screen = mc.getWindow();
        if (window != screen.getWindow() || !TacticalPanel.active(mc) || EngineerBuildBar.blueprint() == null) return;
        // 点击面板不会放置蓝图；右键未指向可放置的位置时也保留蓝图。
        if (guiMouseY(mc) < TacticalPanel.panelTop(screen.getGuiScaledHeight()) && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                || RtsBuildClientEvents.selectedTargetCell() != null || RtsBuildClientEvents.selectedWallStackTarget() != null)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) sendSelectedPlacement();
            EngineerBuildBar.select(EngineerBuildBar.unit(), null);
            selectedEntry = null;
            RtsBuildClientEvents.resetPlacementOrientation();
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "clearModes", at = @At("TAIL"))
    private static void cg$clearEngineerBar(CallbackInfo ci) {
        EngineerBuildBar.select(null, null);
    }

    @Mixin(value = RtsBuildClientEvents.class, remap = false)
    public interface Access {
        @Invoker("drawEntryCosts")
        static void cg$draw(GuiGraphics gui, RtsBuildEntry entry, int x, int y) { throw new AssertionError(); }

        @Invoker("visibleEntries")
        static List<RtsBuildEntry> cg$visibleEntries(RtsBuildEntry.Category category) { throw new AssertionError(); }
    }
}

package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.NatoBuildOptions;
import cn.blockforge.generated.commandablegunners.client.RtsFactionScreen;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import cn.blockforge.generated.entity_walls.CapitalFaction;
import cn.blockforge.generated.entity_walls.FactionProgress;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.client.BuildMenuScreen;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {BuildMenuScreen.class, RtsBuildClientEvents.class}, remap = false)
abstract class NatoBuildOptionsMixin {
    // 在商店库存补入后过滤最终列表，绘制、翻页、命中检测沿用同一顺序。
    @Inject(method = "visibleEntries", at = @At("RETURN"), cancellable = true)
    private static void cg$entries(RtsBuildEntry.Category category, CallbackInfoReturnable<List<RtsBuildEntry>> cir) {
        cir.setReturnValue(NatoBuildOptions.buildings(category, cir.getReturnValue()));
    }

    @Mixin(value = BuildMenuScreen.class, remap = false)
    abstract static class Book {
        // 内置 Forge 1.20.1 成品的 render / renderItem；第二处调用是材料图标。
        @Redirect(method = "m_88315_", at = @At(value = "INVOKE", ordinal = 0,
                target = "Lnet/minecraft/client/gui/GuiGraphics;m_280480_(Lnet/minecraft/world/item/ItemStack;II)V"))
        private void cg$bookIcon(GuiGraphics gui, ItemStack stack, int x, int y) {
            NatoBuildOptions.drawIcon(gui, stack, x, y);
        }

        @ModifyVariable(method = "capitalIconAt", at = @At("HEAD"), argsOnly = true, index = 1)
        private int cg$bookSlot(int ordinal) {
            return NatoBuildOptions.slot(ordinal);
        }
    }

    @Mixin(value = RtsBuildClientEvents.class, remap = false)
    abstract static class Strategic {
        // 新的阵营界面取代旧国家图标列；首座指挥所在普通生产栏中选择。
        @Inject(method = "capitalGateNoCapital", at = @At("HEAD"), cancellable = true)
        private static void cg$useFactionMenu(Minecraft mc, CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(false);
        }

        @Inject(method = "onScreenMousePressed", at = @At("HEAD"), cancellable = true)
        private static void cg$leaveScreenClicks(ScreenEvent.MouseButtonPressed.Pre event, CallbackInfo ci) {
            // 打开任意界面时，点击只交给当前界面，不能选中隐藏的建筑或放下蓝图。
            ci.cancel();
        }

        @Inject(method = {"handleRawMouseButton", "handleBuildButton"}, at = @At("HEAD"), cancellable = true)
        private static void cg$leaveRawChoiceClicks(long window, int button, int action, CallbackInfoReturnable<Boolean> cir) {
            if (Minecraft.getInstance().screen instanceof RtsFactionScreen) cir.setReturnValue(false);
        }

        @Inject(method = "processMousePress", at = @At("HEAD"), cancellable = true)
        private static void cg$leaveChoicePress(Minecraft mc, int button, CallbackInfoReturnable<Boolean> cir) {
            if (mc.screen instanceof RtsFactionScreen) cir.setReturnValue(false);
        }

        @Redirect(method = "renderOverlay", at = @At(value = "INVOKE", ordinal = 0,
                target = "Lnet/minecraft/client/gui/GuiGraphics;m_280480_(Lnet/minecraft/world/item/ItemStack;II)V"))
        private static void cg$strategicIcon(GuiGraphics gui, ItemStack stack, int x, int y) {
            NatoBuildOptions.drawIcon(gui, stack, x, y);
        }

        @Inject(method = "selectEntry", at = @At("HEAD"), cancellable = true)
        private static void cg$guardSelection(RtsBuildEntry entry, CallbackInfoReturnable<Boolean> cir) {
            if (NatoBuildOptions.preventPlacement(entry)) cir.setReturnValue(true);
        }

        @ModifyVariable(method = {"capitalSlotX", "capitalSlotY"}, at = @At("HEAD"), argsOnly = true, index = 1)
        private static int cg$strategicSlot(int ordinal) {
            return NatoBuildOptions.slot(ordinal);
        }
    }

    @Mixin(value = FactionProgress.class, remap = false)
    abstract static class Capitals {
        @Inject(method = "capitalChoices", at = @At("RETURN"), cancellable = true)
        private static void cg$capitals(int mask, CallbackInfoReturnable<List<CapitalFaction>> cir) {
            cir.setReturnValue(NatoBuildOptions.capitals(cir.getReturnValue()));
        }
    }
}

package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.client.EngineerBuildBar;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import cn.blockforge.generated.commandablegunners.client.TacticalPanel;
import cn.blockforge.generated.commandablegunners.client.TacticalListScroll;
import cn.blockforge.generated.commandablegunners.client.TacticalUnitCommands;
import cn.blockforge.generated.commandablegunners.client.TrenchClient;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.client.ProductionMenuClient;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import cn.blockforge.generated.entity_walls.client.RtsOverlayRegistration;
import cn.blockforge.generated.entity_walls.client.RtsTowerCommandClientEvents;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cn.blockforge.generated.entity_walls.client.HeroTacticalPanelClient", remap = false)
abstract class TacticalPanelMixin {
    @Shadow private static float foldProgress;
    @Shadow private static boolean folded;

    @Unique private static final int cg$button = 16;
    @Unique private static int cg$top(int h) { return TacticalPanel.panelTop(h); }

    @Inject(method = {"updateFoldAnimation", "toggleFold", "resetFold"}, at = @At("RETURN"))
    private static void cg$syncFoldState(CallbackInfo ci) {
        TacticalPanel.foldState(foldProgress, folded);
    }
    @Unique private static int cg$buttonY(int h) { return Math.min(h - cg$button - 2, cg$top(h) - cg$button - 2); }
    @Unique private static boolean cg$hit(int x, int y, int l, int t) {
        return x >= l && x < l + cg$button && y >= t && y < t + cg$button;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void cg$draw(GuiGraphics g, Minecraft mc, LivingEntity selected, int width, int height, CallbackInfo ci) {
        // 新面板不显示时也不回退到旧木纹面板。
        ci.cancel();
        if (!TacticalPanel.active(mc)) return;
        int top = cg$top(height);
        if (top >= height) return;
        boolean placement = RtsBuildClientEvents.isPlacementActive();
        if (selected == null) selected = EngineerBuildBar.unit();
        TacticalPanel.draw(g, mc, selected, width, top, placement);
        if (EngineerBuildBar.unit() != null) {
            boolean expanded = !folded && foldProgress == 0;
            int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc);
            var hover = expanded ? EngineerBuildBar.hit(width, top, mx, my) : null;
            EngineerBuildBar.render(g, mc, width, top, hover, expanded);
            if (hover != null) {
                EngineerBuildBarMixin.Access.cg$draw(g, hover, TacticalPanel.cardStart(width), top - 23);
                g.renderTooltip(mc.font, hover.item().getDefaultInstance(), mx, my);
            }
        }
        if (!placement) TrenchClient.drawBar(g, mc, width, top);
    }

    @Inject(method = "renderFoldButton", at = @At("HEAD"), cancellable = true)
    private static void cg$fold(GuiGraphics g, Minecraft mc, int width, int height, CallbackInfo ci) {
        ci.cancel();
        if (!TacticalPanel.active(mc)) return;
        cg$drawButton(g, mc, width - 19, cg$buttonY(height), folded ? "▲" : "▼",
                "hud.commandable_gunners.tactical_panel." + (folded ? "expand" : "collapse"));
    }

    @Unique private static void cg$drawButton(GuiGraphics g, Minecraft mc, int x, int y, String mark, String key) {
        final int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc);
        boolean hover = cg$hit(mx, my, x, y);
        TacticalPanel.background(g, x, y, cg$button, cg$button);
        g.renderOutline(x, y, cg$button, cg$button, hover ? TacticalPanel.TEXT : TacticalPanel.BORDER);
        g.drawString(mc.font, mark, x + (cg$button - mc.font.width(mark)) / 2, y + 4, TacticalPanel.TEXT, false);
        if (hover) g.renderTooltip(mc.font, Component.translatable(key), mx, my);
    }

    @Inject(method = "foldButtonHovered", at = @At("HEAD"), cancellable = true)
    private static void cg$foldHit(int x, int y, int w, int h, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(TacticalPanel.active(Minecraft.getInstance()) && cg$hit(x, y, w - 19, cg$buttonY(h)));
    }

    @Inject(method = "buildButtonHovered", at = @At("HEAD"), cancellable = true)
    private static void cg$buildHit(int x, int y, int w, int h, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "blocksClickDuringFold", at = @At("HEAD"), cancellable = true)
    private static void cg$blockClicks(int x, int y, int w, int h, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (!TacticalPanel.active(mc)) {
            cir.setReturnValue(false);
        } else {
            int top = cg$top(h);
            boolean command = x >= TacticalPanel.cardStart(w) && !RtsBuildClientEvents.isPlacementActive()
                    && TacticalUnitCommands.at(w, top, x, y) != null && !TacticalUnitCommands.selection(mc).isEmpty();
            boolean inert = !command && (x < TacticalPanel.mapEnd(w) || x >= TacticalPanel.cardStart(w) || y < top + 30);
            cir.setReturnValue(y >= top && y < h && (folded || foldProgress > 0 || inert));
        }
    }

    @Inject(method = "panelTop", at = @At("HEAD"), cancellable = true)
    private static void cg$panelTop(int w, int h, CallbackInfoReturnable<Integer> cir) {
        if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(cg$top(h));
    }

    @Inject(method = "rowSlotX(III)I", at = @At("HEAD"), cancellable = true)
    private static void cg$rowX(int w, int index, int ignored, CallbackInfoReturnable<Integer> cir) {
        if (!TacticalPanel.active(Minecraft.getInstance())) return;
        cir.setReturnValue(RtsBuildClientEvents.isPlacementActive() ? TacticalPanel.gridX(w, index) : TacticalPanel.auxX(w, index));
    }

    @Inject(method = "rowSlotY", at = @At("HEAD"), cancellable = true)
    private static void cg$rowY(int h, int row, CallbackInfoReturnable<Integer> cir) {
        if (!TacticalPanel.active(Minecraft.getInstance())) return;
        int top = cg$top(h);
        if (RtsBuildClientEvents.isPlacementActive()) cir.setReturnValue(row < 2 ? top + 34 + row * TacticalPanel.ROW : top - (row - 1) * TacticalPanel.ROW);
        else cir.setReturnValue(top - 20 - row * TacticalPanel.ROW);
    }

    @Inject(method = "rowSlotSize", at = @At("HEAD"), cancellable = true)
    private static void cg$rowSize(int w, CallbackInfoReturnable<Integer> cir) {
        if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(TacticalPanel.SLOT);
    }

    @Inject(method = "commandGridColumns", at = @At("HEAD"), cancellable = true)
    private static void cg$columns(CallbackInfoReturnable<Integer> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (TacticalPanel.active(mc) && RtsBuildClientEvents.isPlacementActive()) cir.setReturnValue(TacticalPanel.columns(mc.getWindow().getGuiScaledWidth()));
    }

    @Inject(method = "sideSlotX", at = @At("HEAD"), cancellable = true)
    private static void cg$sideX(int w, CallbackInfoReturnable<Integer> cir) {
        if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(Math.max(4, TacticalPanel.cardStart(w) - 24));
    }

    @Inject(method = "sideSlotY", at = @At("HEAD"), cancellable = true)
    private static void cg$sideY(int h, int row, CallbackInfoReturnable<Integer> cir) {
        if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(cg$top(h) - 42 - row * TacticalPanel.ROW);
    }

    @Mixin(value = RtsOverlayRegistration.class, remap = false)
    abstract static class Visibility {
        @Inject(method = "showsTacticalPanel", at = @At("HEAD"), cancellable = true)
        private static void cg$hideTacticsInMenus(Minecraft mc, CallbackInfoReturnable<Boolean> cir) {
            if (TacticalPanel.hasBlockingInterface(mc)) cir.setReturnValue(false);
        }

        @Inject(method = "showsControlledLordPanel", at = @At("HEAD"), cancellable = true)
        private static void cg$hideLordHudInMenus(Minecraft mc, LivingEntity lord, CallbackInfoReturnable<Boolean> cir) {
            if (TacticalPanel.hasBlockingInterface(mc)) cir.setReturnValue(false);
        }

        // 建造栏原先绕过了 showsTacticalPanel；在整组界面的绘制入口同时拦住背景和格子。
        @Inject(method = "renderRtsLayers", at = @At("HEAD"), cancellable = true)
        private static void cg$hideLayersInMenus(RenderGuiEvent.Post event, CallbackInfo ci) {
            Minecraft mc = Minecraft.getInstance();
            TacticalListScroll.beginFrame(mc);
            if (TacticalPanel.hasBlockingInterface(mc)) ci.cancel();
        }
    }

    @Mixin(value = RtsTowerCommandClientEvents.class, remap = false)
    abstract static class BuildingActions {
        @Shadow @Final private static Component COMMAND_CANCEL_CONSTRUCTION;
        @Shadow @Final private static Component COMMAND_DELETE;
        @Shadow @Final private static Component COMMAND_REPAIR;
        @Shadow private static List<WallEntity> selectedBuildings(Minecraft mc) { throw new AssertionError(); }
        @Shadow private static Component[] commandsFor(WallEntity site) { throw new AssertionError(); }
        @Shadow private static ResourceLocation commandIcon(Component command) { throw new AssertionError(); }
        @Shadow private static int commandKey(Component command) { throw new AssertionError(); }
        @Shadow private static void setAttackTargeting(boolean targeting) { throw new AssertionError(); }
        @Shadow private static void setBombardTargeting(boolean targeting) { throw new AssertionError(); }
        @Shadow private static void setGarrisonTargeting(boolean targeting) { throw new AssertionError(); }
        @Shadow static void renderSkillKeyLabel(GuiGraphics g, Font font, int x, int y, int size, String key) { throw new AssertionError(); }

        @Inject(method = "canIssueUnload", at = @At("HEAD"), cancellable = true)
        private static void cg$hideCommandPostUnload(WallEntity site, CallbackInfoReturnable<Boolean> cir) {
            if (NatoCommandSite.matches(site) && TacticalPanel.active(Minecraft.getInstance())) {
                cir.setReturnValue(false);
            }
        }

        @Unique private static int cg$railRow(Component[] commands, int index) {
            Component command = commands[index];
            if (command == COMMAND_REPAIR) return 1;
            if (command == COMMAND_CANCEL_CONSTRUCTION) return 0;
            if (command == COMMAND_DELETE && commands[0] != COMMAND_CANCEL_CONSTRUCTION) return 0;
            return -1;
        }
        @Unique private static int cg$x(int w, Component[] commands, int index) {
            if (cg$railRow(commands, index) >= 0) return TacticalPanel.railX(w);
            int column = 0;
            for (int i = 0; i < index; i++) if (cg$railRow(commands, i) < 0) column++;
            return TacticalPanel.auxX(w, column);
        }
        @Unique private static int cg$y(int h, Component[] commands, int index) {
            int row = cg$railRow(commands, index);
            return h - TacticalPanel.HEIGHT + (row < 0 ? -20 : 34 + row * TacticalPanel.ROW);
        }
        @Unique private static int cg$index(Minecraft mc, Component[] commands, int w, int h) {
            int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc);
            for (int i = 0; i < commands.length; i++)
                if (TacticalPanel.slotHit(mx, my, cg$x(w, commands, i), cg$y(h, commands, i))) return i;
            return -1;
        }

        @Inject(method = "buildingCommandSlotAt", at = @At("HEAD"), cancellable = true)
        private static void cg$commandHit(Minecraft mc, int count, CallbackInfoReturnable<Integer> cir) {
            if (!TacticalPanel.active(mc)) return;
            var selection = selectedBuildings(mc);
            var window = mc.getWindow();
            cir.setReturnValue(selection.isEmpty() ? -1 : cg$index(mc, commandsFor(selection.get(0)), window.getGuiScaledWidth(), window.getGuiScaledHeight()));
        }

        @Inject(method = "renderUnitCommandBar", at = @At("HEAD"), cancellable = true)
        private static void cg$hideUnitCommands(Minecraft mc, GuiGraphics g, int x, int y,
                                                List<BaseCombatEntity> selection, boolean targeting, CallbackInfo ci) {
            if (TacticalPanel.active(mc)) ci.cancel();
        }

        @Inject(method = "handleUnitCommandClick", at = @At("HEAD"), cancellable = true)
        private static void cg$unitCommandClick(Minecraft mc, CallbackInfoReturnable<Boolean> cir) {
            if (!TacticalPanel.active(mc)) return;
            int width = mc.getWindow().getGuiScaledWidth();
            int height = mc.getWindow().getGuiScaledHeight();
            var command = TacticalUnitCommands.at(width, height - TacticalPanel.HEIGHT,
                    TacticalPanel.mouseX(mc), TacticalPanel.mouseY(mc));
            if (command == null || RtsBuildClientEvents.isPlacementActive()) {
                cir.setReturnValue(false);
                return;
            }
            var units = TacticalUnitCommands.selection(mc);
            if (!Freecam.isCameraControlActive() && command.available(units)) {
                setGarrisonTargeting(false);
                setBombardTargeting(false);
                setAttackTargeting(false);
                command.run();
            }
            // 灰掉的按钮也不把点击传给地面；旧图标的位置不再接收点击。
            cir.setReturnValue(!units.isEmpty());
        }

        @Inject(method = "renderBuildingCommandBar", at = @At("HEAD"), cancellable = true)
        private static void cg$commands(Minecraft mc, GuiGraphics g, List<WallEntity> selection, int w, int h, CallbackInfo ci) {
            if (!TacticalPanel.active(mc)) return;
            ci.cancel();
            Component[] commands = commandsFor(selection.get(0));
            int hover = cg$index(mc, commands, w, h);
            boolean damaged = selection.stream().anyMatch(site -> site.getHealth() < site.getMaxHealth());
            for (int i = 0; i < commands.length; i++) {
                Component command = commands[i];
                int x = cg$x(w, commands, i), y = cg$y(h, commands, i);
                TacticalPanel.background(g, x, y, TacticalPanel.SLOT, TacticalPanel.SLOT);
                if (command == COMMAND_REPAIR && damaged) g.fill(x + 1, y + 1, x + 15, y + 15, 0x805b6a33);
                g.renderOutline(x, y, TacticalPanel.SLOT, TacticalPanel.SLOT, i == hover ? TacticalPanel.TEXT : TacticalPanel.BORDER);
                if (command == COMMAND_DELETE || command == COMMAND_REPAIR) {
                    // 按钮只显示本地化名称，完整快捷键提示仍由悬停框显示。
                    String name = command.getString().split("\\s*\\[", 2)[0].trim();
                    int width = mc.font.width(name);
                    float scale = Math.min(1f, (TacticalPanel.SLOT - 2f) / Math.max(1, width));
                    var pose = g.pose();
                    pose.pushPose();
                    pose.translate(x + (TacticalPanel.SLOT - width * scale) / 2f,
                            y + (TacticalPanel.SLOT - mc.font.lineHeight * scale) / 2f, 0);
                    pose.scale(scale, scale, 1);
                    g.drawString(mc.font, name, 0, 0, TacticalPanel.TEXT, false);
                    pose.popPose();
                    continue;
                }
                Art.cg$icon(g, commandIcon(command), x + 2, y + 2);
                int key = commandKey(command);
                String label = key > 0 ? GLFW.glfwGetKeyName(key, 0) : null;
                renderSkillKeyLabel(g, mc.font, x, y, TacticalPanel.SLOT, label != null ? label.toUpperCase(Locale.ROOT) : key == GLFW.GLFW_KEY_DELETE ? "Del" : "");
            }
            if (hover >= 0) g.renderTooltip(mc.font, commands[hover], TacticalPanel.mouseX(mc), TacticalPanel.mouseY(mc));
        }

        @Redirect(method = "renderHud", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/GuiGraphics;m_280614_(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I"),
                slice = @Slice(from = @At(value = "FIELD", target = "Lcn/blockforge/generated/entity_walls/client/RtsTowerCommandClientEvents;cachedHudGarrison:Lnet/minecraft/network/chat/Component;", opcode = 179),
                    to = @At(value = "INVOKE", ordinal = 0, target = "Lcn/blockforge/generated/entity_walls/client/RtsTowerCommandClientEvents;drawInfoLine(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/Minecraft;Lnet/minecraft/network/chat/Component;II)V")), require = 0)
        private static int cg$oldHeader(GuiGraphics g, Font font, Component line, int x, int y, int color, boolean shadow) {
            return TacticalPanel.active(Minecraft.getInstance()) ? 0 : g.drawString(font, line, x, y, color, shadow);
        }
    }

    @Mixin(value = RtsBuildClientEvents.class, remap = false)
    abstract static class Construction {
        @Shadow private static boolean buildButtonLeftDown;
        @Shadow private static boolean buildButtonPressConsumed;
        @Shadow private static boolean leftButtonDown;
        @Shadow private static boolean rightButtonDown;
        @Shadow private static List<RtsBuildEntry> visibleEntries(RtsBuildEntry.Category category) { throw new AssertionError(); }

        // 复用原鼠标路由的按住及释放标记，拖出面板也不会误触地图。
        @Inject(method = "handleBuildButton", at = @At("HEAD"), cancellable = true)
        private static void cg$scrollButton(long window, int button, int action, CallbackInfoReturnable<Boolean> cir) {
            Minecraft mc = Minecraft.getInstance();
            if (window != mc.getWindow().getWindow()) return;
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && action == GLFW.GLFW_RELEASE) {
                TacticalListScroll.endDrag(mc);
                return;
            }
            if (action != GLFW.GLFW_PRESS || !TacticalListScroll.overTrack(mc)) return;
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                TacticalListScroll.startDrag(mc);
                buildButtonLeftDown = buildButtonPressConsumed = leftButtonDown = true;
                cir.setReturnValue(true);
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                rightButtonDown = true;
                cir.setReturnValue(true);
            }
        }

        @Inject(method = "processMousePress", at = @At("HEAD"), cancellable = true)
        private static void cg$ignoreHiddenBuildSlots(Minecraft mc, int button, CallbackInfoReturnable<Boolean> cir) {
            if (TacticalPanel.hasBlockingInterface(mc)) cir.setReturnValue(false);
        }

        @Inject(method = "categoryX", at = @At("HEAD"), cancellable = true)
        private static void cg$categoryX(int w, CallbackInfoReturnable<Integer> cir) {
            if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(TacticalPanel.gridStart(w) + 3);
        }

        @Inject(method = "categoryY", at = @At("HEAD"), cancellable = true)
        private static void cg$categoryY(int h, CallbackInfoReturnable<Integer> cir) {
            if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(h - TacticalPanel.HEIGHT + 34);
        }

        // 第一格留给返回；绘制与命中都读取相同的目录切片。
        @Redirect(method = "renderOverlay", at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents;visibleEntries(Lcn/blockforge/generated/entity_walls/RtsBuildEntry$Category;)Ljava/util/List;"))
        private static List<RtsBuildEntry> cg$drawCategoryPage(RtsBuildEntry.Category category, ForgeGui forge,
                GuiGraphics graphics, float partial, int width, int height) {
            var entries = visibleEntries(category);
            Minecraft mc = Minecraft.getInstance();
            if (!TacticalPanel.active(mc)) return entries;
            TacticalListScroll.show(graphics, mc, category, width, TacticalPanel.panelTop(height), entries.size(), 1);
            return cg$page(category, entries, width);
        }

        @Redirect(method = "entryAt", at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents;visibleEntries(Lcn/blockforge/generated/entity_walls/RtsBuildEntry$Category;)Ljava/util/List;"))
        private static List<RtsBuildEntry> cg$hitCategoryPage(RtsBuildEntry.Category category, int mouseX, int mouseY,
                int width, int height) {
            var entries = visibleEntries(category);
            return TacticalPanel.active(Minecraft.getInstance()) ? cg$page(category, entries, width) : entries;
        }

        @Unique private static List<RtsBuildEntry> cg$page(RtsBuildEntry.Category category, List<RtsBuildEntry> entries, int width) {
            int first = TacticalListScroll.first(category, width, entries.size(), 1);
            return entries.subList(first, Math.min(entries.size(), first + TacticalListScroll.capacity(width, 1)));
        }
    }

    @Mixin(value = ProductionMenuClient.class, remap = false)
    public interface Art {
        @Invoker("drawIcon") static void cg$icon(GuiGraphics g, ResourceLocation id, int x, int y) { throw new AssertionError(); }
    }

    @Mixin(value = ProductionMenuClient.class, remap = false)
    abstract static class Production {
        @Shadow static int skillCount(List<WallEntity> sites) { throw new AssertionError(); }
        @Shadow static int skillSlotAt(Minecraft mc, int count) { throw new AssertionError(); }
        @Shadow static int prodSlotAt(Minecraft mc, int count, int lead) { throw new AssertionError(); }
        @Shadow private static void drawDismissSlot(Minecraft mc, GuiGraphics g, TownCenterEntity site,
                                                    int x, int y, boolean hovered) { throw new AssertionError(); }
        @Shadow private static void drawSkillTooltip(Minecraft mc, GuiGraphics g, TownCenterEntity site,
                                                      boolean england, boolean france, boolean lyen, int skill) { throw new AssertionError(); }

        @Unique private static final int cg$dismissCell = 3;
        @Unique private static final int cg$dismissSkill = 2;

        @Unique private static boolean cg$commandPost(List<WallEntity> sites) {
            return !sites.isEmpty() && NatoCommandSite.matches(sites.get(0))
                    && TacticalPanel.active(Minecraft.getInstance());
        }

        // 仅跳过旧技能栏的绘制，保留原技能编号供点击和瞄准逻辑使用。
        @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 1,
                target = "Lcn/blockforge/generated/entity_walls/client/ProductionMenuClient;skillCount(Ljava/util/List;)I"))
        private static int cg$hideOldSkills(List<WallEntity> sites) {
            return cg$commandPost(sites) ? 0 : skillCount(sites);
        }

        // 旧布局把资源箱放在倒数第二个技能位。只移除它的绘制和命中，不改变解除劳务等技能的编号。
        @Inject(method = {"drawTownChestSlot", "drawTownChestTooltip"}, at = @At("HEAD"), cancellable = true, require = 2)
        private static void cg$hideTownChest(CallbackInfo ci) {
            ci.cancel();
        }

        @Inject(method = "skillSlotAt", at = @At("RETURN"), cancellable = true)
        private static void cg$skipTownChest(Minecraft mc, int count, CallbackInfoReturnable<Integer> cir) {
            if (count >= 2 && cir.getReturnValueI() == count - 2) cir.setReturnValue(-1);
        }

        // 原菜单中只有共用指挥所的技能计数为 5，其他阵营的特殊建筑沿用原布局。
        @Inject(method = "skillSlotAt", at = @At("HEAD"), cancellable = true)
        private static void cg$dismissHit(Minecraft mc, int count, CallbackInfoReturnable<Integer> cir) {
            if (count != 5 || !TacticalPanel.active(mc)) return;
            var window = mc.getWindow();
            int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
            boolean over = TacticalPanel.acceptsClicks() && TacticalPanel.slotHit(TacticalPanel.mouseX(mc), TacticalPanel.mouseY(mc),
                    TacticalPanel.gridX(w, cg$dismissCell), TacticalPanel.gridY(w, h - TacticalPanel.HEIGHT, cg$dismissCell));
            cir.setReturnValue(over ? cg$dismissSkill : -1);
        }

        @Inject(method = "render", at = @At("TAIL"))
        private static void cg$drawDismiss(Minecraft mc, GuiGraphics g, List<WallEntity> sites, int w, int h, CallbackInfo ci) {
            if (!cg$commandPost(sites) || !(sites.get(0) instanceof TownCenterEntity site)) return;
            int count = skillCount(sites);
            if (count == 0) return;
            boolean hover = skillSlotAt(mc, count) == cg$dismissSkill;
            drawDismissSlot(mc, g, site, TacticalPanel.gridX(w, cg$dismissCell),
                    TacticalPanel.gridY(w, TacticalPanel.panelTop(h), cg$dismissCell), hover);
            if (hover) drawSkillTooltip(mc, g, site, false, false, false, cg$dismissSkill);
        }

        @Redirect(method = "render", at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/client/ProductionMenuClient;prodSlotAt(Lnet/minecraft/client/Minecraft;II)I"))
        private static int cg$drawProductionTrack(Minecraft mc, int count, int lead, Minecraft renderMc,
                GuiGraphics graphics, List<WallEntity> sites, int width, int height) {
            if (!sites.isEmpty() && TacticalPanel.active(mc)) {
                TacticalListScroll.show(graphics, mc, sites.get(0), width, TacticalPanel.panelTop(height), count, 0);
            }
            return prodSlotAt(mc, count, lead);
        }

        @Inject(method = "prodSlotX", at = @At("HEAD"), cancellable = true)
        private static void cg$x(int width, int index, int count, int lead, CallbackInfoReturnable<Integer> cir) {
            if (!TacticalPanel.active(Minecraft.getInstance())) return;
            int cell = index - TacticalListScroll.firstProduction(width, count);
            // 不裁剪原单位数组，排队、取消和升级仍使用原编号；窗口外的槽不出现在面板上。
            cir.setReturnValue(cell >= 0 && cell < TacticalListScroll.capacity(width, 0)
                    ? TacticalPanel.gridX(width, cell) : -1024);
        }

        @Inject(method = "prodSlotY", at = @At("HEAD"), cancellable = true)
        private static void cg$y(int height, int index, int count, int lead, CallbackInfoReturnable<Integer> cir) {
            Minecraft mc = Minecraft.getInstance();
            if (!TacticalPanel.active(mc)) return;
            int width = mc.getWindow().getGuiScaledWidth();
            int cell = index - TacticalListScroll.firstProduction(width, count);
            cir.setReturnValue(TacticalPanel.gridY(width, TacticalPanel.panelTop(height), Math.max(0, cell)));
        }

        @Inject(method = "skillSlotY", at = @At("HEAD"), cancellable = true)
        private static void cg$skillY(int height, int index, int count, CallbackInfoReturnable<Integer> cir) {
            if (TacticalPanel.active(Minecraft.getInstance())) cir.setReturnValue(height - TacticalPanel.HEIGHT - 42);
        }

        @Inject(method = "drawSlot", at = @At("HEAD"), cancellable = true)
        private static void cg$slot(GuiGraphics g, int x, int y, int border, int fill, CallbackInfo ci) {
            if (!TacticalPanel.active(Minecraft.getInstance())) return;
            TacticalPanel.background(g, x, y, TacticalPanel.SLOT, TacticalPanel.SLOT);
            g.fill(x + 1, y + 1, x + TacticalPanel.SLOT - 1, y + TacticalPanel.SLOT - 1,
                    fill == 0xb0101010 ? 0x60485129 : fill);
            g.renderOutline(x, y, TacticalPanel.SLOT, TacticalPanel.SLOT, border == 0xff707070 ? TacticalPanel.BORDER : border);
            ci.cancel();
        }
    }
}

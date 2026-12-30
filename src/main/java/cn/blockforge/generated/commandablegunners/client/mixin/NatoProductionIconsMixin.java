package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.BarracksRoster;
import cn.blockforge.generated.commandablegunners.CommandPostProduction;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.FacilityUpgrade;
import cn.blockforge.generated.commandablegunners.NatoAirport;
import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.NatoFactoryRoster;
import cn.blockforge.generated.commandablegunners.RtsResearch;
import cn.blockforge.generated.commandablegunners.client.TacticalListScroll;
import cn.blockforge.generated.commandablegunners.client.TacticalPanel;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.HelipadBindings;
import cn.blockforge.generated.commandablegunners.HelipadRoster;
import cn.blockforge.generated.commandablegunners.NatoBuildingProgress;
import cn.blockforge.generated.commandablegunners.RiflemanOrder;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.entity_walls.ModNetwork;
import cn.blockforge.generated.entity_walls.Prereqs;
import cn.blockforge.generated.entity_walls.TowerUpgrade;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.UnitProductionQueue;
import cn.blockforge.generated.entity_walls.WallConfig;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.client.BuildMaterialsClient;
import cn.blockforge.generated.entity_walls.client.ProductionMenuClient;
import cn.blockforge.generated.entity_walls.client.RtsTowerCommandClientEvents;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = ProductionMenuClient.class, remap = false)
abstract class NatoProductionIconsMixin {
    @Shadow @Final static int SLOT_SIZE;
    @Shadow @Final static int ICON_SIZE;

    @Inject(method = "iconMissing", at = @At("HEAD"), cancellable = true)
    private static void cg$textHasNoTexture(ResourceLocation icon, CallbackInfoReturnable<Boolean> cir) {
        if (FacilityUpgrade.LABEL.equals(icon) || RtsResearch.labelLevel(icon) > 0) cir.setReturnValue(false);
    }

    @Redirect(method = "drawTooltip", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProduction;displayName()Lnet/minecraft/network/chat/MutableComponent;"))
    private static MutableComponent cg$upgradeDescription(UnitProduction entry) {
        var name = entry.displayName();
        if (FacilityUpgrade.isEntry(entry)) {
            name.append(Component.translatable(FacilityUpgrade.NAME + (FacilityUpgrade.POWER.equals(entry.entityId()) ? ".power" : ".fuel")));
        }
        return name;
    }

    @Inject(method = "drawIcon", at = @At("HEAD"), cancellable = true)
    private static void cg$upgradeLabel(GuiGraphics graphics, ResourceLocation icon, int x, int y, CallbackInfo ci) {
        int tech = RtsResearch.labelLevel(icon);
        if (tech == 0 && !FacilityUpgrade.LABEL.equals(icon)) return;
        var font = Minecraft.getInstance().font;
        var text = tech == 0 ? Component.translatable(FacilityUpgrade.NAME)
                : Component.translatable(RtsResearch.KEY + ".short", tech);
        float scale = Math.min(1F, (ICON_SIZE - 2F) / Math.max(1, font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(x + ICON_SIZE / 2F, y + ICON_SIZE / 2F, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawCenteredString(font, text, 0, -font.lineHeight / 2, 0xFFEDBB);
        graphics.pose().popPose();
        ci.cancel();
    }
    @Shadow static int guiMouseX(Minecraft mc) { throw new AssertionError(); }
    @Shadow static int guiMouseY(Minecraft mc) { throw new AssertionError(); }
    @Shadow static int prodSlotX(int width, int index, int count, int lead) { throw new AssertionError(); }
    @Shadow static int prodSlotY(int height, int index, int count, int lead) { throw new AssertionError(); }
    @Shadow static void drawRemainingSeconds(Minecraft mc, GuiGraphics graphics, int x, int y, long ticks) { throw new AssertionError(); }
    @Shadow static void drawRemainingSecondsText(Minecraft mc, GuiGraphics graphics, int x, int y, String text) { throw new AssertionError(); }

    @Inject(method = "allCamps", at = @At("HEAD"), cancellable = true)
    private static void cg$hideRetiredTierSlot(List<WallEntity> buildings, CallbackInfoReturnable<Boolean> cir) {
        if (buildings != null && buildings.stream().anyMatch(RtsResearch::replacesTierUpgrade)) cir.setReturnValue(false);
    }

    @Unique private static String cg$productionLockHint(List<WallEntity> buildings, UnitProduction entry, String fallback) {
        if (!buildings.isEmpty() && buildings.stream().allMatch(HelipadBindings::occupied)) {
            if (NatoAirport.accepts(buildings.get(0), entry)) return "msg.commandable_gunners.airport.occupied";
            if (Helipad.matches(buildings.get(0))) return "msg.commandable_gunners.helipad.occupied";
        }
        int tech = RtsResearch.levelOf(entry);
        for (WallEntity site : buildings) {
            String hint = tech > 0 ? RtsResearch.lockHint(site, tech) : NatoFactoryRoster.lockHint(site, entry);
            if (hint == null && tech == 0) hint = HelipadRoster.lockHint(site, entry);
            if (hint == null && tech == 0) hint = NatoAirport.lockHint(site, entry);
            if (hint != null) return hint;
        }
        if (buildings.stream().anyMatch(site -> RtsCapacity.controlsVehicle(site, entry) && RtsCapacity.vehicleLocked(site))) {
            return RtsCapacity.VEHICLE_LOCK;
        }
        return fallback;
    }

    // 沿用服务器同步的剩余刻数和原有暂停状态，只替停机坪把秒数明确画到图标中央。
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/client/ProductionMenuClient;drawRemainingSeconds(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/GuiGraphics;IIJ)V"))
    private static void cg$padCountdown(Minecraft mc, GuiGraphics graphics, int x, int y, long ticks,
                                        Minecraft renderMc, GuiGraphics renderGraphics, List<WallEntity> buildings,
                                        int width, int height) {
        if (ticks <= 0 || WallConfig.isFrozenTicks(ticks) || buildings.isEmpty() || !Helipad.matches(buildings.get(0))) {
            drawRemainingSeconds(mc, graphics, x, y, ticks);
            return;
        }
        String seconds = Component.translatable("hud.commandable_gunners.helipad.seconds", (ticks + 19) / 20).getString();
        drawRemainingSecondsText(mc, graphics, x, y, seconds);
    }

    // 原界面用同一个上限分配批量订单并统计本次点击已分配的数量。
    @ModifyConstant(method = "handleClick", constant = @Constant(intValue = 40))
    private static int cg$aircraftQueueCapacity(int original, Minecraft mc, List<WallEntity> buildings) {
        return !buildings.isEmpty() && HelipadBindings.supports(buildings.get(0))
                ? HelipadBindings.PRODUCTION_CAPACITY : original;
    }

    @Redirect(method = "drawTooltip", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProduction;lockHintKey()Ljava/lang/String;"))
    private static String cg$padLockHint(UnitProduction unit, Minecraft mc, GuiGraphics graphics,
                                       List<WallEntity> buildings, UnitProduction hovered, boolean locked, boolean paused) {
        return cg$productionLockHint(buildings, unit, unit.lockHintKey());
    }

    @Redirect(method = "handleClick", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProduction;lockMessageKey()Ljava/lang/String;"))
    private static String cg$padLockMessage(UnitProduction unit, Minecraft mc, List<WallEntity> buildings) {
        return cg$productionLockHint(buildings, unit, unit.lockMessageKey());
    }

    // 小窗口里固定宽度的槽会重叠；后画的槽在上面，悬停和点击也要优先命中它。
    @Inject(method = "prodSlotAt", at = @At("HEAD"), cancellable = true)
    private static void cg$frontmostSlot(Minecraft mc, int count, int lead, CallbackInfoReturnable<Integer> cir) {
        var window = mc.getWindow();
        if (count <= 0 || window == null) return;
        int x = guiMouseX(mc), y = guiMouseY(mc);
        if (TacticalPanel.active(mc)) {
            if (TacticalPanel.acceptsClicks()) {
                int width = window.getGuiScaledWidth(), top = TacticalPanel.panelTop(window.getGuiScaledHeight());
                int first = TacticalListScroll.firstProduction(width, count);
                int visible = Math.min(count - first, TacticalListScroll.capacity(width, 0));
                for (int cell = 0; cell < visible; cell++) {
                    if (TacticalPanel.slotHit(x, y, TacticalPanel.gridX(width, cell), TacticalPanel.gridY(width, top, cell))) {
                        cir.setReturnValue(first + cell);
                        return;
                    }
                }
            }
            cir.setReturnValue(-1);
            return;
        }
        for (int i = count - 1; i >= 0; i--) {
            int left = prodSlotX(window.getGuiScaledWidth(), i, count, lead);
            int top = prodSlotY(window.getGuiScaledHeight(), i, count, lead);
            if (x >= left && x < left + SLOT_SIZE && y >= top && y < top + SLOT_SIZE) {
                cir.setReturnValue(i);
                return;
            }
        }
        cir.setReturnValue(-1);
    }

    // 保留建筑原始生产列表和槽位顺序，不在绘制前删掉暂未满足科技条件的单位。
    @Redirect(method = "menuFor", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/client/ProductionMenuClient;hasPrereqFree([Lcn/blockforge/generated/entity_walls/UnitProduction;)Z"))
    private static boolean cg$keepFullList(UnitProduction[] entries) {
        return true;
    }

    @Inject(method = "drawHireSlot", at = @At("HEAD"), cancellable = true)
    private static void cg$hideLegacyHire(Minecraft mc, GuiGraphics graphics, TownCenterEntity site,
                                          int x, int y, boolean hovered, CallbackInfo ci) {
        if (NatoCommandSite.matches(site)) ci.cancel();
    }

    @Inject(method = "drawHireTooltip", at = @At("HEAD"), cancellable = true)
    private static void cg$hideLegacyHireTooltip(Minecraft mc, GuiGraphics graphics, TownCenterEntity site,
                                                 int x, int y, CallbackInfo ci) {
        if (NatoCommandSite.matches(site)) ci.cancel();
    }

    @Inject(method = "handleHireClick", at = @At("HEAD"), cancellable = true)
    private static void cg$skipLegacyHire(Minecraft mc, List<WallEntity> sites, CallbackInfoReturnable<Boolean> cir) {
        if (!sites.isEmpty() && NatoCommandSite.matches(sites.get(0))) cir.setReturnValue(false);
    }

    @Inject(method = "workshopPreview", at = @At("HEAD"), cancellable = true)
    private static void cg$productionPreview(UnitProduction unit, CallbackInfoReturnable<ItemStack> cir) {
        // 机场和停机坪直接画阵营贴图，和对应部署箱保持一致。
        if (CommandPostProduction.isVehicle(unit)
                || (unit.building() == UnitProduction.Building.ARCHERY_RANGE && NatoAirport.isJetRow(unit.entityId()))
                || (unit.building() == UnitProduction.Building.SIEGE_WORKSHOP && HelipadRoster.isHelicopterRow(unit.entityId()))) {
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        // 这两类招募令由迷彩图标和发射器图标叠成，直接画物品才能显示两层。
        if (unit.building() != UnitProduction.Building.BARRACKS || !GeneratedMod.MOD_ID.equals(unit.namespace())) return;
        String path = unit.unitPath();
        if (!path.endsWith("_anti_tank") && !path.endsWith("_air_defense")) return;
        var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(GeneratedMod.MOD_ID, path + "_order"));
        if (item instanceof RiflemanOrder<?>) cir.setReturnValue(item.getDefaultInstance());
    }

    // 留出约三分之一的亮度，深色头盔和制服在暗底上仍能辨认。
    @ModifyConstant(method = "render", constant = @Constant(intValue = 0xC8000000))
    private static int cg$lockedShade(int original) {
        return 0xA8000000;
    }

    // 遮罩、悬停说明和点击都走这个判断。科技满足后仍需通过原有建筑等级检查。
    @Inject(method = "groupLocked", at = @At("HEAD"), cancellable = true)
    private static void cg$technology(List<WallEntity> buildings, UnitProduction unit, CallbackInfoReturnable<Boolean> cir) {
        if (!Prereqs.met(unit.prereqTech(), BuildMaterialsClient.factionMask(), BuildMaterialsClient.smithBits())) {
            cir.setReturnValue(true);
        }
    }

    // 右键取消和左键生产共用同一套格子计算，包含技能列和升级槽。
    @Mixin(value = ProductionMenuClient.class, remap = false)
    public interface SlotAccess {
        @Invoker("skillCount") static int cg$skillCount(List<WallEntity> buildings) { throw new AssertionError(); }
        @Invoker("skillSlotAt") static int cg$skillSlotAt(Minecraft mc, int count) { throw new AssertionError(); }
        @Invoker("upgradeSlotCount") static int cg$upgradeCount(List<WallEntity> buildings, TowerUpgrade[] upgrades) { throw new AssertionError(); }
        @Invoker("aaReloadSlotFor") static boolean cg$reloadSlot(List<WallEntity> buildings, TowerUpgrade[] upgrades) { throw new AssertionError(); }
        @Invoker("leadColumns") static int cg$leadColumns(List<WallEntity> buildings) { throw new AssertionError(); }
        @Invoker("prodSlotAt") static int cg$slotAt(Minecraft mc, int count, int lead) { throw new AssertionError(); }
    }

    @Mixin(value = RtsTowerCommandClientEvents.class, remap = false)
    abstract static class CancelClick {
        @Shadow private static void consumeRelease(int button) { throw new AssertionError(); }

        // 普通右键即将投向地图时先检查生产栏；特殊瞄准模式仍按原逻辑处理。
        @Inject(method = "processMousePress", at = @At(value = "INVOKE", ordinal = 1,
                target = "Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents;selectedMouseBuilding()Lnet/minecraft/world/entity/Entity;"),
                locals = LocalCapture.CAPTURE_FAILHARD, cancellable = true)
        private static void cg$cancelProduction(Minecraft mc, int button, CallbackInfoReturnable<Boolean> cir,
                                                List<WallEntity> selected, boolean panelClicks) {
            if (button != 1 || !panelClicks || selected.isEmpty()) return;
            UnitProduction[] menu = ProductionMenuClient.groupMenu(selected);
            if (menu == null || menu.length == 0) return;
            int skills = SlotAccess.cg$skillCount(selected);
            if (skills > 0 && SlotAccess.cg$skillSlotAt(mc, skills) >= 0) return;
            TowerUpgrade[] upgrades = ProductionMenuClient.towerOptionsFor(selected);
            int offset = SlotAccess.cg$upgradeCount(selected, upgrades)
                    + (SlotAccess.cg$reloadSlot(selected, upgrades) ? 1 : 0);
            int slot = SlotAccess.cg$slotAt(mc, offset + menu.length, SlotAccess.cg$leadColumns(selected));
            int index = slot - offset;
            if (index < 0 || index >= menu.length) return;

            UnitProduction unit = menu[index];
            WallEntity target = null;
            int most = 0;
            for (WallEntity site : selected) {
                int count = UnitProductionQueue.parse(site.productionSync()).count(unit);
                if (count > most) {
                    most = count;
                    target = site;
                }
            }
            // 每次只撤销一个同类订单；锁定的图标也允许取消已有订单。
            if (target != null) ModNetwork.sendProductionDequeue(target.getId(), unit.ordinal(), unit.entityId());
            // 空队列的图标也吃掉右键，避免误设集结点或对背后的建筑下达指令。
            consumeRelease(button);
            cir.setReturnValue(true);
        }
    }

    @Mixin(value = RtsTowerCommandClientEvents.class, remap = false)
    abstract static class PopulationHud {
        // 农田不再提供军队人口，去掉原来的加人口一行，保留农田人数和其他建筑信息。
        @Redirect(method = "renderHud", at = @At(value = "INVOKE", ordinal = 0,
                target = "Lnet/minecraft/network/chat/Component;m_237110_(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"),
                slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=hud.entity_walls.rural.population")))
        private static MutableComponent cg$hideRuralPopulation(String key, Object[] args) {
            return Component.empty();
        }
    }

    @Mixin(value = UnitProduction.class, remap = false)
    abstract static class Hints {
        @Inject(method = {"lockHintKey", "lockMessageKey"}, at = @At("HEAD"), cancellable = true)
        private void cg$trainingRequirement(CallbackInfoReturnable<String> cir) {
            UnitProduction entry = (UnitProduction)(Object)this;
            if (FacilityUpgrade.isEntry(entry)) {
                cir.setReturnValue(FacilityUpgrade.NAME + ".locked");
                return;
            }
            var facility = BarracksRoster.PilotFacility.required(entry);
            String hint = facility == null ? NatoBuildingProgress.trainingHint(entry.prereqTech()) : facility.hint();
            if (hint != null) cir.setReturnValue(hint);
        }
    }
}

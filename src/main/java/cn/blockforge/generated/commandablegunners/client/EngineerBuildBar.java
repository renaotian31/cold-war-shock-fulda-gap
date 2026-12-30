package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.BarbedWireLine;
import cn.blockforge.generated.commandablegunners.DragonTeethLayout;
import cn.blockforge.generated.commandablegunners.EngineerUnit;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.commandablegunners.SandbagWall;
import java.util.ArrayList;
import cn.blockforge.generated.entity_walls.GarrisonManager;
import cn.blockforge.generated.entity_walls.GarrisonRoster;
import cn.blockforge.generated.entity_walls.HywSelectionBridge;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class EngineerBuildBar {
    private static final String LANG = "gui.commandable_gunners.engineer.";
    private static EngineerUnit selected;
    private static RtsBuildEntry blueprint;
    private static Page page = Page.CHOICE;

    public enum Page {
        CHOICE("back"), BUILDINGS("buildings"), DEFENSE("defense");

        private final String label;
        Page(String label) { this.label = label; }
        Component title() { return Component.translatable(LANG + label); }
    }

    private EngineerBuildBar() {}

    private static boolean available(Minecraft mc, EngineerUnit engineer) {
        return engineer.level() == mc.level && engineer.isAlive() && !engineer.isPassenger()
                && !GarrisonRoster.isParkedClient(engineer.getUUID()) && !GarrisonManager.isGarrisonForbidden(engineer)
                && mc.player.getUUID().equals(engineer.getOwnerUUID());
    }

    public static EngineerUnit selectedEngineer(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui) return null;
        var selection = HywSelectionBridge.liveSelection();
        if (selection == null) return null;
        EngineerUnit first = null;
        for (Object unit : selection) if (unit instanceof EngineerUnit engineer && available(mc, engineer)) {
            if (first != null && first.side() != engineer.side()) return null;
            if (first == null) first = engineer;
        }
        return first;
    }

    static List<EngineerUnit> selectedEngineers(Minecraft mc) {
        if (mc.player == null || mc.level == null) return List.of();
        var selection = HywSelectionBridge.liveSelection();
        if (selection == null) return List.of();
        List<EngineerUnit> engineers = new ArrayList<>();
        for (Object unit : selection) if (unit instanceof EngineerUnit engineer && available(mc, engineer)
                && !engineer.isNoAi() && !engineer.isArmyRecallFrozen()) engineers.add(engineer);
        return engineers.stream().distinct().toList();
    }

    public static EngineerUnit unit() { return selected; }
    public static RtsBuildEntry blueprint() { return blueprint; }
    public static Page page() { return page; }

    public static void select(EngineerUnit unit, RtsBuildEntry entry) {
        if (unit != selected) {
            page = Page.CHOICE;
            SandbagWallClient.clear();
            BarbedWireClient.clear();
        }
        selected = unit;
        blueprint = entry;
    }

    public static void open(Page next) {
        SandbagWallClient.clear();
        BarbedWireClient.clear();
        page = next;
        blueprint = null;
    }

    public static boolean sandbagHit(int width, int top, int x, int y) {
        return selected != null && page == Page.DEFENSE && TacticalPanel.lowerCell(width, top, 1).contains(x, y);
    }

    public static boolean wireHit(int width, int top, int x, int y) {
        return selected != null && page == Page.DEFENSE && TacticalPanel.lowerCell(width, top, 2).contains(x, y);
    }

    public static boolean dragonHit(int width, int top, int x, int y) {
        return selected != null && page == Page.DEFENSE && TacticalPanel.lowerCell(width, top, 3).contains(x, y);
    }

    private static List<RtsBuildEntry> entries() {
        return selected == null || page != Page.BUILDINGS ? List.of() : Catalog.BUILDINGS.get(selected.side());
    }

    private static final class Catalog {
        private static final java.util.Map<RtsFaction, List<RtsBuildEntry>> BUILDINGS = java.util.Map.of(
                RtsFaction.NONE, List.of(), RtsFaction.NATO, of(RtsFaction.NATO), RtsFaction.WARSAW, of(RtsFaction.WARSAW));

        private static List<RtsBuildEntry> of(RtsFaction side) {
            return java.util.Arrays.stream(RtsBuildEntry.values())
                    .filter(entry -> entry.category() == RtsBuildEntry.Category.PRODUCTION && RtsFaction.buildingSide(entry) == side)
                    .toList();
        }
    }

    private static TacticalPanel.GridCell choiceCell(int width, int top, boolean defense) {
        int left = TacticalPanel.gridStart(width) + 2, right = TacticalPanel.gridEnd(width);
        int mid = (left + right) / 2;
        return defense ? new TacticalPanel.GridCell(mid + 1, top + 32, right - mid - 1, 20)
                : new TacticalPanel.GridCell(left, top + 32, mid - left - 1, 20);
    }

    public static boolean overGrid(int width, int top, int x, int y) {
        return x >= TacticalPanel.gridStart(width) && x < TacticalPanel.cardStart(width)
                && y >= top + 31 && y < top + TacticalPanel.HEIGHT;
    }

    public static Page pageAt(int width, int top, int x, int y) {
        if (selected == null) return null;
        if (page != Page.CHOICE) {
            return TacticalPanel.lowerCell(width, top, 0).contains(x, y) ? Page.CHOICE : null;
        }
        if (choiceCell(width, top, false).contains(x, y)) return Page.BUILDINGS;
        return choiceCell(width, top, true).contains(x, y) ? Page.DEFENSE : null;
    }

    public static RtsBuildEntry hit(int width, int top, int mouseX, int mouseY) {
        if (selected == null || page == Page.CHOICE) return null;
        var entries = entries();
        int first = TacticalListScroll.first(page, width, entries.size(), 1);
        int end = Math.min(entries.size(), first + TacticalListScroll.capacity(width, 1));
        for (int i = first; i < end; i++) {
            if (TacticalPanel.lowerCell(width, top, i - first + 1).contains(mouseX, mouseY)) return entries.get(i);
        }
        return null;
    }

    public static void render(GuiGraphics gui, Minecraft mc, int width, int top, RtsBuildEntry hover, boolean expanded) {
        if (selected == null) return;
        int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc);
        var pageHover = expanded ? pageAt(width, top, mx, my) : null;
        if (page == Page.CHOICE) {
            drawButton(gui, mc, choiceCell(width, top, false), Page.BUILDINGS.title(), pageHover == Page.BUILDINGS);
            drawButton(gui, mc, choiceCell(width, top, true), Page.DEFENSE.title(), pageHover == Page.DEFENSE);
        } else {
            var back = TacticalPanel.lowerCell(width, top, 0);
            drawButton(gui, mc, back, Component.literal("←"), pageHover == Page.CHOICE);
            if (pageHover == Page.CHOICE) gui.renderTooltip(mc.font, Page.CHOICE.title(), mx, my);
            if (page == Page.DEFENSE) {
                var cell = TacticalPanel.lowerCell(width, top, 1);
                var title = Component.translatable(SandbagWall.LANG + "name");
                boolean over = expanded && sandbagHit(width, top, mx, my);
                var block = SandbagWall.block();
                if (block != null) drawItem(gui, cell, new ItemStack(block), SandbagWallClient.armed(), over);
                else drawButton(gui, mc, cell, title, over);
                if (over) gui.renderTooltip(mc.font, title.copy().append(" · ")
                        .append(Component.translatable(SandbagWall.LANG + "price", SandbagWall.POINTS_PER_CELL)), mx, my);
                var wire = BarbedWireLine.item();
                var wireCell = TacticalPanel.lowerCell(width, top, 2);
                var wireTitle = Component.translatable(BarbedWireLine.LANG + "name");
                boolean overWire = expanded && wireHit(width, top, mx, my);
                if (wire != null) drawItem(gui, wireCell, new ItemStack(wire), BarbedWireClient.armed() && !BarbedWireClient.dragonArmed(), overWire);
                else drawButton(gui, mc, wireCell, wireTitle, overWire);
                if (overWire) gui.renderTooltip(mc.font, wireTitle.copy().append(" · ")
                        .append(Component.translatable(BarbedWireLine.LANG + "price", BarbedWireLine.POINTS_PER_CELL)), mx, my);
                var dragon = DragonTeethLayout.item();
                var dragonCell = TacticalPanel.lowerCell(width, top, 3);
                var dragonTitle = Component.translatable(DragonTeethLayout.LANG + "name");
                boolean overDragon = expanded && dragonHit(width, top, mx, my);
                if (dragon != null) drawItem(gui, dragonCell, new ItemStack(dragon), BarbedWireClient.dragonArmed(), overDragon);
                else drawButton(gui, mc, dragonCell, dragonTitle, overDragon);
                if (overDragon) gui.renderTooltip(mc.font, dragonTitle.copy().append(" · ")
                        .append(Component.translatable(DragonTeethLayout.LANG + "price")), mx, my);
                if (expanded) {
                    SandbagWallClient.readout(gui, mc, width, top);
                    BarbedWireClient.readout(gui, mc, width, top);
                    if (!SandbagWallClient.armed() && !BarbedWireClient.armed()) gui.drawCenteredString(mc.font,
                            Page.DEFENSE.title(), width / 2, top - 22, TacticalPanel.TEXT);
                }
                return;
            }
            var entries = entries();
            TacticalListScroll.show(gui, mc, page, width, top, entries.size(), 1);
            int first = TacticalListScroll.first(page, width, entries.size(), 1);
            int end = Math.min(entries.size(), first + TacticalListScroll.capacity(width, 1));
            for (int i = first; i < end; i++) {
                var cell = TacticalPanel.lowerCell(width, top, i - first + 1);
                drawEntry(gui, cell, entries.get(i), hover);
            }
            if (expanded && entries.isEmpty()) {
                int left = TacticalPanel.gridStart(width), right = TacticalPanel.gridEnd(width);
                String empty = Component.translatable(LANG + "empty").getString();
                gui.drawCenteredString(mc.font, mc.font.plainSubstrByWidth(empty, Math.max(0, right - left - 4)),
                        (left + right) / 2, top + 60, TacticalPanel.MUTED);
            }
        }
        if (!expanded) return;
        var name = Component.translatable(LANG + (selected.side() == RtsFaction.NATO ? "nato" : "warsaw"));
        if (page != Page.CHOICE) name.append(" · ").append(page.title());
        gui.drawCenteredString(mc.font, name, width / 2, top - 32, 0xFFFFFF);
        if (hover == null && blueprint != null) {
            gui.drawCenteredString(mc.font, Component.translatable(LANG + "place"), width / 2, top - 12, 0xFFDBC0);
        }
    }

    private static void drawButton(GuiGraphics gui, Minecraft mc, TacticalPanel.GridCell cell, Component label, boolean hovered) {
        if (cell.width() < 2 || cell.y() >= gui.guiHeight()) return;
        gui.fill(cell.x(), cell.y(), cell.x() + cell.width(), cell.y() + cell.height(), hovered ? 0xff515f31 : 0xff313c1d);
        gui.renderOutline(cell.x(), cell.y(), cell.width(), cell.height(), hovered ? TacticalPanel.TEXT : TacticalPanel.BORDER);
        String text = mc.font.plainSubstrByWidth(label.getString(), Math.max(0, cell.width() - 4));
        gui.drawCenteredString(mc.font, text, cell.x() + cell.width() / 2, cell.y() + 6, TacticalPanel.TEXT);
    }

    private static void drawEntry(GuiGraphics gui, TacticalPanel.GridCell cell, RtsBuildEntry entry, RtsBuildEntry hover) {
        drawItem(gui, cell, new ItemStack(entry.item()), entry == blueprint, entry == hover);
    }

    private static void drawItem(GuiGraphics gui, TacticalPanel.GridCell cell, ItemStack item, boolean chosen, boolean hover) {
        if (cell.width() < 3 || cell.y() >= gui.guiHeight()) return;
        if (chosen || hover) {
            gui.renderOutline(cell.x(), cell.y(), cell.width(), cell.height(), chosen ? 0xFFFFD54F : TacticalPanel.TEXT);
        }
        float scale = Math.min(1f, (cell.width() - 2) / 16f);
        gui.pose().pushPose();
        try {
            gui.pose().translate(cell.x() + (cell.width() - 16 * scale) / 2, cell.y() + (cell.height() - 16 * scale) / 2, 0);
            gui.pose().scale(scale, scale, 1);
            NatoBuildOptions.drawIcon(gui, item, 0, 0);
        } finally {
            gui.pose().popPose();
        }
    }
}

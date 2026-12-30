package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.BuildingRoster;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.client.LordRemoteClient;
import cn.blockforge.generated.entity_walls.client.RtsOverlayRegistration;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.client.freecam.ui.wheel.CommandWheelHandler;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class TacticalPanel {
    public static final int HEIGHT = 81, SLOT = 16, ROW = 22, LIST_ROWS = 2;
    public static final int BORDER = 0xff707d48, TEXT = 0xffedf3d4, MUTED = 0xffbbc49b;
    static final int DARK = 0xff171e0c;
    private static final int GRID = 0xff48532c;
    private static final ResourceLocation BACK = new ResourceLocation(GeneratedMod.MOD_ID, "textures/gui/tactical_panel_background.png");
    private static final String LANG = "hud.commandable_gunners.tactical_panel.";
    private static final RtsBuildEntry[] BUILDINGS = RtsBuildEntry.values();
    private static ClientLevel world;
    private static TacticalTerrain minimap;
    private static int foldOffset;
    private static boolean acceptsClicks = true;

    private TacticalPanel() {}

    public static void foldState(float progress, boolean folded) {
        foldOffset = Math.round((HEIGHT + 24) * progress);
        acceptsClicks = !folded && progress == 0;
    }

    public static int panelTop(int height) { return height - HEIGHT + foldOffset; }
    public static boolean acceptsClicks() { return acceptsClicks; }

    public static boolean hasBlockingInterface(Minecraft mc) {
        return mc.screen != null || mc.getOverlay() != null || CommandWheelHandler.getInstance().isWheelOpen();
    }

    public static boolean active(Minecraft mc) {
        return RtsOverlayRegistration.showsTacticalPanel(mc) && LordRemoteClient.controlledLord() == null;
    }

    public static int mapEnd(int width) { return Math.min(132, width * 18 / 100); }
    public static int cardStart(int width) { return width - Math.min(180, width * 28 / 100); }
    public static int gridStart(int width) { return mapEnd(width) + 22; }
    public static int gridEnd(int width) { return cardStart(width) - 10; }
    public static int columns(int width) { return Mth.clamp((gridEnd(width) - gridStart(width) - 2) / 18, 1, 7); }
    public static int gridX(int width, int index) {
        var cell = lowerCell(width, 0, index);
        return cell.x() + (cell.width() - SLOT) / 2;
    }
    public static int gridY(int width, int top, int index) {
        int row = index / columns(width);
        return row < LIST_ROWS ? top + 34 + row * ROW : top - (row - 1) * ROW;
    }

    static GridCell lowerCell(int width, int top, int index) {
        int start = gridStart(width) + 2, space = Math.max(0, gridEnd(width) - start);
        int columns = columns(width), col = index % columns;
        int left = start + space * col / columns, right = start + space * (col + 1) / columns;
        return new GridCell(left, top + 32 + index / columns * ROW, Math.max(0, right - left - 1), 20);
    }

    record GridCell(int x, int y, int width, int height) {
        boolean contains(int px, int py) {
            return width >= 2 && px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    public static int railX(int width) { return mapEnd(width) + 3; }
    public static int auxX(int width, int index) { return 4 + index * 18; }
    public static int mouseX(Minecraft mc) { return (int)(mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth()); }
    public static int mouseY(Minecraft mc) { return (int)(mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight()); }
    public static boolean slotHit(int x, int y, int left, int top) {
        return x >= left && x < left + SLOT && y >= top && y < top + SLOT;
    }

    public static void draw(GuiGraphics g, Minecraft mc, LivingEntity selected, int width, int top, boolean placement) {
        int right = cardStart(width), left = mapEnd(width), bottom = top + HEIGHT;
        background(g, 0, top, width, HEIGHT);
        g.renderOutline(0, top, width, HEIGHT, BORDER);
        g.fill(left, top, left + 1, bottom, BORDER);
        g.fill(right, top, right + 1, bottom, BORDER);
        drawMap(g, mc, top, left);
        capacity(g, mc, left, top, right);
        g.fill(left + 1, top + 30, right, top + 31, BORDER);
        g.fill(gridStart(width), top + 31, gridStart(width) + 1, bottom, BORDER);
        int columns = columns(width);
        for (int row = 0; row < LIST_ROWS; row++) {
            g.renderOutline(railX(width), top + 34 + row * ROW, SLOT, SLOT, GRID);
            for (int col = 0; col < columns; col++) {
                var cell = lowerCell(width, top, row * columns + col);
                if (cell.width() > 0) {
                    g.fill(cell.x(), cell.y(), cell.x() + cell.width(), cell.y() + cell.height(), 0x502c3918);
                    g.renderOutline(cell.x(), cell.y(), cell.width(), cell.height(), GRID);
                }
            }
        }
        if (selected == null && !placement) {
            // 空位保留，用选中建筑或单位的实际菜单填充。
            cardLine(g, mc, I18n.get(LANG + "nothing"), right + 6, top + 10, width - right - 12, MUTED);
        } else if (selected != null) drawCard(g, mc, selected, right, width, top, placement);
        if (!(selected instanceof BaseCombatEntity)) resourcePoints(g, mc, right + 5, width - 4, top + 42);
    }

    static void resourcePoints(GuiGraphics g, Minecraft mc, int left, int right, int y) {
        var status = RtsFactionClient.capacity();
        if (status == null || status.resourcePoints() < 0 || right <= left + 4) return;
        String text = I18n.get(LANG + "resource", status.resourcePoints());
        int textWidth = mc.font.width(text);
        int width = Math.min(right - left, textWidth + 8);
        float scale = Math.min(1f, (width - 6f) / Math.max(1, textWidth));
        if (scale <= 0) return;
        g.fill(left, y, left + width, y + 13, 0xff252e12);
        g.renderOutline(left, y, width, 13, BORDER);
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(left + (width - textWidth * scale) / 2f, y + (13 - mc.font.lineHeight * scale) / 2f, 0);
            pose.scale(scale, scale, 1);
            g.drawString(mc.font, text, 0, 0, 0xffffd574, false);
        } finally { pose.popPose(); }
    }

    public static void background(GuiGraphics g, int x, int y, int w, int h) {
        g.blit(BACK, x, y, w, h, 0f, 0f, 507, 395, 507, 395);
    }

    private static void capacity(GuiGraphics g, Minecraft mc, int left, int top, int right) {
        var data = RtsFactionClient.capacity();
        boolean east = RtsFactionClient.choice() == RtsFaction.WARSAW;
        metric(g, mc, left, right, top, "vehicles", data == null ? -1 : east ? data.warsawVehicles() : data.natoVehicles(),
                data == null ? 0 : east ? data.warsawVehicleMax() : data.natoVehicleMax());
        metric(g, mc, left, right, top + 10, "population", data == null ? -1 : data.population(), data == null ? 0 : data.populationMax());
        metric(g, mc, left, right, top + 20, "buildings", data == null ? -1 : data.used(), data == null ? 0 : data.max());
    }

    private static void metric(GuiGraphics g, Minecraft mc, int left, int right, int y, String key, int used, int max) {
        int x = left + 4;
        String label = I18n.get(LANG + key);
        String value = used < 0 ? "—" : used + "/" + max;
        int end = right - 5 - mc.font.width(value);
        int start = Math.min(x + mc.font.width(label) + 5, end - 6);
        if (start > x) cardLine(g, mc, label, x, y + 1, start - x - 2, TEXT);
        if (end > start + 2) {
            g.fill(start, y + 2, end - 2, y + 8, DARK);
            int size = Mth.clamp(Math.round((end - 2 - start) * (used < 0 ? 0f : max > 0 ? (float) used / max : used > 0 ? 1f : 0f)), 0, end - 2 - start);
            if (size > 0) g.fill(start, y + 2, start + size, y + 8, used > max ? 0xffd39452 : 0xff9bc345);
            g.renderOutline(start, y + 2, end - 2 - start, 6, BORDER);
        }
        cardLine(g, mc, value, Math.max(x, end), y + 1, right - Math.max(x, end) - 2, TEXT);
    }

    private static void drawCard(GuiGraphics g, Minecraft mc, LivingEntity selected, int left, int right, int top, boolean placement) {
        if (!(selected instanceof BaseCombatEntity)) {
            cardLine(g, mc, selected.getName().getString(), left + 5, top + 6, right - left - 10, TEXT);
        }
        if (selected instanceof WallEntity building) {
            var icon = Items.BRICKS.getDefaultInstance();
            String id = net.minecraft.world.entity.EntityType.getKey(BuildingRoster.type(building)).toString();
            for (RtsBuildEntry entry : BUILDINGS) {
                if (id.equals(BuildingRoster.idForEntry(entry))) { icon = entry.item().getDefaultInstance(); break; }
            }
            g.renderItem(icon, left + 6, top + 19);
            String hp = Mth.ceil(building.getHealth()) + "/" + Mth.ceil(building.getMaxHealth());
            cardLine(g, mc, I18n.get(RtsUnitCards.LANG + "health"), left + 26, top + 18, right - left - 30, MUTED);
            cardLine(g, mc, hp, left + 26, top + 29, right - left - 30, TEXT);
            cardLine(g, mc, "X " + building.getBlockX() + "  Z " + building.getBlockZ(), left + 6, top + 55, right - left - 10, MUTED);
        } else if (selected instanceof BaseCombatEntity unit) {
            var units = placement ? java.util.List.<BaseCombatEntity>of() : TacticalUnitCommands.selection(mc);
            int split = units.isEmpty() ? right : TacticalUnitCommands.startX(right);
            RtsUnitCards.drawTactical(g, mc.font, unit, left + 3, top + 4, split - left - 6, HEIGHT - 8);
            if (!units.isEmpty()) {
                resourcePoints(g, mc, split, right - 3, top + 5);
                TacticalUnitCommands.draw(g, mc, right, top, units);
            }
        } else {
            cardLine(g, mc, Mth.ceil(selected.getHealth()) + "/" + Mth.ceil(selected.getMaxHealth()), left + 6, top + 24, right - left - 10, TEXT);
        }
    }

    private static void cardLine(GuiGraphics g, Minecraft mc, String text, int x, int y, int width, int color) {
        if (width > 0) g.drawString(mc.font, mc.font.plainSubstrByWidth(text, width), x, y, color, false);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) { clear(); world = mc.level; }
        if (world == null || !active(mc)) return;
        if (minimap == null) minimap = new TacticalTerrain(world);
        var p = mc.gameRenderer.getMainCamera().getPosition();
        minimap.width = Math.max(1, mapEnd(mc.getWindow().getGuiScaledWidth()) - 4);
        minimap.height = HEIGHT - 4;
        minimap.cx = p.x;
        minimap.cz = p.z;
        minimap.zoom = .40;
        minimap.tick();
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    private static void clear() {
        if (minimap != null) minimap.close();
        minimap = null;
        world = null;
    }

    private static void drawMap(GuiGraphics g, Minecraft mc, int top, int right) {
        if (minimap == null || world != mc.level || right < 8 || top + 2 >= g.guiHeight()) return;
        g.enableScissor(2, top + 2, right - 2, Math.min(g.guiHeight(), top + HEIGHT - 2));
        g.pose().pushPose();
        try {
            g.pose().translate(2, top + 2, 0);
            minimap.draw(g);
            double dx = minimap.width / (2 * minimap.zoom), dz = minimap.height / (2 * minimap.zoom);
            var area = new net.minecraft.world.phys.AABB(minimap.cx - dx, world.getMinBuildHeight(), minimap.cz - dz,
                    minimap.cx + dx, world.getMaxBuildHeight(), minimap.cz + dz);
            for (var entity : world.getEntities(mc.player, area, e -> e.isAlive() &&
                    (e instanceof WallEntity || e instanceof LivingEntity || e instanceof VehicleEntity))) {
                int x = minimap.x(entity.getX()), y = minimap.y(entity.getZ());
                if (entity instanceof WallEntity) g.fill(x - 2, y - 2, x + 3, y + 3, 0xffeed18b);
                else g.fill(x - 1, y - 1, x + 1, y + 1, entity instanceof VehicleEntity ? 0xff77cce3 : 0xffd2ed96);
            }
            int x = minimap.width / 2, y = minimap.height / 2;
            g.fill(x - 3, y, x + 4, y + 1, TEXT);
            g.fill(x, y - 3, x + 1, y + 4, TEXT);
            g.drawString(mc.font, "N", 3, 3, TEXT, true);
            g.flush();
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
    }
}

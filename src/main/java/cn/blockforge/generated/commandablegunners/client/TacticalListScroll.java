package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;

/** 建造目录、工程兵和单位生产菜单共用的两行滚动窗口。 */
public final class TacticalListScroll {
    private static final int TRACK_WIDTH = 7;
    private static final int TRACK_HEIGHT = TacticalPanel.ROW * (TacticalPanel.LIST_ROWS - 1) + 20;
    private static ClientLevel level;
    private static Object owner;
    private static Layout shown;
    private static int row;
    private static int grab = -1;

    private TacticalListScroll() {}

    public static int capacity(int width, int pinned) {
        return TacticalPanel.columns(width) * TacticalPanel.LIST_ROWS - pinned;
    }

    private static int maxRow(int width, int count, int pinned) {
        int columns = TacticalPanel.columns(width);
        return Math.max(0, (count - capacity(width, pinned) + columns - 1) / columns);
    }

    public static int first(Object menu, int width, int count, int pinned) {
        return Objects.equals(owner, menu) ? Math.min(row, maxRow(width, count, pinned)) * TacticalPanel.columns(width) : 0;
    }

    public static int firstProduction(int width, int count) {
        return owner instanceof WallEntity ? first(owner, width, count, 0) : 0;
    }

    public static void beginFrame(Minecraft mc) {
        if (level != mc.level || shown == null) {
            level = mc.level;
            owner = null;
            row = 0;
            grab = -1;
        } else if (grab >= 0) {
            if (usable(mc) && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
                jump(TacticalPanel.mouseY(mc));
            } else grab = -1;
        }
        shown = null;
    }

    public static void show(GuiGraphics g, Minecraft mc, Object menu, int width, int top, int count, int pinned) {
        if (!Objects.equals(owner, menu)) {
            owner = menu;
            row = 0;
            grab = -1;
        }
        int max = maxRow(width, count, pinned);
        row = Mth.clamp(row, 0, max);
        int thumb = Math.max(8, TRACK_HEIGHT * TacticalPanel.LIST_ROWS / (max + TacticalPanel.LIST_ROWS));
        shown = new Layout(width, top, max, thumb);
        if (!TacticalPanel.acceptsClicks() || max == 0) return;
        int x = shown.x(), y = shown.y(), handle = shown.handleY(row);
        g.fill(x, y, x + TRACK_WIDTH, y + TRACK_HEIGHT, 0xff171e0c);
        g.renderOutline(x, y, TRACK_WIDTH, TRACK_HEIGHT, TacticalPanel.BORDER);
        boolean highlight = grab >= 0 || shown.overTrack(TacticalPanel.mouseX(mc), TacticalPanel.mouseY(mc));
        g.fill(x + 1, handle, x + TRACK_WIDTH - 1, handle + thumb, highlight ? TacticalPanel.TEXT : TacticalPanel.MUTED);
    }

    public static boolean wheel(Minecraft mc, double delta) {
        if (delta == 0 || !usable(mc)) return false;
        int x = TacticalPanel.mouseX(mc), y = TacticalPanel.mouseY(mc);
        if (grab < 0 && (x < TacticalPanel.gridStart(shown.width()) || x >= TacticalPanel.cardStart(shown.width())
                || y < shown.y() || y >= shown.y() + TRACK_HEIGHT)) return false;
        if (grab < 0) {
            int steps = Math.min(shown.max(), (int)Math.ceil(Math.abs(delta)));
            row = Mth.clamp(row + (delta < 0 ? steps : -steps), 0, shown.max());
        }
        return true;
    }

    public static boolean overTrack(Minecraft mc) {
        return usable(mc) && shown.overTrack(TacticalPanel.mouseX(mc), TacticalPanel.mouseY(mc));
    }

    public static void startDrag(Minecraft mc) {
        int y = TacticalPanel.mouseY(mc), handle = shown.handleY(row);
        grab = y >= handle && y < handle + shown.thumb() ? y - handle : shown.thumb() / 2;
        // 在轨道上点按时让滑块直接移到鼠标附近。
        if (y < handle || y >= handle + shown.thumb()) jump(y);
    }

    public static void endDrag(Minecraft mc) {
        if (grab >= 0 && usable(mc)) jump(TacticalPanel.mouseY(mc));
        grab = -1;
    }

    private static void jump(int y) {
        int span = TRACK_HEIGHT - shown.thumb();
        int offset = Mth.clamp(y - shown.y() - grab, 0, span);
        row = Math.round((float)offset * shown.max() / span);
    }

    private static boolean usable(Minecraft mc) {
        if (shown == null || shown.max() == 0 || level != mc.level
                || shown.width() != mc.getWindow().getGuiScaledWidth()
                || shown.top() != TacticalPanel.panelTop(mc.getWindow().getGuiScaledHeight())
                || !TacticalPanel.acceptsClicks() || !TacticalPanel.active(mc) || Freecam.isCameraControlActive()) return false;
        var engineer = EngineerBuildBar.unit();
        if (owner instanceof EngineerBuildBar.Page page) return engineer != null && EngineerBuildBar.page() == page;
        boolean placing = RtsBuildClientEvents.isPlacementActive();
        if (owner instanceof RtsBuildEntry.Category) return engineer == null && placing;
        return owner instanceof WallEntity site && site.isAlive() && site.level() == mc.level && !placing;
    }

    private record Layout(int width, int top, int max, int thumb) {
        int x() { return TacticalPanel.cardStart(width) - TRACK_WIDTH - 1; }
        int y() { return top + 32; }
        int handleY(int row) { return y() + Math.round((float)(TRACK_HEIGHT - thumb) * row / max); }
        boolean overTrack(int x, int y) {
            return x >= x() && x < x() + TRACK_WIDTH && y >= y() && y < y() + TRACK_HEIGHT;
        }
    }
}

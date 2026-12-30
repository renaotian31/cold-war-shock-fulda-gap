package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.RoutePreview;
import cn.blockforge.generated.commandablegunners.client.RouteOverlay.Pin;
import cn.blockforge.generated.commandablegunners.client.TacticalOrders.Order;
import cn.blockforge.generated.commandablegunners.client.TacticalUnits.Symbol;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;

import java.util.List;

public final class TacticalMapScreen extends Screen {
    static final int WHITE = 0xffecf7fc, MUTED = 0xffacc6cf, CYAN = 0xff63e6ff;
    private static final int GOLD = 0xffffcb69, INK = 0xfa0b1a23, LINE = 0xff426474;
    private static final int MENU_WIDTH = 118, MENU_TOP = 19;
    private static final Symbol[] LEGEND = {Symbol.UNIT, Symbol.HOSTILE, Symbol.WILD, Symbol.PLAYER, Symbol.VEHICLE, Symbol.ALLY};
    private enum Gesture { IDLE, SELECT, PAN, SCROLL }
    private Gesture gesture = Gesture.IDLE;
    private final ClientLevel level;
    private final TacticalTerrain map;
    private final TacticalUnits units = new TacticalUnits();
    private final TacticalRoster roster = new TacticalRoster(units);
    private double downX, downY, originX, originZ;
    private long pressed;
    private boolean moved, additive;
    private TacticalOrders menu;
    private int menuX, menuY, rowHeight;
    private String message = "";
    private long messageUntil, pingUntil;
    private int pingX, pingZ;
    private boolean centered;

    public TacticalMapScreen(ClientLevel level) {
        super(Component.translatable("map.commandable_gunners.title"));
        this.level = level;
        map = new TacticalTerrain(level);
    }

    public static boolean available(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && Freecam.isEnabled() && !Freecam.isPlayerControlEnabled();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { map.close(); }

    @Override protected void init() {
        gesture = Gesture.IDLE;
        menu = null;
        map.width = width;
        map.height = height;
        if (!centered) {
            map.zoom = Mth.clamp(width / 190.0, 2, 5);
            home();
            centered = true;
        }
        tick();
    }

    private void home() {
        var pos = minecraft.gameRenderer.getMainCamera().getPosition();
        map.cx = pos.x;
        map.cz = pos.z;
    }

    @Override public void tick() {
        if (!available(minecraft) || minecraft.level != level) { onClose(); return; }
        units.refresh(level);
        roster.layout(width, height);
        map.tick();
    }

    static String text(String key, Object... args) { return I18n.get("map.commandable_gunners." + key, args); }
    private void notice(String msg) { message = msg; messageUntil = Util.getMillis() + 1900; }
    private boolean overHome(double x, double y) { return x >= width - 48 && x < width - 7 && y >= 35 && y < 52; }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && menu != null) { menu = null; return true; }
        if (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (key == GLFW.GLFW_KEY_HOME) { home(); menu = null; return true; }
        if (key == GLFW.GLFW_KEY_A && !hasControlDown()) { units.choose(units.roster, false, false); menu = null; return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!available(minecraft) || gesture != Gesture.IDLE) return true;
        if (menu != null) {
            int index = menuIndex(x, y);
            if (index >= 0 && button == 0) issue(menu.options.get(index));
            menu = null;
            return true;
        }
        if (button != 0 && button != 1) return true;
        if (roster.contains(x, y)) {
            if (button == 0 && roster.grab(x, y)) gesture = Gesture.SCROLL;
            else if (button == 0 && roster.row(x, y) != null) {
                var unit = roster.row(x, y);
                units.choose(List.of(unit), hasShiftDown(), true);
                map.cx = unit.getX();
                map.cz = unit.getZ();
            }
            return true;
        }
        if (overHome(x, y) && button == 0) { home(); return true; }
        if (y >= height - 18) return true;
        pressed = Util.getMillis();
        downX = x;
        downY = y;
        originX = map.cx;
        originZ = map.cz;
        additive = hasShiftDown();
        moved = false;
        gesture = button == 0 ? Gesture.SELECT : Gesture.PAN;
        return true;
    }

    private void drag(double x, double y) {
        if (gesture == Gesture.SCROLL) { roster.drag(y); return; }
        moved |= Math.hypot(x - downX, y - downY) >= 3;
        if (gesture == Gesture.PAN && (moved || Util.getMillis() - pressed >= 250)) {
            map.cx = Mth.clamp(originX - (x - downX) / map.zoom, -29999984, 29999984);
            map.cz = Mth.clamp(originZ - (y - downY) / map.zoom, -29999984, 29999984);
        }
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (gesture != Gesture.IDLE) drag(x, y);
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (gesture == Gesture.IDLE || button != (gesture == Gesture.PAN ? 1 : 0)) return true;
        drag(x, y);
        Gesture done = gesture;
        gesture = Gesture.IDLE;
        if (!available(minecraft)) return true;
        if (done == Gesture.PAN && !moved && Util.getMillis() - pressed < 250) openOrders(x, y);
        if (done == Gesture.SELECT) {
            if (moved) units.box(map, downX, downY, x, y, additive);
            else {
                Entity picked = units.nearest(map, x, y, true);
                units.choose(picked == null ? List.of() : List.of(picked), additive, true);
            }
        }
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double delta) {
        if (gesture != Gesture.IDLE || menu != null) return true;
        if (roster.contains(x, y)) roster.wheel(delta);
        else map.scale(x, y, Math.pow(1.3, delta));
        return true;
    }

    private void openOrders(double x, double y) {
        if (units.selected.isEmpty()) { notice(text("select")); return; }
        menu = new TacticalOrders(map, units, Mth.floor(map.worldX(x)), Mth.floor(map.worldZ(y)), units.nearest(map, x, y, false));
        if (!menu.loaded) notice(text("unloaded"));
        rowHeight = Math.min(18, (height - MENU_TOP - 29) / menuRows());
        int anchor = (int)x + 6;
        if (anchor + menuWidth() > width - 4) anchor = (int)x - 6 - menuWidth();
        menuX = Mth.clamp(anchor, 4, width - menuWidth() - 4);
        menuY = Mth.clamp((int)y - 6, 4, height - menuHeight() - 21);
    }

    private int columns() { return menu.options.size() * 15 > height - MENU_TOP - 29 ? 2 : 1; }
    private int menuRows() { return (menu.options.size() + columns() - 1) / columns(); }
    private int menuWidth() { return MENU_WIDTH * columns(); }
    private int menuHeight() { return MENU_TOP + rowHeight * menuRows() + 3; }
    private int menuIndex(double x, double y) {
        if (x < menuX || x >= menuX + menuWidth() || y < menuY + MENU_TOP || y >= menuY + menuHeight() - 3) return -1;
        int index = (int)((x - menuX) / MENU_WIDTH) * menuRows() + (int)((y - menuY - MENU_TOP) / rowHeight);
        return index < menu.options.size() ? index : -1;
    }
    private void issue(Order order) {
        if (!menu.send(order, map, units)) { notice(text("changed")); return; }
        notice(text("sent", order.label()));
        switch (order) {
            case MOVE, ADVANCE, PATROL, FIRE, UNLOAD, FOLLOW, ATTACK -> {
                pingX = menu.x;
                pingZ = menu.z;
                pingUntil = Util.getMillis() + 2400;
            }
        }
    }

    static void panel(GuiGraphics g, int left, int top, int right, int bottom) {
        g.fill(left + 2, top + 2, right + 2, bottom + 2, 0x60000b12);
        g.fill(left, top, right, bottom, INK);
        g.renderOutline(left, top, right - left, bottom - top, LINE);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!available(minecraft) || minecraft.level != level) return;
        map.draw(g);
        boolean hover = gesture == Gesture.IDLE && menu == null && my < height - 18 && !overHome(mx, my);
        Entity contact = !hover ? null : roster.contains(mx, my) ? roster.row(mx, my) : units.nearest(map, mx, my, false);
        g.drawManaged(() -> {
            drawRoute(g);
            units.draw(g, map, contact);
            if (gesture == Gesture.SELECT && moved) {
                int left = Math.min(mx, (int)downX), top = Math.min(my, (int)downY);
                int w = Math.abs(mx - (int)downX), h = Math.abs(my - (int)downY);
                g.fill(left, top, left + w, top + h, 0x324fe6ff);
                g.renderOutline(left, top, w, h, CYAN);
            }
        });
        roster.draw(g, font, mx, my);
        drawHud(g, mx, my);
        if (menu != null) drawMenu(g, mx, my);
        else if (contact != null) {
            String hp = contact instanceof LivingEntity e ? "   " + TacticalUnits.health(e) : "";
            String info = contact.getName().getString() + hp + "   X " + contact.getBlockX() + "  Z " + contact.getBlockZ();
            g.renderTooltip(font, Component.literal(font.plainSubstrByWidth(info, width - 34)), mx, my);
        }
    }

    private void drawRoute(GuiGraphics g) {
        var plan = RouteOverlay.mapPlan();
        if (plan != null) {
            Pin[] pins = new Pin[plan.marks().size()];
            for (int i = 0; i < pins.length; i++) {
                var mark = plan.marks().get(i);
                Pin pin = pins[i] = new Pin(map.x(mark.point().getX() + .5), map.y(mark.point().getZ() + .5));
                int color = RouteOverlay.color(mark);
                boolean fast = mark.kind() == RoutePreview.Kind.SPRINT;
                if (mark.leader() != 0 && level.getEntity(mark.leader()) instanceof LivingEntity e)
                    RouteOverlay.segment(g, new Pin(map.x(e.getX()), map.y(e.getZ())), pin, color, fast);
                for (int prev : mark.from()) if (prev >= 0 && prev < i) RouteOverlay.segment(g, pins[prev], pin, color, fast);
            }
            for (int i = 0; i < pins.length; i++) {
                var mark = plan.marks().get(i);
                Pin p = pins[i];
                if (p.x() < 0 || p.x() > width || p.y() < 0 || p.y() > height) continue;
                String s = mark.number() + switch (mark.kind()) { case LOAD -> "L"; case UNLOAD -> "U"; default -> ""; };
                int r = font.width(s) / 2 + 3;
                g.fill(p.x() - r, p.y() - 6, p.x() + r, p.y() + 6, INK);
                g.drawString(font, s, p.x() - r + 3, p.y() - 4, RouteOverlay.color(mark), false);
            }
        }
        if (menu != null || Util.getMillis() < pingUntil) {
            int x = map.x((menu == null ? pingX : menu.x) + .5), y = map.y((menu == null ? pingZ : menu.z) + .5);
            g.renderOutline(x - 6, y - 6, 13, 13, INK);
            g.renderOutline(x - 5, y - 5, 11, 11, GOLD);
        }
    }

    private void drawHud(GuiGraphics g, int mx, int my) {
        int wx = Mth.floor(map.worldX(mx)), wz = Mth.floor(map.worldZ(my));
        String coord = "X " + wx + "   Z " + wz;
        int left = width - 42 - font.width(coord);
        panel(g, left, 7, width - 7, 31);
        g.drawString(font, coord, left + 6, 15, WHITE, false);
        g.drawString(font, "N", width - 23, 11, CYAN, false);
        for (int k = 0; k < 5; k++) g.fill(width - 20 - k, 21 + k, width - 19 + k, 22 + k, CYAN);
        panel(g, width - 48, 35, width - 7, 52);
        String home = text("home");
        g.drawString(font, home, width - 27 - font.width(home) / 2, 39, overHome(mx, my) ? WHITE : CYAN, false);
        int bottom = height - 18;
        int length = (int)Math.round(map.grid() * map.zoom);
        int scaleLeft = width - 11 - length;
        g.fill(scaleLeft - 4, bottom - 22, width - 7, bottom - 4, INK);
        g.drawString(font, map.grid() + " m", scaleLeft, bottom - 20, WHITE, false);
        g.fill(scaleLeft, bottom - 9, width - 11, bottom - 8, WHITE);
        for (int end : new int[]{scaleLeft, width - 12}) g.fill(end, bottom - 12, end + 1, bottom - 7, WHITE);
        String[] labels = text("legend").split("\\|");
        int x = 16;
        for (int i = 0; i < Math.min(LEGEND.length, labels.length); i++) {
            int step = font.width(labels[i]) + 20;
            if (x + step > scaleLeft - 9) break;
            g.fill(x - 9, bottom - 22, x + step - 9, bottom - 4, INK);
            TacticalUnits.icon(g, LEGEND[i], x, bottom - 13);
            g.drawString(font, labels[i], x + 8, bottom - 17, WHITE, false);
            x += step;
        }
        g.fill(0, bottom, width, height, 0xff091720);
        g.fill(0, bottom, width, bottom + 1, LINE);
        String selection = text("selected", units.selected.size(), units.roster.size());
        g.drawString(font, selection, 8, bottom + 5, CYAN, false);
        String hint = text("hint");
        int space = width - 26 - font.width(selection);
        if (font.width(hint) > space) hint = text("short");
        if (RouteOverlay.recording()) hint = Component.translatable("message.commandable_gunners.route.hud", RouteOverlay.mapPlan().orders()).getString();
        boolean feedback = Util.getMillis() < messageUntil;
        if (feedback) hint = message;
        hint = font.plainSubstrByWidth(hint, space);
        g.drawString(font, hint, width - 9 - font.width(hint), bottom + 5, feedback || RouteOverlay.recording() ? GOLD : WHITE, false);
    }

    private void drawMenu(GuiGraphics g, int mx, int my) {
        panel(g, menuX, menuY, menuX + menuWidth(), menuY + menuHeight());
        String heading = menu.target == null ? "X " + menu.x + "   Z " + menu.z : menu.target.getName().getString();
        g.drawString(font, font.plainSubstrByWidth(heading, MENU_WIDTH - 12), menuX + 6, menuY + 5, GOLD, false);
        int index = menuIndex(mx, my);
        for (int i = 0; i < menu.options.size(); i++) {
            var order = menu.options.get(i);
            int left = menuX + MENU_WIDTH * (i / menuRows());
            int y = menuY + MENU_TOP + (i % menuRows()) * rowHeight;
            int accent = switch (order) {
                case ATTACK, ADVANCE, FIRE -> 0xffff796e;
                case ROUTE, GO, LOADSTOP, DROPSTOP -> GOLD;
                default -> CYAN;
            };
            g.fill(left + 3, y, left + MENU_WIDTH - 3, y + rowHeight - 1, index == i ? 0xff285262 : 0xff142934);
            g.fill(left + 3, y, left + 5, y + rowHeight - 1, accent);
            g.drawString(font, order.label(), left + 10, y + (rowHeight - 8) / 2, index == i ? accent : WHITE, false);
        }
    }
}

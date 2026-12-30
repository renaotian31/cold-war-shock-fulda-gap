package cn.blockforge.generated.commandablegunners.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

import static cn.blockforge.generated.commandablegunners.client.TacticalMapScreen.*;

/** 列表以行号滚动，拖动滑块和点轨道都可触及第一行与最后一行。 */
final class TacticalRoster {
    private static final int EDGE = 7, TOP = 29, ROW = 23;
    private final TacticalUnits units;
    private int start, visible, right, bottom;
    private double offset;

    TacticalRoster(TacticalUnits units) { this.units = units; }

    void layout(int width, int height) {
        right = Mth.clamp(width / 4, 118, 162);
        visible = Math.min(Math.max(1, units.roster.size()), Mth.clamp((height - 108) / ROW, 2, 11));
        bottom = TOP + visible * ROW;
        start = Mth.clamp(start, 0, max());
    }

    boolean contains(double x, double y) { return x >= EDGE && x < right && y >= EDGE && y < bottom + 3; }
    private int max() { return Math.max(0, units.roster.size() - visible); }
    private int size() { return (bottom - TOP) * visible / Math.max(1, units.roster.size()); }
    private int thumb() { return Mth.clamp(size(), 12, bottom - TOP); }
    private int travel() { return bottom - TOP - thumb(); }
    private int handle() { return TOP + (max() == 0 ? 0 : Math.round(start * (float)travel() / max())); }

    boolean grab(double x, double y) {
        if (max() == 0 || x < right - 10 || y < TOP || y >= bottom) return false;
        offset = y >= handle() && y < handle() + thumb() ? y - handle() : thumb() * .5;
        drag(y);
        return true;
    }

    void drag(double y) {
        start = Mth.clamp((int)Math.round((y - TOP - offset) * max() / Math.max(1, travel())), 0, max());
    }

    void wheel(double delta) { start = Mth.clamp(start - (int)Math.signum(delta), 0, max()); }

    BaseCombatEntity row(double x, double y) {
        if (!contains(x, y) || x >= right - 10 || y < TOP || y >= bottom) return null;
        int index = start + (int)((y - TOP) / ROW);
        return index < units.roster.size() ? units.roster.get(index) : null;
    }

    void draw(GuiGraphics g, Font font, int mx, int my) {
        panel(g, EDGE, EDGE, right, bottom + 3);
        g.fill(EDGE + 1, EDGE + 1, right - 1, TOP - 2, 0xff173341);
        g.fill(EDGE + 1, EDGE + 1, EDGE + 4, TOP - 2, CYAN);
        g.drawString(font, text("roster"), EDGE + 9, EDGE + 6, CYAN, false);
        String count = units.selected.size() + "/" + units.roster.size();
        g.drawString(font, count, right - 6 - font.width(count), EDGE + 6, WHITE, false);
        if (units.roster.isEmpty()) {
            g.drawString(font, text("empty"), EDGE + 7, TOP + 7, MUTED, false);
            return;
        }
        var hover = row(mx, my);
        for (int i = 0; i < visible; i++) {
            var unit = units.roster.get(start + i);
            int top = TOP + i * ROW;
            boolean active = units.selected.contains(unit);
            g.fill(EDGE + 2, top, right - 10, top + ROW - 1, unit == hover ? 0xff315768 : active ? 0xff194657 : 0xff142732);
            if (active) g.fill(EDGE + 2, top, EDGE + 4, top + ROW - 1, CYAN);
            int left = EDGE + 7;
            String hp = TacticalUnits.health(unit);
            int hpX = right - 14 - font.width(hp);
            String name = font.plainSubstrByWidth(unit.getName().getString(), Math.max(0, hpX - left - 4));
            g.drawString(font, name, left, top + 3, active ? CYAN : WHITE, false);
            g.drawString(font, hp, hpX, top + 3, MUTED, false);
            TacticalUnits.bar(g, unit, left, top + 14, right - 14 - left, 5);
        }
        g.fill(right - 9, TOP, right - 2, bottom, 0xff071821);
        if (max() > 0) {
            int y = handle();
            g.fill(right - 8, y, right - 3, y + thumb(), mx >= right - 10 && contains(mx, my) ? WHITE : CYAN);
            g.fill(right - 7, y + thumb() / 2, right - 4, y + thumb() / 2 + 1, 0xff204756);
        }
    }
}

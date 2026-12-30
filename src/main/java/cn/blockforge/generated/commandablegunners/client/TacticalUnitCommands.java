package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.RtsOrders;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.network.ClientPacketHandler;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 单位卡右侧的文字命令。绘制与鼠标点击使用同一组边界。 */
public final class TacticalUnitCommands {
    private static final String LANG = "hud.commandable_gunners.tactical_panel.command.";
    private static final int GAP = 2, HEIGHT = 14, MAX_WIDTH = 28, RIGHT_INSET = 3;
    private static final Command[] BUTTONS = Command.values();

    public enum Command {
        ATTACK("attack", "attackCommand"), STOP("stop", "cancelCommand"), HOLD("hold", "holdToggle"),
        ROUTE("route", null), FACING("facing", null), EXIT("exit", null);

        private final String label, action;
        Command(String label, String action) { this.label = label; this.action = action; }

        public boolean available(List<BaseCombatEntity> units) {
            if (units.isEmpty()) return false;
            if (this == EXIT) return units.stream().anyMatch(Entity::isPassenger);
            return action == null || units.stream().anyMatch(unit -> unit.getActions().stream()
                    .anyMatch(entry -> ("key.hyw." + action).equals(entry.getKeyBindingId())));
        }

        public void run() {
            switch (this) {
                case ATTACK -> HotKeyManager.setCurrentActive("attack");
                case STOP -> {
                    HotKeyManager.setCurrentActive("");
                    ClientPacketHandler.sendCommandPacket("cancel", false);
                    SelectionHandler.ClearAllRendering();
                }
                case HOLD -> {
                    HotKeyManager.setCurrentActive("");
                    ClientPacketHandler.sendCommandPacket("hold", HotKeyManager.getQueueMode());
                }
                case ROUTE -> RtsOrders.Key.ROUTE.send();
                case FACING -> HotKeyManager.setCurrentActive("formation_facing");
                case EXIT -> ClientPacketHandler.sendDismountSelectedPacket();
            }
        }
    }

    private TacticalUnitCommands() {}

    public static List<BaseCombatEntity> selection(Minecraft mc) {
        return SelectionHandler.getInstance().getDistinctSelectedEntities().stream()
                .filter(BaseCombatEntity.class::isInstance).map(BaseCombatEntity.class::cast)
                .filter(unit -> unit.isAlive() && !unit.isRemoved() && unit.level() == mc.level).toList();
    }

    private static int buttonWidth(int width) {
        int available = width - TacticalPanel.cardStart(width) - RIGHT_INSET - GAP;
        return Math.min(MAX_WIDTH, available * 2 / 9);
    }

    static int startX(int width) { return startX(width, buttonWidth(width)); }
    private static int startX(int width, int w) { return w < 5 ? width : width - RIGHT_INSET - GAP - 2 * w; }
    private static int x(int start, int w, int index) { return start + index % 2 * (w + GAP); }
    private static int y(int top, int index) { return top + 23 + index / 2 * (HEIGHT + GAP); }

    public static Command at(int width, int top, int mx, int my) {
        int w = buttonWidth(width);
        if (w < 5) return null;
        int start = startX(width, w);
        for (int i = 0; i < BUTTONS.length; i++) {
            int x = x(start, w, i), y = y(top, i);
            if (mx >= x && mx < x + w && my >= y && my < y + HEIGHT) return BUTTONS[i];
        }
        return null;
    }

    static void draw(GuiGraphics g, Minecraft mc, int width, int top, List<BaseCombatEntity> units) {
        int w = buttonWidth(width);
        if (w < 5) return;
        int start = startX(width, w);
        int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc);
        Command hover = top == g.guiHeight() - TacticalPanel.HEIGHT ? at(width, top, mx, my) : null;
        for (int i = 0; i < BUTTONS.length; i++) {
            Command button = BUTTONS[i];
            boolean enabled = button.available(units), recording = button == Command.ROUTE && RouteOverlay.recording();
            int x = x(start, w, i), y = y(top, i);
            g.fill(x + 1, y + 1, x + w - 1, y + HEIGHT - 1, recording ? 0x90617736 : enabled ? 0x80283117 : 0x80191c12);
            g.renderOutline(x, y, w, HEIGHT, hover == button ? TacticalPanel.TEXT : enabled ? TacticalPanel.BORDER : 0xff48532c);
            String label = I18n.get(LANG + (recording ? "run" : button.label));
            int textWidth = mc.font.width(label);
            float scale = Math.min(1f, (w - 4f) / Math.max(1, textWidth));
            if (scale <= 0) continue;
            var pose = g.pose();
            pose.pushPose();
            try {
                pose.translate(x + (w - textWidth * scale) / 2f, y + (HEIGHT - mc.font.lineHeight * scale) / 2f, 0);
                pose.scale(scale, scale, 1);
                g.drawString(mc.font, label, 0, 0, enabled ? TacticalPanel.TEXT : 0xff9ba086, false);
            } finally { pose.popPose(); }
        }
        if (hover != null) {
            String key = hover == Command.ROUTE ? "map.commandable_gunners." + (RouteOverlay.recording() ? "go" : "route")
                    : LANG + hover.label;
            var tooltip = Component.translatable(key);
            if (!hover.available(units)) tooltip.append(" — ").append(Component.translatable("hud.entity_walls.rts.unit_unavailable"));
            g.renderTooltip(mc.font, tooltip, mx, my);
        }
    }
}

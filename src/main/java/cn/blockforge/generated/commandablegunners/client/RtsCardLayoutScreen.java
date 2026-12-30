package cn.blockforge.generated.commandablegunners.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.ui.TextRtsHud;
import ydmsama.hundred_years_war.client.freecam.ui.wheel.CommandWheelHandler;

/** 拖动和缩放只在这个预览界面生效，不会同时框选单位或发出指令。 */
public final class RtsCardLayoutScreen extends Screen {
    private final boolean avoidOrders;
    private RtsCardLayout layout = RtsCardLayout.saved();
    private Button reset, save;
    private boolean dragging, writeFailed;
    private double grabX, grabY;
    private int toolbarY;

    private RtsCardLayoutScreen(boolean avoidOrders) {
        super(text("edit"));
        this.avoidOrders = avoidOrders;
    }

    public static boolean open(Minecraft mc) {
        if (!TacticalMapScreen.available(mc) || mc.screen != null || mc.getOverlay() != null
                || HotKeyManager.hasBuildingFocus() || CommandWheelHandler.getInstance().isWheelOpen()) return false;
        mc.setScreen(new RtsCardLayoutScreen(RtsUnitCards.highestSelected(mc) == null || TextRtsHud.visibleActions() != null));
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        dragging = false;
        int w = Math.max(20, Math.min(108, (width - 20) / 2));
        reset = addRenderableWidget(Button.builder(text("reset"), b -> {
            layout = null;
            moveToolbar();
        }).bounds(width / 2 - w - 3, 0, w, 20).build());
        save = addRenderableWidget(Button.builder(text("save"), b -> {
            writeFailed = !RtsCardLayout.save(layout);
            if (!writeFailed) onClose();
        }).bounds(width / 2 + 3, 0, w, 20).build());
        moveToolbar();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(RtsUnitCards.LANG + key, args);
    }

    private RtsCardLayout.Bounds bounds() { return RtsCardLayout.bounds(layout, width, height, avoidOrders); }

    private void moveToolbar() {
        var b = bounds();
        toolbarY = 2 * b.y() + b.height() >= height ? 3 : height - 63;
        reset.setY(toolbarY + 37);
        save.setY(toolbarY + 37);
    }

    @Override public void tick() {
        if (!TacticalMapScreen.available(minecraft)) onClose();
    }

    @Override public void render(GuiGraphics g, int mx, int my, float tickDelta) {
        g.fill(0, 0, width, height, 0x68101A22);
        var b = bounds();
        RtsUnitCards.draw(g, font, RtsUnitCards.highestSelected(minecraft), b);
        g.renderOutline(b.x() - 1, b.y() - 1, b.width() + 2, b.height() + 2, 0xFF78D8D8);
        int percent = Math.round(b.scale() * 100);
        g.fill(0, toolbarY, width, toolbarY + 60, 0xC5101C25);
        g.drawCenteredString(font, text("edit"), width / 2, toolbarY + 3, 0xFFEAF6FA);
        g.drawCenteredString(font, text("help"), width / 2, toolbarY + 14, 0xFFB2D3DF);
        g.drawCenteredString(font, writeFailed ? text("save_failed") : text("size", percent),
                width / 2, toolbarY + 25, writeFailed ? 0xFFFF8D87 : 0xFF78D8D8);
        super.render(g, mx, my, tickDelta);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && bounds().contains(mx, my)) {
            var b = bounds();
            dragging = true;
            grabX = mx - b.x();
            grabY = my - b.y();
            return true;
        }
        return false;
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            float scale = layout == null ? bounds().scale() : layout.scale();
            layout = RtsCardLayout.at(width, height, mx - grabX, my - grabY, Math.max(RtsCardLayout.MIN_SCALE, scale));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override public boolean mouseReleased(double mx, double my, int button) {
        if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
            moveToolbar();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override public boolean mouseScrolled(double mx, double my, double delta) {
        if (dragging || !bounds().contains(mx, my)) return false;
        zoom(delta);
        return true;
    }

    private void zoom(double delta) {
        var b = bounds();
        float scale = Mth.clamp(b.scale() + (float)delta * .05F, RtsCardLayout.MIN_SCALE, RtsCardLayout.MAX_SCALE);
        float fitted = RtsCardLayout.fittedScale(width, height, scale);
        if (fitted == b.scale()) return;
        // 围绕卡片中心缩放；靠边时自动限制位置，不让卡片滑出窗口。
        layout = RtsCardLayout.at(width, height, b.x() + (b.width() - RtsCardLayout.WIDTH * fitted) / 2,
                b.y() + (b.height() - RtsCardLayout.HEIGHT * fitted) / 2, scale);
        moveToolbar();
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (!dragging && (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD
                || key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT)) {
            zoom(key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT ? -1 : 1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.commandablegunners.RtsFactionData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import ydmsama.hundred_years_war.client.freecam.Freecam;

/** 按参考图左右排列两张阵营卡片，使用用户提供的深绿色材质。 */
public final class RtsFactionScreen extends Screen {
    private static final ResourceLocation CARD = new ResourceLocation(GeneratedMod.MOD_ID, "textures/gui/rts_faction_card.png");
    private RtsFaction pending = RtsFaction.NONE;
    private int waitTicks;
    private Card nato, warsaw;

    public RtsFactionScreen() { super(Component.translatable("gui.commandable_gunners.faction.title")); }

    @Override protected void init() {
        int h = Math.max(40, Math.min((int)(height * .62F), (width - 36) * 2 / 3));
        int w = Math.max(24, h * 2 / 3);
        int gap = Math.max(8, h / 5);
        int y = (height - h) / 2;
        nato = addRenderableWidget(new Card(width / 2 - gap / 2 - w, y, w, h, RtsFaction.NATO));
        warsaw = addRenderableWidget(new Card(width / 2 + gap / 2, y, w, h, RtsFaction.WARSAW));
        updateButtons();
    }

    private void updateButtons() {
        nato.active = warsaw.active = pending == RtsFaction.NONE;
    }

    private void select(RtsFaction side) {
        if (pending != RtsFaction.NONE) return;
        pending = side;
        waitTicks = 0;
        updateButtons();
        RtsFactionData.request(side);
    }

    void confirmed(RtsFaction side) {
        if (side != RtsFaction.NONE && minecraft != null) minecraft.setScreen(null);
        else if (pending != RtsFaction.NONE) {
            pending = RtsFaction.NONE;
            updateButtons();
        }
    }

    @Override public void tick() {
        // 服务器回应丢失或延迟时重试；重复请求不会覆盖已保存的选择。
        if (pending != RtsFaction.NONE && ++waitTicks >= 60) {
            waitTicks = 0;
            RtsFactionData.request(pending);
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        // 取消就退出指挥视角，下次进入再选，不强行给玩家指定阵营。
        if (pending == RtsFaction.NONE && Freecam.isEnabled()) Freecam.toggle();
        if (pending == RtsFaction.NONE) super.onClose();
    }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(0, 0, width, height, 0xB0000000);
        gui.drawCenteredString(font, title, width / 2, Math.max(4, nato.getY() - 22), 0xF0E8D2);
        super.render(gui, mouseX, mouseY, partialTick);
        if (pending == RtsFaction.NONE && minecraft.player != null && minecraft.player.isCreative()) return;
        var key = pending != RtsFaction.NONE ? "gui.commandable_gunners.faction.wait"
                : "gui.commandable_gunners.faction.survival";
        gui.drawCenteredString(font, Component.translatable(key), width / 2,
                Math.min(height - 10, nato.getY() + nato.getHeight() + 9), 0xD6D3BD);
    }

    private final class Card extends Button {
        private final RtsFaction side;
        Card(int x, int y, int w, int h, RtsFaction side) {
            super(x, y, w, h, Component.translatable(side == RtsFaction.NATO
                    ? "gui.commandable_gunners.faction.nato" : "gui.commandable_gunners.faction.warsaw"),
                    button -> select(side), DEFAULT_NARRATION);
            this.side = side;
        }

        @Override protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            gui.blit(CARD, x, y, w, h, 0, 0, 507, 395, 507, 395);
            boolean highlighted = pending == side || active && isHoveredOrFocused();
            if (highlighted) gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x18FFFFFF);
            gui.renderOutline(x, y, w, h, highlighted ? 0xFFF0D594 : 0xFF78805E);
            gui.drawCenteredString(font, getMessage(), x + w / 2, y + h / 2 - 4, 0xF7F1D9);
        }
    }
}

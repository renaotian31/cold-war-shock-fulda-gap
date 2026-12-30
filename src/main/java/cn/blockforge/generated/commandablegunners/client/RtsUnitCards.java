package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.UnitStance;
import cn.blockforge.generated.commandablegunners.client.UnitWirePortrait.Stance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.freecam.ui.TextRtsHud;
import ydmsama.hundred_years_war.client.freecam.ui.wheel.CommandWheelHandler;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

import static cn.blockforge.generated.commandablegunners.client.RtsCardLayout.HEIGHT;
import static cn.blockforge.generated.commandablegunners.client.RtsCardLayout.WIDTH;

/** 只读取百年战争的当前选中名单和已同步的数据，不改变选兵、命令或服务器逻辑。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class RtsUnitCards {
    private static final int PANEL = 0xDD101C25, LINE = 0xFF43616C, LABEL = 0xFFACC3CC;
    private static final int TEXT = 0xFFEAF6FA, ACCENT = 0xFF78D8D8;
    static final String LANG = "hud.commandable_gunners.unit_card.";

    private RtsUnitCards() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (TacticalPanel.active(mc) || !TacticalMapScreen.available(mc) || mc.screen != null || mc.getOverlay() != null || mc.options.hideGui
                || HotKeyManager.hasBuildingFocus() || CommandWheelHandler.getInstance().isWheelOpen()) return;
        BaseCombatEntity unit = highestSelected(mc);
        if (unit == null) return;
        GuiGraphics g = event.getGuiGraphics();
        var bounds = RtsCardLayout.bounds(RtsCardLayout.saved(), g.guiWidth(), g.guiHeight(),
                TextRtsHud.visibleActions() != null);
        g.drawManaged(() -> draw(g, mc.font, unit, bounds));
    }

    static BaseCombatEntity highestSelected(Minecraft mc) {
        if (mc.level == null) return null;
        BaseCombatEntity best = null;
        int bestLevel = Integer.MIN_VALUE;
        for (var entity : SelectionHandler.getInstance().getDistinctSelectedEntities()) {
            if (!(entity instanceof BaseCombatEntity unit) || !unit.isAlive() || unit.isRemoved()
                    || unit.level() != mc.level || mc.level.getEntity(unit.getId()) != unit) continue;
            int level = unit.getLevel();
            if (best == null || level > bestLevel || level == bestLevel && unit.getId() < best.getId()) {
                best = unit;
                bestLevel = level;
            }
        }
        return best;
    }

    static void draw(GuiGraphics g, Font f, BaseCombatEntity unit, RtsCardLayout.Bounds bounds) {
        draw(g, f, unit, bounds.x(), bounds.y(), bounds.scale(), WIDTH, false);
    }

    static void drawTactical(GuiGraphics g, Font f, BaseCombatEntity unit, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) return;
        // 在不拉伸文字和线稿的前提下，让卡框铺到命令区前。
        int cardWidth = Math.max(WIDTH, Mth.ceil(width * (float) HEIGHT / height));
        float scale = width / (float) cardWidth;
        int top = y + (height - Math.round(HEIGHT * scale)) / 2;
        draw(g, f, unit, x, top, scale, cardWidth, true);
    }

    private static void draw(GuiGraphics g, Font f, BaseCombatEntity unit,
                             int x, int y, float scale, int width, boolean tactical) {
        var stack = g.pose();
        stack.pushPose();
        try {
            stack.translate(x, y, 0);
            stack.scale(scale, scale, 1);
            card(g, f, unit, width, tactical);
        } finally { stack.popPose(); }
    }

    private static void card(GuiGraphics g, Font f, BaseCombatEntity unit, int width, boolean tactical) {
        int divider = width * 4 / 9;
        int fieldX = divider + 6, fieldWidth = width - fieldX - 5;
        Stance stance = unit == null ? Stance.STAND : stance(unit);
        int line = tactical ? TacticalPanel.BORDER : LINE;
        if (!tactical) g.fill(0, 0, width, HEIGHT, PANEL);
        g.fill(2, 2, divider, 65, tactical ? 0x503d4d23 : 0x54233743);
        g.fill(2, 66, width - 2, HEIGHT - 2, tactical ? 0x70404d25 : 0xB211202A);
        g.renderOutline(0, 0, width, HEIGHT, line);
        g.fill(1, 1, divider, 2, tactical ? TacticalPanel.MUTED : ACCENT);
        g.fill(1, 65, width - 1, 66, line);
        g.fill(divider, 3, divider + 1, 65, line);
        UnitWirePortrait.draw(g, stance, 2, 3, divider - 2, 61);

        float health = unit == null ? 20F : unit.getHealth();
        float maxHealth = unit == null ? 20F : unit.getMaxHealth();
        float ratio = health / Math.max(maxHealth, 1F);
        int hpColor = ratio > .60F ? 0xFF98EDAF : ratio > .30F ? 0xFFFFCD73 : 0xFFFF8D87;
        field(g, f, fieldX, 5, fieldWidth, "health", hp(health) + "/" + hp(maxHealth), hpColor);
        field(g, f, fieldX, 25, fieldWidth, "level", Integer.toString(unit == null ? 3 : unit.getLevel()), TEXT);
        String state = switch (stance) {
            case STAND -> "stand";
            case CROUCH -> "crouch";
            case CRAWL -> "crawl";
        };
        field(g, f, fieldX, 45, fieldWidth, "stance", I18n.get(LANG + state), ACCENT);
        String name = shorten(f, unit == null ? I18n.get(LANG + "preview") : unit.getName().getString(), width - 10);
        g.drawString(f, name, (width - f.width(name)) / 2, 69, TEXT, true);
    }

    private static void field(GuiGraphics g, Font f, int x, int y, int maxWidth, String label, String value, int color) {
        g.drawString(f, I18n.get(LANG + label), x, y, LABEL, false);
        int width = f.width(value);
        if (width <= maxWidth) g.drawString(f, value, x, y + 9, color, true);
        else {
            var stack = g.pose();
            stack.pushPose();
            stack.translate(x, y + 9, 0);
            stack.scale((float) maxWidth / width, 1, 1);
            g.drawString(f, value, 0, 0, color, true);
            stack.popPose();
        }
    }

    private static String shorten(Font f, String text, int width) {
        if (f.width(text) <= width) return text;
        return f.plainSubstrByWidth(text, width - f.width("…")) + "…";
    }

    private static String hp(float value) {
        int tenths = Math.max(value > 0 ? 1 : 0, Math.round(value * 10));
        return tenths % 10 == 0 ? Integer.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }

    private static Stance stance(BaseCombatEntity unit) {
        byte posture = UnitStance.of(unit);
        if (posture == UnitStance.CRAWL || unit.getPose() == Pose.SWIMMING && !unit.isInWater()) return Stance.CRAWL;
        if (posture == UnitStance.CROUCH || unit.getPose() == Pose.CROUCHING) return Stance.CROUCH;
        return Stance.STAND;
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.RoutePreview;
import cn.blockforge.generated.commandablegunners.RoutePreview.Kind;
import cn.blockforge.generated.commandablegunners.RoutePreview.Mark;
import cn.blockforge.generated.commandablegunners.RoutePreview.Phase;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import ydmsama.hundred_years_war.client.freecam.Freecam;

import java.util.ArrayList;
import java.util.List;

/** 用自由镜头的投影把命令坐标落到屏幕上。标号始终等大，不受地形遮挡或镜头缩放影响。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class RouteOverlay {
    private static final int INK = 0xF4101C28, CYAN = 0xFF60E6FF, GOLD = 0xFFFFB346;
    private static RoutePreview plan;
    private static ClientLevel world;
    private static Vec3 eye;
    private static final Matrix4f view = new Matrix4f();
    record Pin(int x, int y) {}
    private record Badge(int x, int y, int radius, String text, int color, boolean active) {}

    public static void receive(RoutePreview packet) {
        world = Minecraft.getInstance().level;
        plan = packet.recording() || !packet.marks().isEmpty() ? packet : null;
    }

    private static void clear() { plan = null; world = null; eye = null; }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == world) clear();
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    public static boolean recording() { return plan != null && plan.recording() && visible(); }

    private static boolean visible() {
        var mc = Minecraft.getInstance();
        return plan != null && world != null && mc.level == world && mc.player != null && mc.player.isAlive()
                && !mc.options.hideGui && Freecam.isEnabled() && !Freecam.isPlayerControlEnabled();
    }

    @SubscribeEvent public static void camera(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        eye = null;
        if (!visible() && !VehicleArrows.active()) return;
        eye = event.getCamera().getPosition();
        view.set(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
        if (VehicleArrows.active()) VehicleArrows.renderGround(event);
    }

    private static Pin project(Mark mark, int width, int height) {
        var pos = mark.point();
        double top = 0;
        if (world.hasChunkAt(pos)) {
            var shape = world.getBlockState(pos).getCollisionShape(world, pos);
            if (!shape.isEmpty()) top = shape.max(Direction.Axis.Y);
        }
        return project(Vec3.atBottomCenterOf(pos).add(0, top + .08, 0), width, height);
    }

    private static Pin project(Vec3 position, int width, int height) {
        return project(position, width, height, false);
    }

    private static Vector4f clip(Vec3 position) {
        return view.transform(new Vector4f((float)(position.x - eye.x),
                (float)(position.y - eye.y), (float)(position.z - eye.z), 1));
    }

    static Pin project(Vec3 position, int width, int height, boolean keepOffscreen) {
        Vector4f clip = clip(position);
        if (!clip.isFinite() || (!keepOffscreen && (clip.w < .05F || clip.z < -clip.w))) return null;
        float divisor = Math.max(.05F, Math.abs(clip.w));
        float x = clip.x / divisor, y = clip.y / divisor;
        if (keepOffscreen) {
            x = Math.max(-4, Math.min(4, x));
            y = Math.max(-4, Math.min(4, y));
        } else if (Math.abs(x) > 64 || Math.abs(y) > 64) return null;
        return new Pin(Math.round((1 + x) * .5F * width), Math.round((1 - y) * .5F * height));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hud(RenderGuiEvent.Post event) {
        if (eye == null) return;
        var gui = event.getGuiGraphics();
        gui.drawManaged(() -> {
            if (visible()) draw(gui);
            if (VehicleArrows.active()) VehicleArrows.draw(gui);
        });
        eye = null;
    }

    static RoutePreview mapPlan() {
        return world == Minecraft.getInstance().level ? plan : null;
    }

    static int color(Mark mark) {
        int rgb = switch (mark.kind()) {
            case MOVE -> CYAN;
            case SPRINT -> GOLD;
            case ATTACK -> 0xFFFF7973;
            case PATROL -> 0xFFC6A0FF;
            case LOAD -> 0xFF7AF4A7;
            case UNLOAD -> 0xFFFFB67A;
        };
        return mark.phase() == Phase.QUEUED ? (rgb & 0xFFFFFF) | 0xCA000000 : rgb;
    }

    private static void draw(GuiGraphics g) {
        var font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight();
        var marks = plan.marks();
        Pin[] pins = new Pin[marks.size()];
        List<Badge> badges = new ArrayList<>();
        for (int i = 0; i < pins.length; i++) {
            Mark mark = marks.get(i);
            Pin pin = pins[i] = project(mark, w, h);
            if (pin == null) continue;
            if (mark.leader() != 0 && world.getEntity(mark.leader()) instanceof
                    ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity unit && unit.isAlive()) {
                Pin start = project(unit.getPosition(Minecraft.getInstance().getFrameTime()).add(0, .12, 0), w, h);
                if (start != null) segment(g, start, pin, color(mark), mark.kind() == Kind.SPRINT);
            }
            for (int prev : mark.from()) {
                if (prev >= 0 && prev < i && pins[prev] != null)
                    segment(g, pins[prev], pin, color(mark), mark.kind() == Kind.SPRINT);
            }
        }
        for (int i = 0; i < pins.length; i++) {
            Pin p = pins[i];
            if (p == null || p.x < 0 || p.x > w || p.y < 0 || p.y > h) continue;
            Mark mark = marks.get(i);
            int c = color(mark);
            String label = mark.number() + switch (mark.kind()) {
                case SPRINT -> "»";
                case LOAD -> " L";
                case UNLOAD -> " U";
                default -> "";
            };
            int r = Math.max(7, font.width(label) / 2 + 4);
            int x = Math.max(r + 2, Math.min(w - r - 2, p.x));
            int y = p.y - 14;
            int minY = plan.recording() ? 33 : 9;
            // 折返路线可能多次经过同一位置，依次错开编号，保留真实落点。
            for (int n = 0; n < 9; n++) {
                y = p.y + (n % 2 == 0 ? -1 : 1) * (14 + (n / 2) * 18);
                if (y >= minY && y < h - 8 && fits(badges, x, y, r)) break;
            }
            if (y < minY || y >= h - 8) y = Math.max(minY, Math.min(h - 9, p.y - 14));
            badges.add(new Badge(x, y, r, label, c, mark.phase() == Phase.ACTIVE));
            g.fill(p.x, Math.min(p.y, y), p.x + 1, Math.max(p.y, y), c);
            g.fill(p.x - 3, p.y - 3, p.x + 4, p.y + 4, INK);
            g.fill(p.x - 2, p.y - 2, p.x + 3, p.y + 3, c);
        }
        for (Badge b : badges) {
            int x = b.x, y = b.y, r = b.radius;
            if (b.active) g.fill(x - r - 2, y - 9, x + r + 2, y + 9, 0xFFFFFFFF);
            g.fill(x - r - 1, y - 8, x + r + 1, y + 8, INK);
            g.fill(x - r, y - 7, x + r, y + 7, b.color);
            if (!b.active) g.fill(x - r + 1, y - 6, x + r - 1, y + 6, INK);
            g.drawString(font, b.text, x - font.width(b.text) / 2, y - 4, b.active ? 0xFF101C28 : 0xFFFFFFFF, false);
        }
        if (plan.recording()) {
            var hint = Component.translatable("message.commandable_gunners.route.hud", plan.orders());
            int x = (w - font.width(hint)) / 2;
            g.fill(x - 10, 6, w - x + 8, 22, INK);
            g.fill(x - 10, 6, x - 7, 22, CYAN);
            g.drawString(font, hint, x, 10, 0xFFFFFFFF, false);
        }
    }

    private static boolean fits(List<Badge> badges, int x, int y, int r) {
        for (Badge b : badges)
            if (Math.abs(x - b.x) < r + b.radius + 4 && Math.abs(y - b.y) < 18) return false;
        return true;
    }

    static void segment(GuiGraphics g, Pin a, Pin b, int color, boolean fast) {
        int dx = b.x - a.x, dy = b.y - a.y;
        int len = (int)Math.round(Math.hypot(dx, dy));
        if (len < 6) return;
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(a.x, a.y, 0);
            pose.mulPose(Axis.ZP.rotation((float)Math.atan2(dy, dx)));
            g.fill(0, -2, len, 2, 0xAD101C28);
            g.fill(0, -1, len, 1, color);
            if (len >= 26) {
                int middle = len / 2;
                for (int j = 0; j < (fast ? 2 : 1); j++) {
                    int x = middle + (fast ? j * 5 - 2 : 0);
                    for (int k = 0; k < 5; k++) g.fill(x + k - 2, -5 + k, x + k, 5 - k, color);
                }
            }
        } finally { pose.popPose(); }
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.SandbagWall;
import cn.blockforge.generated.commandablegunners.SandbagWall.Layout;
import cn.blockforge.generated.commandablegunners.SandbagWall.Problem;
import cn.blockforge.generated.commandablegunners.SandbagWallPacket;
import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.client.BuildMaterialsClient;
import cn.blockforge.generated.entity_walls.client.LordRemoteClient;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.utils.CommandPickSanitizer;

import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class SandbagWallClient {
    private static final int BLUE = 0xff78caff, RED = 0xffff6868;
    private static boolean armed, right, left;
    private static ClientLevel world;
    private static Drag drag;
    private static long ticks, noticeUntil, confirmationUntil;
    private static int serial, confirmation;
    private static Problem notice;

    private record Aim(BlockPos feet, boolean top) {}
    private static final class Drag {
        final Aim start;
        final List<UUID> crew;
        Aim end;
        Layout layout;
        Problem terrain = Problem.OK, local = Problem.OK, remote = Problem.OK;
        long inspected = -10, probed = -10;
        int token;
        Drag(Aim start, List<UUID> crew) { this.start = start; this.crew = crew; }
        Problem problem() { return local != Problem.OK ? local : remote; }
    }

    private SandbagWallClient() {}

    public static boolean armed() { return armed; }
    public static void arm(Minecraft mc) {
        clear();
        if (!usable(mc)) return;
        world = mc.level;
        armed = true;
        HotKeyManager.setCurrentActive("");
        BuildMaterialsClient.requestRefresh();
    }
    public static void clear() {
        armed = false; drag = null; world = null; notice = null; confirmation = 0;
    }
    public static boolean cancel(Minecraft mc) {
        if (!armed || mc.screen != null) return false;
        clear();
        return true;
    }
    private static boolean usable(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.player.getAbilities().mayBuild && !mc.options.hideGui && TacticalPanel.active(mc)
                && TacticalPanel.acceptsClicks() && !TacticalPanel.hasBlockingInterface(mc)
                && Freecam.isEnabled() && !Freecam.isPlayerControlEnabled() && LordRemoteClient.controlledLord() == null
                && !RtsBuildClientEvents.skillAimRotationActive && EngineerBuildBar.unit() != null
                && EngineerBuildBar.page() == EngineerBuildBar.Page.DEFENSE;
    }
    private static boolean rotating(Minecraft mc) {
        return Freecam.isCameraControlActive() || GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
    }
    private static boolean overUi(Minecraft mc) {
        return TacticalPanel.mouseY(mc) >= TacticalPanel.panelTop(mc.getWindow().getGuiScaledHeight()) - 16;
    }
    private static List<UUID> crew(Minecraft mc) {
        return EngineerBuildBar.selectedEngineers(mc).stream().map(u -> u.getUUID()).sorted().toList();
    }

    public static boolean mouse(Minecraft mc, int button, int action) {
        boolean r = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        boolean l = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        if (!r && !l) return false;
        if (action == GLFW.GLFW_RELEASE) {
            if (l && left) { left = false; return true; }
            if (r && right) { right = false; finish(mc); return true; }
            return false;
        }
        if (action != GLFW.GLFW_PRESS || !armed || world != mc.level || !usable(mc) || rotating(mc)) return false;
        if (r && confirmation != 0) { right = true; return true; }
        if (l) {
            if (overUi(mc)) { drag = null; return false; }
            clear(); left = true;
            return true;
        }
        right = true;
        drag = null;
        notice = null;
        confirmation = 0;
        if (overUi(mc)) return true;
        var ids = crew(mc);
        if (ids.isEmpty() || ids.size() > SandbagWall.MAX_CREW) { show(Problem.SELECTION); return true; }
        var start = pick();
        if (start == null) { show(Problem.AIM); return true; }
        drag = new Drag(start, ids);
        update(mc, drag, start, false);
        return true;
    }

    private static Aim pick() {
        var camera = Freecam.getFreeCamera();
        if (camera == null) return null;
        var hit = CommandPickSanitizer.sanitizeCommandHitResult(camera.camPick(200, 0, true, false), 200);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return null;
        return new Aim(block.getBlockPos().above(), block.getDirection() == Direction.UP);
    }
    private static void update(Minecraft mc, Drag d, Aim end, boolean fresh) {
        if (end == null) { d.local = Problem.AIM; return; }
        if (fresh || !end.equals(d.end) || ticks - d.inspected >= 5) {
            var next = SandbagWall.layout(mc.level, d.start.feet(), end.feet());
            if (!next.equals(d.layout) || !end.equals(d.end)) { d.remote = Problem.OK; d.token = 0; }
            d.layout = next; d.end = end;
            d.terrain = SandbagWall.inspect(mc.level, d.layout);
            d.inspected = ticks;
        }
        var capacity = RtsFactionClient.capacity();
        var snapshot = BuildMaterialsClient.combined();
        int points = capacity != null && capacity.resourcePoints() >= 0 ? capacity.resourcePoints()
                : snapshot == null ? -1 : snapshot.getOrDefault(BuildCost.Material.valueOf("NATO_SUPPLY"), 0);
        boolean low = points >= 0 && points < d.layout.cost();
        d.local = !d.start.top() ? Problem.AIM : d.terrain != Problem.OK ? d.terrain : low ? Problem.NO_POINTS : Problem.OK;
    }

    private static void finish(Minecraft mc) {
        var d = drag;
        drag = null;
        if (d == null || !armed || mc.level != world || !usable(mc) || rotating(mc) || overUi(mc)) return;
        if (!d.crew.equals(crew(mc))) { show(Problem.SELECTION); return; }
        update(mc, d, pick(), true);
        if (d.local != Problem.OK) { show(d.local); return; }
        confirmation = ++serial;
        confirmationUntil = ticks + 80;
        new SandbagWallPacket(true, confirmation, d.start.feet(), d.end.feet(), d.crew).send();
    }
    private static void show(Problem problem) { notice = problem; noticeUntil = ticks + 65; }
    public static void accept(int token, Problem problem) {
        if (confirmation == token && confirmation != 0) {
            confirmation = 0;
            if (problem == Problem.OK) {
                clear();
                BuildMaterialsClient.requestRefresh();
            } else show(problem);
        } else if (drag != null && drag.token == token && token != 0) drag.remote = problem;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || drag == null) return;
        var mc = Minecraft.getInstance();
        if (world != mc.level || !usable(mc)) { clear(); return; }
        if (!rotating(mc)) update(mc, drag, overUi(mc) ? null : pick(), false);
        if (drag.layout != null) SandbagWallPreview.draw(event, drag.layout, drag.problem() != Problem.OK);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ticks++;
        if (!armed) return;
        var mc = Minecraft.getInstance();
        if (world != mc.level || !usable(mc) || !rotating(mc) && !"".equals(HotKeyManager.getCurrentActive())) { clear(); return; }
        if (confirmation != 0 && ticks >= confirmationUntil) { confirmation = 0; show(Problem.SELECTION); }
        if (drag != null && !drag.crew.equals(crew(mc))) { drag = null; show(Problem.SELECTION); }
        var d = drag;
        if (d == null || d.layout == null || d.local != Problem.OK || rotating(mc)
                || ticks - d.probed < (d.token == 0 ? 5 : 15)) return;
        d.probed = ticks;
        d.token = ++serial;
        new SandbagWallPacket(false, d.token, d.start.feet(), d.end.feet(), d.crew).send();
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear(); right = left = false;
    }

    static void readout(GuiGraphics gui, Minecraft mc, int width, int top) {
        if (!armed || mc.player == null) return;
        var d = drag;
        var layout = d == null ? null : d.layout;
        var problem = d == null ? notice != null && ticks < noticeUntil ? notice : Problem.OK : d.problem();
        Component line = layout == null ? Component.translatable(SandbagWall.LANG + (confirmation != 0 ? "checking" : "drag"))
                : Component.translatable(SandbagWall.LANG + "readout", layout.length(), layout.cost(), d.crew.size());
        text(gui, mc, width, top - 27, line, BLUE);
        if (problem != Problem.OK) text(gui, mc, width, top - 14, Component.translatable(problem.key()), RED);
    }
    private static void text(GuiGraphics gui, Minecraft mc, int width, int y, Component message, int color) {
        String trimmed = mc.font.plainSubstrByWidth(message.getString(), Math.max(1, width - 12));
        int tw = mc.font.width(trimmed);
        int x = (width - tw) / 2;
        gui.fill(x - 3, y - 1, x + tw + 3, y + 10, 0xe513212d);
        gui.drawString(mc.font, trimmed, x, y, color, false);
    }
}

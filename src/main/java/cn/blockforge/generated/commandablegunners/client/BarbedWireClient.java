package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.BarbedWireLine;
import cn.blockforge.generated.commandablegunners.BarbedWireLine.Plan;
import cn.blockforge.generated.commandablegunners.BarbedWireLine.Problem;
import cn.blockforge.generated.commandablegunners.BarbedWirePacket;
import cn.blockforge.generated.commandablegunners.BarbedWirePacket.*;
import cn.blockforge.generated.commandablegunners.DragonTeethLayout;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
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
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.utils.CommandPickSanitizer;

import java.util.*;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class BarbedWireClient {
    static final int RED = 0xffff6565;
    private static final int BLUE = 0xff73baff, GREEN = 0xff68edb8, GOLD = 0xffffd87a;
    private static final Map<Integer, Status> JOBS = new LinkedHashMap<>();
    private static ClientLevel world;
    private static boolean armed, dragon, left, right;
    private static int dragonRows = DragonTeethLayout.DEFAULT_ROWS;
    private static long ticks, noticeUntil, confirmationUntil;
    private static int serial, confirmation;
    private static Problem notice = Problem.OK;
    private static Draft draft, pending;

    private record Status(Progress progress, long changed) {}
    private static final class Draft {
        final List<BlockPos> fixed = new ArrayList<>();
        final List<UUID> crew;
        List<BlockPos> anchors = List.of();
        List<Problem> remoteCells = List.of();
        Plan plan;
        Problem aim = Problem.OK, remote = Problem.OK;
        long sampled = -100, probed = -100;
        int probe, rows;
        Draft(BlockPos first, List<UUID> crew, int rows) { fixed.add(first); this.crew = crew; this.rows = rows; }
        boolean dragon() { return rows != 0; }
    }

    private BarbedWireClient() {}
    public static boolean armed() { return armed; }
    public static boolean dragonArmed() { return armed && dragon; }
    public static void arm(Minecraft mc, boolean dragonMode) {
        clear();
        if (!usable(mc)) return;
        dragon = dragonMode;
        dragonRows = DragonTeethLayout.DEFAULT_ROWS;
        world = mc.level;
        armed = true;
        HotKeyManager.setCurrentActive("");
        BuildMaterialsClient.requestRefresh();
    }
    public static void clear() { armed = false; draft = pending = null; confirmation = 0; notice = Problem.OK; }
    public static boolean cancel(Minecraft mc) {
        if (!armed || mc.screen != null) return false;
        clear();
        return true;
    }
    private static boolean active(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.player.isAlive() && !mc.options.hideGui
                && TacticalPanel.active(mc) && !TacticalPanel.hasBlockingInterface(mc) && Freecam.isEnabled()
                && !Freecam.isPlayerControlEnabled() && LordRemoteClient.controlledLord() == null;
    }
    private static boolean usable(Minecraft mc) {
        return active(mc) && !mc.player.isSpectator() && mc.player.getAbilities().mayBuild
                && TacticalPanel.acceptsClicks() && !RtsBuildClientEvents.skillAimRotationActive
                && EngineerBuildBar.unit() != null && EngineerBuildBar.page() == EngineerBuildBar.Page.DEFENSE;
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
        boolean l = button == GLFW.GLFW_MOUSE_BUTTON_LEFT, r = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if (!l && !r) return false;
        if (action == GLFW.GLFW_RELEASE) {
            if (l && left) { left = false; return true; }
            if (r && right) { right = false; finish(mc); return true; }
            return false;
        }
        if (action != GLFW.GLFW_PRESS || !armed || world != mc.level || !usable(mc) || rotating(mc)) return false;
        if (l) {
            if (right) {
                left = true;
                if (draft != null && !overUi(mc)) {
                    if (dragon) {
                        dragonRows = dragonRows == DragonTeethLayout.MAX_ROWS ? 1 : dragonRows + 2;
                        draft.rows = dragonRows;
                        draft.anchors = List.of();
                        update(mc, draft, pick(), true);
                    } else pin(mc, draft);
                }
                return true;
            }
            if (overUi(mc)) return false;
            if (confirmation == 0) clear();
            left = true;
            return true;
        }
        if (overUi(mc)) return false;
        right = true;
        if (confirmation != 0) return true;
        notice = Problem.OK;
        List<UUID> ids = crew(mc);
        if (ids.isEmpty() || ids.size() > BarbedWireLine.MAX_CREW) { show(Problem.SELECTION); return true; }
        var pos = pick();
        if (pos == null) { show(Problem.AIM); return true; }
        draft = new Draft(pos, ids, dragon ? dragonRows : 0);
        update(mc, draft, pos, true);
        return true;
    }

    private static BlockPos pick() {
        var camera = Freecam.getFreeCamera();
        if (camera == null) return null;
        var hit = CommandPickSanitizer.sanitizeCommandHitResult(camera.camPick(200, 0, true, false), 200);
        return hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
                && (b.getDirection() == Direction.UP || draft != null && !draft.dragon())
                ? b.getBlockPos().above() : null;
    }
    private static void pin(Minecraft mc, Draft d) {
        update(mc, d, pick(), true);
        if (d.aim != Problem.OK || d.plan == null || d.plan.problem() != Problem.OK || d.anchors.size() == d.fixed.size()) return;
        if (d.fixed.size() >= BarbedWireLine.MAX_ANCHORS - 1) { show(Problem.CORNERS); return; }
        d.fixed.add(d.anchors.get(d.anchors.size() - 1));
    }
    private static void update(Minecraft mc, Draft d, BlockPos hit, boolean force) {
        d.aim = Problem.OK;
        if (hit == null) { d.aim = Problem.AIM; return; }
        var last = d.fixed.get(d.fixed.size() - 1);
        var end = BarbedWireLine.snap(last, hit);
        var a = new ArrayList<>(d.fixed);
        if (!last.equals(end)) a.add(end);
        if (!a.equals(d.anchors)) {
            d.anchors = List.copyOf(a);
            d.plan = null; d.remote = Problem.OK; d.remoteCells = List.of(); d.probe = 0;
        }
        if (d.plan == null || force || ticks - d.sampled >= 5) {
            d.plan = d.dragon() ? DragonTeethLayout.plan(mc.level, d.anchors, d.rows, d.crew) : BarbedWireLine.plan(mc.level, d.anchors);
            d.sampled = ticks;
        }
    }
    private static int cost(Draft d) {
        return d.plan.cost(d.dragon());
    }
    private static Problem global(Minecraft mc, Draft d) {
        if (d.aim != Problem.OK) return d.aim;
        if (d.plan == null) return Problem.AIM;
        if (d.plan.overall() != Problem.OK) return d.plan.overall();
        var capacity = RtsFactionClient.capacity();
        var snapshot = BuildMaterialsClient.combined();
        int points = capacity != null && capacity.resourcePoints() >= 0 ? capacity.resourcePoints()
                : snapshot == null ? -1 : snapshot.getOrDefault(BuildCost.Material.valueOf("NATO_SUPPLY"), 0);
        if (points >= 0 && points < cost(d)) return Problem.NO_POINTS;
        return d.remoteCells.isEmpty() ? d.remote : Problem.OK;
    }
    private static Problem problem(Minecraft mc, Draft d) {
        var p = global(mc, d);
        if (p != Problem.OK) return p;
        p = d.plan.problem();
        return p != Problem.OK ? p : d.remote;
    }
    private static void finish(Minecraft mc) {
        var d = draft;
        draft = null;
        if (d == null || !armed || world != mc.level || !usable(mc) || rotating(mc) || overUi(mc)) return;
        if (!d.crew.equals(crew(mc))) { show(Problem.SELECTION); return; }
        update(mc, d, pick(), true);
        var problem = problem(mc, d);
        if (d.aim != Problem.OK || d.plan.problem() != Problem.OK || problem == Problem.NO_POINTS) {
            show(problem); return;
        }
        pending = d;
        confirmation = ++serial;
        confirmationUntil = ticks + 80;
        new BarbedWirePacket(true, confirmation, d.rows, d.anchors, d.crew).send();
    }
    private static void show(Problem p) { notice = p; noticeUntil = ticks + 85; }
    public static void feedback(Feedback reply) {
        if (reply.commit() && confirmation != 0 && reply.token() == confirmation) {
            confirmation = 0; pending = null;
            if (reply.problem() == Problem.OK) { clear(); BuildMaterialsClient.requestRefresh(); }
            else show(reply.problem());
        } else if (!reply.commit() && draft != null && draft.probe == reply.token()) {
            draft.remote = reply.problem();
            draft.remoteCells = reply.cells().size() == draft.plan.length() ? reply.cells() : List.of();
        }
    }
    public static void progress(Progress p) {
        var mc = Minecraft.getInstance();
        if (world != mc.level) { JOBS.clear(); world = mc.level; }
        JOBS.put(p.id(), new Status(p, ticks));
        if (p.phase() != Phase.WORKING) BuildMaterialsClient.requestRefresh();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ticks++;
        var mc = Minecraft.getInstance();
        if (world != mc.level) { clear(); JOBS.clear(); world = mc.level; }
        JOBS.values().removeIf(s -> ticks - s.changed() > (s.progress().phase() == Phase.WORKING ? 240 : 105));
        if (!armed) return;
        if (!usable(mc) || !rotating(mc) && !"".equals(HotKeyManager.getCurrentActive())) { clear(); return; }
        if (confirmation != 0 && ticks >= confirmationUntil) { confirmation = 0; pending = null; show(Problem.BUSY); }
        if (draft != null && !draft.crew.equals(crew(mc))) { draft = null; show(Problem.SELECTION); }
        var d = draft;
        if (d == null || rotating(mc)) return;
        update(mc, d, overUi(mc) ? null : pick(), false);
        if (d.aim != Problem.OK || d.plan.problem() != Problem.OK || ticks - d.probed < (d.probe == 0 ? 5 : 15)) return;
        d.probed = ticks;
        d.probe = ++serial;
        new BarbedWirePacket(false, d.probe, d.rows, d.anchors, d.crew).send();
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear(); JOBS.clear(); right = left = false; world = null;
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (world != mc.level || !active(mc)) return;
        for (var s : JOBS.values()) if (s.progress().phase() == Phase.WORKING) {
            var p = s.progress();
            var colors = new int[p.route().size()];
            for (var part : p.segments()) for (int i = part.first(); i < part.end(); i++) {
                if (i < part.next()) colors[i] = p.dragon() ? 0 : GREEN;
                else colors[i] = i == part.next() && part.problem() != Problem.OK ? RED : BLUE;
            }
            if (p.dragon()) DragonTeethPreview.draw(event, p.route(), i -> colors[i]);
            else SandbagWallPreview.drawWire(event, p.route(), i -> colors[i]);
        }
        var d = draft == null ? pending : draft;
        if (d == null || !usable(mc)) return;
        if (d == draft && !rotating(mc)) update(mc, d, overUi(mc) ? null : pick(), false);
        if (d.plan == null) return;
        var all = d == pending ? Problem.OK : global(mc, d);
        var cells = d.plan.cells().stream().map(BarbedWireLine.Cell::pos).toList();
        java.util.function.IntUnaryOperator colors = i -> {
            if (d == pending) return GOLD;
            return all != Problem.OK || d.plan.problems().get(i) != Problem.OK
                    || !d.remoteCells.isEmpty() && d.remoteCells.get(i) != Problem.OK ? RED : BLUE;
        };
        if (d.dragon()) DragonTeethPreview.draw(event, cells, colors);
        else SandbagWallPreview.drawWire(event, cells, colors);
    }

    static void readout(GuiGraphics gui, Minecraft mc, int width, int top) {
        if (!armed) return;
        Component line;
        Problem p;
        if (confirmation != 0) { line = label(dragon, "checking"); p = Problem.OK; }
        else if (draft != null && draft.plan != null) {
            line = dragon ? label(true, "readout", draft.plan.length(), DragonTeethLayout.GAP, draft.crew.size(), draft.rows, cost(draft))
                    : label("readout", draft.plan.length(), cost(draft), draft.crew.size());
            p = problem(mc, draft);
        } else { line = label(dragon, "drag"); p = ticks < noticeUntil ? notice : Problem.OK; }
        centered(gui, mc, width, top - 28, line, confirmation != 0 ? GOLD : BLUE);
        centered(gui, mc, width, top - 15, p == Problem.OK ? label(dragon, "pin") : reason(dragon, p), p == Problem.OK ? BLUE : RED);
    }
    @SubscribeEvent public static void statusHud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (world != mc.level || !active(mc) || JOBS.isEmpty()) return;
        var jobs = List.copyOf(JOBS.values());
        int which = (int)((ticks / 105) % jobs.size());
        var p = jobs.get(which).progress();
        var gui = event.getGuiGraphics();
        int width = gui.guiWidth();
        // 顶部中央留给单位图标，施工标题和分段进度一起下移。
        int top = 36;
        if (p.phase() != Phase.WORKING) {
            centered(gui, mc, width, top, p.phase() == Phase.FINISHED ? label(p.dragon(), "finished", p.route().size())
                    : label(p.dragon(), "cancelled", reason(p.dragon(), p.problem()), p.refund()), p.phase() == Phase.FINISHED ? GREEN : RED);
            return;
        }
        int total = p.segments().stream().mapToInt(s -> s.next() - s.first()).sum();
        centered(gui, mc, width, top, label(p.dragon(), "working", total, p.route().size(), p.standby(), which + 1, jobs.size()), BLUE);
        int rows = Math.max(1, Math.min(6, (TacticalPanel.panelTop(gui.guiHeight()) - top - 32) / 12));
        int pages = (p.segments().size() + rows - 1) / rows;
        int page = (int)((ticks / 90) % pages);
        for (int i = page * rows; i < Math.min(p.segments().size(), (page + 1) * rows); i++) {
            var s = p.segments().get(i);
            var worker = mc.level.getEntity(s.worker());
            Component who = s.worker() < 0 ? label("nobody") : worker == null ? label("worker", s.worker())
                    : Component.literal(worker.getDisplayName().getString() + " #" + s.worker());
            var text = label(p.dragon(), "segment", i + 1, who, s.next() - s.first(), s.end() - s.first());
            if (s.problem() != Problem.OK) text.append(" · ").append(s.problem() == Problem.BUSY
                    ? label("occupied") : Component.translatable(s.problem().key()));
            centered(gui, mc, width, top + 12 + (i % rows) * 12, text,
                    s.problem() != Problem.OK ? RED : s.next() == s.end() ? GREEN : GOLD);
        }
    }
    private static Component reason(boolean dragonMode, Problem problem) {
        return dragonMode && problem == Problem.MISSING ? label(true, "missing") : Component.translatable(problem.key());
    }
    private static net.minecraft.network.chat.MutableComponent label(boolean dragonMode, String key, Object... args) {
        return Component.translatable((dragonMode ? DragonTeethLayout.LANG : BarbedWireLine.LANG) + key, args);
    }
    private static net.minecraft.network.chat.MutableComponent label(String key, Object... args) {
        return label(false, key, args);
    }
    private static void centered(GuiGraphics gui, Minecraft mc, int width, int y, Component message, int color) {
        String text = mc.font.plainSubstrByWidth(message.getString(), Math.max(1, width - 12));
        int w = mc.font.width(text), x = (width - w) / 2;
        gui.fill(x - 3, y - 1, x + w + 3, y + 10, 0xe513212d);
        gui.drawString(mc.font, text, x, y, color, false);
    }
}

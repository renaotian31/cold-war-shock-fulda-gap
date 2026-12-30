package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.CoverLayout;
import cn.blockforge.generated.commandablegunners.UnitStance;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.TrenchConfig;
import cn.blockforge.generated.commandablegunners.TrenchGeometry;
import cn.blockforge.generated.commandablegunners.TrenchGeometry.Point;
import cn.blockforge.generated.commandablegunners.TrenchPacket;
import cn.blockforge.generated.commandablegunners.TrenchPlan;
import cn.blockforge.generated.commandablegunners.TrenchPlan.Problem;
import cn.blockforge.generated.commandablegunners.TrenchShapeGenerator;
import cn.blockforge.generated.commandablegunners.TrenchShapeGenerator.Shape;
import cn.blockforge.generated.entity_walls.GarrisonManager;
import cn.blockforge.generated.entity_walls.GarrisonRoster;
import cn.blockforge.generated.entity_walls.client.BuildMaterialsClient;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.utils.CommandPickSanitizer;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.*;

/** Idle: no shape. Armed: shape selected (and optionally a press). Dragging: threshold crossed. */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class TrenchClient {
    private static final Shape[] SHAPES = Shape.values();
    private static final String LANG = TrenchPlan.LANG;
    private static final int BLUE = 0xff2e9bff, RED = 0xffff4444;
    private static ClientLevel world;
    private static final Map<UUID, List<TrenchPacket.Post>> POSTS = new HashMap<>();
    private static final Set<Integer> DEPLOYING = new HashSet<>();

    private static void clearPosts() { POSTS.clear(); DEPLOYING.clear(); }
    static boolean deploying(CommandableGunner unit) { return DEPLOYING.contains(unit.getId()); }

    public static void accept(TrenchPacket.Posts update) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level != world) refresh(mc);
        if (update.pending().isEmpty()) POSTS.remove(update.job());
        else POSTS.put(update.job(), update.pending());
        DEPLOYING.clear();
        for (var group : POSTS.values()) for (var post : group) DEPLOYING.add(post.entityId());
    }

    private static void drawPosts(Minecraft mc, RenderLevelStageEvent event) {
        if (POSTS.isEmpty() || mc.level == null || mc.level != world || mc.player == null || !mc.player.isAlive()
                || mc.player.isSpectator() || !Freecam.isEnabled() || Freecam.isPlayerControlEnabled()) return;
        var ghosts = new ArrayList<CoverPreviewRenderer.Ghost>(DEPLOYING.size());
        for (var group : POSTS.values()) for (var post : group) {
            var entity = mc.level.getEntity(post.entityId());
            if (entity != null && (!entity.isAlive() || entity.isPassenger())) continue;
            var unit = entity instanceof CommandableGunner soldier ? soldier : null;
            var slot = new CoverLayout.Slot(post.feet().at(), 0, 0, true, TrenchShapeGenerator.DEPTH, UnitStance.STAND, post.yaw());
            ghosts.add(new CoverPreviewRenderer.Ghost(slot, unit, List.of()));
        }
        CoverPreviewRenderer.drawPosts(event, ghosts);
    }
    private static List<UUID> selection = List.of();
    private static List<CommandableGunner> infantry = List.of();
    private static Shape selected;
    private static Drag drag;
    private static Pending pending;
    private static boolean right, left;
    private static int serial;
    private static long tick, retryAfter;
    private static TrenchConfig.Settings settings;
    private static TrenchPacket.Probe notice;
    private static long noticeUntil, clickUntil;

    private static final class Drag {
        final Point start;
        final ArrayList<Point> ink = new ArrayList<>();
        final long pressed = System.nanoTime();
        Aim initial, testedAim;
        long testedAt = -10;
        Problem testedProblem;
        boolean moved, gap;
        Problem startProblem, aimProblem;
        long inspected = -1, checkedAt = -20;
        int token, checkedSignature;
        List<Point> points = List.of(), inspectedPoints = List.of(), checkedPoints = List.of();
        TrenchPlan.Plan plan;
        TrenchPreviewRenderer.Preview preview;
        TrenchPacket.Probe probe;
        final Map<Long, Problem> issues = new HashMap<>();
        final Map<Long, Long> protectedUntil = new HashMap<>();
        Drag(Point start, Aim initial) { this.start = start; this.initial = initial; ink.add(start); }
    }
    private record Aim(Point point, Problem problem) {}
    private record Pending(TrenchPacket packet, long sent) {}

    private TrenchClient() {}

    private static boolean permits(ClientLevel level, net.minecraft.core.BlockPos p) { return level.getWorldBorder().isWithinBounds(p); }

    private static void refresh(Minecraft mc) {
        List<CommandableGunner> units = List.of();
        List<UUID> ids = List.of();
        if (mc.player != null && mc.level != null && Freecam.isEnabled() && !Freecam.isPlayerControlEnabled()
                && !mc.player.isSpectator() && mc.player.getAbilities().mayBuild) {
            var current = SelectionHandler.getInstance().getSelectedEntities();
            var allowed = new TreeMap<UUID, CommandableGunner>();
            var all = new TreeSet<UUID>();
            for (var entity : current) {
                all.add(entity.getUUID());
                if (entity instanceof CommandableGunner gunner && gunner.level() == mc.level && gunner.isAlive()
                        && !gunner.isPassenger() && !gunner.isNoAi() && !gunner.isArmyRecallFrozen()
                        && !GarrisonRoster.isParkedClient(gunner.getUUID()) && !GarrisonManager.isGarrisonForbidden(gunner)) {
                    allowed.put(gunner.getUUID(), gunner);
                }
            }
            if (allowed.size() <= TrenchGeometry.MAX_WORKERS) {
                units = List.copyOf(allowed.values());
                ids = List.copyOf(all);
            }
        }
        if (mc.level != world || !selection.equals(ids) || !infantry.equals(units)) {
            if (mc.level != world) clearPosts();
            world = mc.level;
            selection = ids;
            settings = null;
            leave();
        }
        infantry = units;
        if (selected != null && (!usable(mc) || !rotating(mc) && !Objects.equals(HotKeyManager.getCurrentActive(), ""))) leave();
    }

    public static boolean blocksCover() { return selected != null || drag != null || pending != null || right; }

    private static void leave() { selected = null; drag = null; pending = null; notice = null; clickUntil = 0; }

    private static boolean usable(Minecraft mc) {
        return !infantry.isEmpty() && mc.player != null && mc.player.isAlive() && !mc.options.hideGui
                && TacticalPanel.active(mc) && TacticalPanel.acceptsClicks() && !TacticalPanel.hasBlockingInterface(mc)
                && !RtsBuildClientEvents.isPlacementActive()
                && (EngineerBuildBar.unit() == null || EngineerBuildBar.page() == EngineerBuildBar.Page.CHOICE);
    }

    // 转动镜头只是暂时不采样鼠标，不是退出战壕工具。中键仍交给原镜头控制。
    private static boolean rotating(Minecraft mc) {
        return Freecam.isCameraControlActive() || GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
    }

    private static TacticalPanel.GridCell cell(int width, int top, int i) {
        boolean engineer = EngineerBuildBar.unit() != null;
        int columns = engineer ? 8 : 4;
        int start = TacticalPanel.gridStart(width) + 2, available = Math.max(0, TacticalPanel.gridEnd(width) - start);
        int a = start + (i % columns) * available / columns, b = start + (i % columns + 1) * available / columns;
        return new TacticalPanel.GridCell(a, top + 32 + (engineer ? 1 : i / columns) * TacticalPanel.ROW, b - a - 1, 20);
    }

    public static void drawBar(GuiGraphics gui, Minecraft mc, int w, int top) {
        if (!usable(mc)) return;
        int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc);
        Component tooltip = null;
        for (int i = 0; i < SHAPES.length; i++) {
            var c = cell(w, top, i);
            if (c.width() < 3) continue;
            var shape = SHAPES[i];
            var label = Component.translatable(LANG + "shape." + shape.key);
            boolean focus = selected == shape, hover = c.contains(mx, my);
            gui.fill(c.x(), c.y(), c.x() + c.width(), c.y() + c.height(), focus ? 0xff19355b : hover ? 0xff4b5c37 : 0xff2d391e);
            gui.renderOutline(c.x(), c.y(), c.width(), c.height(), focus ? BLUE : hover ? TacticalPanel.TEXT : TacticalPanel.BORDER);
            int mid = c.x() + c.width() / 2;
            gui.drawCenteredString(mc.font, shape.mark, mid, c.y() + 2, focus ? 0xffbae3ff : TacticalPanel.TEXT);
            float scale = Math.min(1, (c.width() - 2f) / Math.max(1, mc.font.width(label)));
            gui.pose().pushPose();
            gui.pose().translate(mid, c.y() + 10 + (1 - scale) * 4, 0);
            gui.pose().scale(scale, scale, 1);
            gui.drawCenteredString(mc.font, label, 0, 0, focus ? 0xffbae3ff : TacticalPanel.TEXT);
            gui.pose().popPose();
            if (hover) tooltip = label;
        }
        if (selected != null && settings != null) {
            int mid = (TacticalPanel.gridStart(w) + TacticalPanel.gridEnd(w)) / 2;
            message(gui, mc, w, mid, Math.max(0, top - 14), Component.translatable(LANG + "fixed_size",
                    TrenchShapeGenerator.WIDTH, meters(TrenchShapeGenerator.DEPTH)), 0xffd7ecff);
            var d = drag;
            var errors = d != null && d.moved ? problems(d) : notice != null && tick < noticeUntil ? probeProblems(notice) : Set.<Problem>of();
            var measure = d == null || d.plan == null ? "0" : meters(d.plan.footprint().path().measure());
            var readout = Component.translatable(LANG + (selected == Shape.RING ? "radius" : "length"),
                    Component.translatable(LANG + "shape." + selected.key), measure);
            if (d != null && d.plan != null) readout.append(" · ").append(Component.translatable(LANG + "cost",
                    mc.player != null && mc.player.isCreative() ? 0 : d.plan.footprint().cost()));
            if (pending != null) readout.append(" · ").append(Component.translatable(LANG + "checking"));
            else if (d == null && tick < clickUntil) readout.append(" · ").append(Component.translatable(LANG + "click_cancel"));
            if (!errors.isEmpty()) {
                for (var error : errors) readout.append(" · ").append(Component.translatable(error.key()));
            }
            message(gui, mc, w, mid, Math.max(0, top - 29), readout, errors.isEmpty() ? BLUE : RED);
            if (tooltip == null && my < top - 30) message(gui, mc, w, mx + 16, Math.max(2, my - 19), Component.translatable(LANG + "hint"), 0xffd7ecff);
        }
        if (tooltip != null) gui.renderTooltip(mc.font, tooltip, mx, my);
    }

    private static void message(GuiGraphics g, Minecraft mc, int w, int center, int y, Component text, int color) {
        String line = mc.font.plainSubstrByWidth(text.getString(), Math.max(0, w - 12));
        int tw = mc.font.width(line), x = Mth.clamp(center - tw / 2, 5, Math.max(5, w - tw - 5));
        g.fill(x - 3, y - 1, x + tw + 3, y + 10, 0xe513212d);
        g.drawString(mc.font, line, x, y, color, false);
    }

    static String meters(double distance) {
        double rounded = Math.round(distance * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Long.toString((long)rounded) : String.format(Locale.ROOT, "%.1f", rounded);
    }

    public static boolean cancel(Minecraft mc) {
        if (selected == null || mc.screen != null) return false;
        leave();
        return true;
    }

    public static boolean mouse(Minecraft mc, int button, int action) {
        if (action == GLFW.GLFW_RELEASE) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && left) { left = false; return true; }
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && right) {
                right = false;
                refresh(mc);
                if (rotating(mc)) drag = null; // 转镜头时松开右键，不误提交规划，形状仍然选中。
                else finish(mc);
                return true;
            }
            return false;
        }
        if (action != GLFW.GLFW_PRESS || button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return false;
        boolean leftButton = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        if (leftButton ? left : right) return true;
        refresh(mc);
        if (!usable(mc) || rotating(mc)) return false;
        int top = TacticalPanel.panelTop(mc.getWindow().getGuiScaledHeight());
        int mx = TacticalPanel.mouseX(mc), my = TacticalPanel.mouseY(mc), w = mc.getWindow().getGuiScaledWidth();
        if (leftButton) {
            for (int i = 0; i < SHAPES.length; i++) if (cell(w, top, i).contains(mx, my)) {
                left = true;
                // 同一形状再次点击仍然保留蓝框；只有取消或切换才清除当前手势。
                if (selected != SHAPES[i]) {
                    if (settings == null) settings = TrenchConfig.settings();
                    leave();
                    selected = SHAPES[i];
                    HotKeyManager.setCurrentActive("");
                    BuildMaterialsClient.requestRefresh();
                }
                return true;
            }
            if (selected == null) return false;
            leave();
            // 面板上的原按钮（包含收起）仍可在同一次点击时使用。
            if (my >= top || mx >= w - 19 && my >= top - 18) return false;
            left = true;
            return true;
        }
        if (selected == null || overUi(mc)) return false;
        right = true; pending = null; notice = null; clickUntil = 0;
        var anchor = TrenchGeometry.origin(TrenchGeometry.leader(infantry));
        double ground = TrenchPlan.ground(mc.level, anchor);
        var start = Point.of(Double.isFinite(ground) && Math.abs(ground - anchor.y) <= 3 ? new Vec3(anchor.x, ground, anchor.z) : anchor);
        drag = new Drag(start, pick(mc));
        return true;
    }

    private static Aim pick(Minecraft mc) {
        var camera = Freecam.getFreeCamera();
        if (camera == null || mc.level == null) return null;
        var hit = CommandPickSanitizer.sanitizeCommandHitResult(camera.camPick(200, 0, true, false), 200);
        if (!(hit instanceof BlockHitResult result) || hit.getType() != HitResult.Type.BLOCK) return null;
        var loc = SableEntityRotationCompat.projectCommandPositionToWorld(mc.level, result.getLocation());
        // 保留实际指向的面；贴着边界时向被击中的方块内取样，避免取到墙后的格子。
        var dir = result.getDirection();
        loc = loc.add(-dir.getStepX() * .022, 0, -dir.getStepZ() * .022);
        return new Aim(Point.of(loc), dir == Direction.UP ? null : Problem.GROUND);
    }

    private static void sampleInk(Minecraft mc, Drag d, Point end) {
        if (end == null) return;
        Vec3 target = end.at();
        var last = d.ink.get(d.ink.size() - 1).at();
        double gap = target.subtract(last).horizontalDistance();
        // 输入掉帧可以补齐小段，但不能跨过视线中断或从远处凭空接上一段。
        d.gap = gap > 4 || d.ink.size() >= TrenchGeometry.MAX_POINTS - 1;
        if (!d.gap && d.aimProblem == null) {
            while (gap >= TrenchShapeGenerator.FREEHAND_SPACING && d.ink.size() < TrenchGeometry.MAX_POINTS - 1) {
                var step = last.lerp(target, TrenchShapeGenerator.FREEHAND_SPACING / gap);
                double y = TrenchPlan.ground(mc.level, step);
                if (!Double.isFinite(y)) { d.gap = true; break; }
                var p = Point.of(new Vec3(step.x, y, step.z));
                int n = d.ink.size();
                if (n > 1 && p.at().subtract(d.ink.get(n - 2).at()).horizontalDistance() < .52) {
                    d.ink.remove(n - 1);
                } else if (p.equals(d.ink.get(n - 1))) { d.gap = true; break; }
                else d.ink.add(p);
                last = d.ink.get(d.ink.size() - 1).at();
                gap = target.subtract(last).horizontalDistance();
            }
        }
        var wire = new ArrayList<>(d.ink);
        if (!d.gap && gap >= .20 && gap <= TrenchShapeGenerator.MAX_HAND_STEP) wire.add(end);
        var next = List.copyOf(wire);
        if (!d.points.equals(next)) d.points = next;
    }

    private static void update(Minecraft mc, Drag d, boolean overUi) {
        Aim aim = overUi ? null : pick(mc);
        if (!d.moved) {
            if (d.initial == null) d.initial = aim;
            if (aim == null || d.initial == null || aim.point.at().subtract(d.initial.point.at()).horizontalDistanceSqr()
                    <= settings.thresholdBlocks() * settings.thresholdBlocks()) return;
            d.moved = true;
        }
        var permits = (java.util.function.Predicate<net.minecraft.core.BlockPos>)(p -> permits(mc.level, p));
        if (aim != null && (!aim.equals(d.testedAim) || tick - d.testedAt >= 8)) {
            d.testedProblem = aim.problem == null ? TrenchPlan.controlProblem(mc.level, aim.point.at(), permits) : aim.problem;
            d.testedAim = aim; d.testedAt = tick;
        }
        d.aimProblem = aim == null ? Problem.NO_AIM : d.testedProblem;
        if (aim != null) {
            if (selected == Shape.FREEHAND) sampleInk(mc, d, aim.point);
            else {
                d.gap = false;
                if (d.points.size() != 2 || !d.points.get(1).equals(aim.point)) d.points = List.of(d.start, aim.point);
            }
        }
        if (d.points.size() < 2) {
            d.plan = null; d.preview = null;
            return;
        }
        boolean changed = !d.points.equals(d.inspectedPoints);
        if (changed || d.plan == null || tick - d.inspected >= 8) {
            var plan = TrenchPlan.inspect(mc.level, TrenchGeometry.layout(selected, d.points, settings), permits);
            boolean terrainChanged = d.plan == null || plan.signature() != d.plan.signature() || !plan.problems().equals(d.plan.problems());
            d.startProblem = TrenchPlan.controlProblem(mc.level, d.start.at(), permits);
            d.plan = plan; d.inspectedPoints = d.points;
            d.inspected = tick;
            if (changed || terrainChanged) {
                var columns = new HashSet<Long>();
                double reach = settings.maxDistanceFromSquad();
                for (var c : plan.columns()) if (infantry.stream().noneMatch(u -> u.position().subtract(c.stand()).horizontalDistanceSqr() <= reach * reach
                        && Math.abs(u.getY() - c.surface()) <= 32)) columns.add(c.key());
                d.preview = TrenchPreviewRenderer.prepare(mc.level, plan, settings, Set.copyOf(columns));
                if (d.probe != null && d.checkedSignature != plan.signature()) { d.probe = null; d.issues.clear(); }
            }
        }
    }

    private static Set<Problem> probeProblems(TrenchPacket.Probe probe) {
        var errors = new LinkedHashSet<>(probe.problems());
        for (var issue : probe.issues()) errors.add(issue.problem());
        return errors;
    }

    private static Set<Problem> problems(Drag d) {
        var errors = new LinkedHashSet<Problem>();
        if (d.startProblem != null) errors.add(d.startProblem);
        if (d.aimProblem != null) errors.add(d.aimProblem);
        if (d.gap) errors.add(Problem.HAND_GAP);
        if (d.plan != null) errors.addAll(d.plan.problems());
        if (d.preview != null && !d.preview.outOfRange().isEmpty()) errors.add(Problem.TOO_FAR);
        if (d.probe != null && d.checkedPoints.equals(d.points)) errors.addAll(probeProblems(d.probe));
        if (d.plan != null && d.plan.columns().stream().anyMatch(c -> d.protectedUntil.getOrDefault(c.key(), -1L) >= tick)) errors.add(Problem.PROTECTED);
        return errors;
    }

    private static boolean overUi(Minecraft mc) {
        return TacticalPanel.mouseY(mc) >= TacticalPanel.panelTop(mc.getWindow().getGuiScaledHeight()) - 16;
    }

    private static void finish(Minecraft mc) {
        var d = drag;
        drag = null;
        if (d == null || selected == null) return;
        update(mc, d, overUi(mc));
        if (!d.moved) {
            // 短按取消本次手势；长按没跨过阈值也不下令，并回到可重试状态。
            if ((System.nanoTime() - d.pressed) / 1_000_000L <= settings.clickTimeoutMs()) clickUntil = tick + 28;
            return;
        }
        if (d.plan == null || !d.plan.valid() || !problems(d).isEmpty()) return;
        var request = new TrenchPacket(false, ++serial, d.plan.signature(), selected, d.points, workerIds());
        if (d.probe != null && d.probe.signature() == request.signature() && d.checkedPoints.equals(d.points) && tick - d.checkedAt < 12) {
            submit(request);
        } else {
            pending = new Pending(request, -1);
            sendPending();
        }
    }

    private static List<UUID> workerIds() { return infantry.stream().map(CommandableGunner::getUUID).toList(); }

    private static void submit(TrenchPacket request) {
        new TrenchPacket(true, ++serial, request.signature(), request.shape(), request.points(), request.units()).send();
    }

    private static void sendPending() {
        if (pending != null && pending.sent < 0 && tick >= retryAfter) {
            pending.packet.send();
            pending = new Pending(pending.packet, tick);
            retryAfter = tick + 5;
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        drawPosts(mc, event);
        if (drag == null) return;
        if (mc.level != world || !usable(mc)) { leave(); return; }
        var d = drag;
        if (!rotating(mc)) update(mc, d, overUi(mc));
        if (d.preview == null || d.plan == null) return;
        boolean allRed = d.startProblem != null || d.aimProblem == Problem.NO_AIM || d.gap || d.plan.footprint().tooLong()
                || d.plan.footprint().path().tooShort();
        boolean same = d.probe != null && d.checkedPoints.equals(d.points);
        if (same && d.probe.issues().isEmpty() && !d.probe.problems().isEmpty()) allRed = true;
        TrenchPreviewRenderer.draw(event, d.preview, same ? d.issues : Map.of(), d.protectedUntil, tick, allRed, d.aimProblem);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        tick++;
        var mc = Minecraft.getInstance();
        refresh(mc);
        if (pending != null && pending.sent >= 0 && tick - pending.sent > 40) {
            notice = new TrenchPacket.Probe(0, 0, List.of(), List.of(Problem.CHANGED));
            noticeUntil = tick + 50;
            pending = null;
        }
        sendPending();
        var d = drag;
        if (d == null || d.plan == null || !d.plan.valid() || d.gap || d.aimProblem != null || d.startProblem != null
                || tick < retryAfter || d.checkedPoints.equals(d.points) && tick - d.checkedAt < 16) return;
        d.protectedUntil.values().removeIf(t -> t < tick);
        if (!d.checkedPoints.equals(d.points)) { d.probe = null; d.issues.clear(); }
        d.checkedPoints = d.points;
        d.checkedAt = tick;
        d.checkedSignature = d.plan.signature();
        d.token = ++serial;
        retryAfter = tick + 5;
        new TrenchPacket(false, d.token, d.checkedSignature, selected, d.checkedPoints, workerIds()).send();
    }

    public static void accept(TrenchPacket.Probe reply) {
        refresh(Minecraft.getInstance());
        if (pending != null && reply.token() == pending.packet.token()) {
            var request = pending.packet;
            pending = null;
            if (reply.signature() == request.signature() && reply.issues().isEmpty() && reply.problems().isEmpty()) submit(request);
            else {
                notice = reply.issues().isEmpty() && reply.problems().isEmpty()
                        ? new TrenchPacket.Probe(reply.token(), reply.signature(), List.of(), List.of(Problem.CHANGED)) : reply;
                noticeUntil = tick + 50;
            }
            return;
        }
        var d = drag;
        if (d == null || d.token != reply.token()) return;
        d.probe = reply;
        d.issues.clear();
        for (var issue : reply.issues()) {
            d.issues.put(issue.column(), issue.problem());
            if (issue.problem() == Problem.PROTECTED) d.protectedUntil.put(issue.column(), tick + 24);
        }
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearPosts();
        leave(); right = left = false; world = null; settings = null;
        selection = List.of(); infantry = List.of(); retryAfter = 0;
    }
}

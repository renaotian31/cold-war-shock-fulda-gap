package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.BarbedWireLine.Problem;
import cn.blockforge.generated.commandablegunners.BarbedWirePacket.Phase;
import cn.blockforge.generated.entity_walls.BuilderWorkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.navigation.BaseCombatNavigation;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFormationManager;
import ydmsama.hundred_years_war.main.entity.utils.PathingTaskManagerRegistry;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;

import java.util.*;

/** 工单独立于普通移动命令队列。只在服务器推进一次，临时寻路失败不丢失进度。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class DefenseWork {
    private static final List<Job> JOBS = new ArrayList<>();
    private static final Map<BaseCombatEntity, Worker> WORKERS = new HashMap<>();
    private static final Map<UUID, Long> ORDERS = new HashMap<>(), PROBES = new HashMap<>();
    private static final TicketType<Integer> MARCH = TicketType.create("commandable_gunners:engineer", Integer::compare, 60);
    private static int serial;
    private DefenseWork() {}

    static boolean throttled(ServerPlayer player, boolean commit) {
        var rate = commit ? ORDERS : PROBES;
        long clock = player.server.getTickCount();
        Long last = rate.get(player.getUUID());
        if (last != null && clock - last < 4) return true;
        rate.put(player.getUUID(), clock);
        return false;
    }

    static List<EngineerUnit> selected(ServerPlayer player, List<UUID> requested) {
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        var units = selection.getEntities().stream().filter(EngineerUnit.class::isInstance).map(EngineerUnit.class::cast)
                .filter(u -> TrenchWork.infantry(u) && player.getUUID().equals(u.getOwnerUUID()) && RtsOrders.allowed(player, u))
                .distinct().toList();
        var ids = new HashSet<>(requested);
        if (units.isEmpty() || units.size() != ids.size() || ids.size() != requested.size()
                || units.stream().anyMatch(u -> !ids.contains(u.getUUID()) || u.side() != units.get(0).side())) return List.of();
        return units;
    }

    static boolean busy(ServerPlayer player, List<EngineerUnit> units) {
        // 防线间改派只计算仍会留下队员的工单；不接管战壕或已在建筑内固定的人员。
        var selected = new HashSet<>(units);
        return JOBS.stream().filter(j -> j.player == player && j.crew.stream().anyMatch(w -> !selected.contains(w.unit))).count() >= 4
                || units.stream().anyMatch(u -> TrenchWork.assigned(u) || BuilderWorkManager.isBuilderFixed(u));
    }
    static boolean controls(BaseCombatEntity unit) { return !unit.level().isClientSide && WORKERS.containsKey(unit); }
    static boolean hammering(EngineerUnit unit) {
        var w = WORKERS.get(unit);
        return w != null && w.hammerUntil > w.job.level.getGameTime();
    }
    static boolean reserves(ServerLevel level, AABB box) {
        for (var job : JOBS) if (job.level == level && job.bounds.intersects(box)) {
            for (AABB occupied : job.footprints) if (occupied.intersects(box)) return true;
        }
        return false;
    }

    static boolean plannedWire(ServerLevel level, BlockPos pos) {
        for (var job : JOBS) if (job.level == level && job.wireCells.contains(pos)) return true;
        return false;
    }

    // 只负责占用移动控制权；服务器工单不靠普通命令是否仍在队首来判定存活。
    static final class WorkGoal extends Goal {
        final EngineerUnit unit;
        WorkGoal(EngineerUnit unit) { this.unit = unit; setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK)); }
        @Override public boolean canUse() { return controls(unit); }
        @Override public boolean canContinueToUse() { return controls(unit); }
    }

    private static final class Part {
        final int first, end;
        int next, layer, lastWorker = -1;
        Worker worker;
        Problem problem = Problem.OK;
        Part(int first, int end) { this.first = this.next = first; this.end = end; }
        boolean done() { return next == end; }
    }
    private static final class Worker {
        final Job job;
        final EngineerUnit unit;
        Part part;
        long next, hammerUntil, moved, nextTicket, progress;
        int attempt;
        double closest;
        Vec3 mark;
        BlockPos stand, destination;
        Worker(Job job, EngineerUnit unit) {
            this.job = job; this.unit = unit;
            mark = unit.position();
        }
        void resetWalk(long now) {
            stand = destination = null;
            moved = progress = now;
            closest = Double.POSITIVE_INFINITY;
            attempt = 0;
            mark = unit.position();
            unit.stopActiveMovementIntent();
        }
        void assign(Part p) {
            if (part != null) part.worker = null;
            part = p;
            if (p != null) { p.worker = this; p.lastWorker = unit.getId(); p.problem = Problem.OK; }
            next = job.level.getGameTime();
            resetWalk(next);
        }
    }
    private static final class Job {
        final int id = ++serial;
        final ServerPlayer player;
        final ServerLevel level;
        final SandbagWall.Layout wall;
        final boolean dragon;
        final List<BlockPos> route = new ArrayList<>();
        final Set<BlockPos> wireCells;
        final List<AABB> footprints = new ArrayList<>();
        final List<BlockState> states = new ArrayList<>();
        final List<Worker> crew = new ArrayList<>();
        final List<Part> parts = new ArrayList<>();
        final AABB bounds;
        final int paid;
        int placed;
        long nextSync, nextWireSearch;
        Job(ServerPlayer player, SandbagWall.Layout wall, BarbedWireLine.Plan plan, boolean dragon, int paid) {
            this.player = player; level = player.serverLevel(); this.wall = wall; this.dragon = dragon;
            this.paid = paid;
            if (wall != null) {
                bounds = wall.bounds();
                for (int i = 0; i < wall.length(); i++) {
                    route.add(wall.cell(i, 0, 0));
                    footprints.add(wall.slice(i));
                    states.add(SandbagWall.block().defaultBlockState());
                }
            } else {
                bounds = plan.bounds().expandTowards(0, 1, 0);
                for (var c : plan.cells()) {
                    route.add(c.pos());
                    footprints.add(dragon ? DragonTeethLayout.clearance(c.pos()) : DefenseTerrain.wireBox(level, c.pos()));
                    states.add(dragon ? DragonTeethLayout.state() : c.state(BarbedWireLine.block()));
                }
            }
            // 同一条线上未铺的部分也要绕行，避免其他工兵把网铺到正在使用的路线上。
            wireCells = wall == null && !dragon ? new HashSet<>(route) : Set.of();
        }
        int total() { return route.size() * (wall == null ? 1 : 4); }
        int refund() { return (total() - placed) * paid / total(); }
    }

    static void start(ServerPlayer player, List<EngineerUnit> units, SandbagWall.Layout wall,
                      BarbedWireLine.Plan plan, boolean dragon, int paid) {
        var job = new Job(player, wall, plan, dragon, paid);
        // 只在新防线通过校验并付款后才改派。旧队剩下的人继续做，整队调走则退还未用资源。
        for (var u : units) { cancel(u); CoverOrders.cancel(u); BuilderWorkManager.cancelJob(u); }
        for (var previous : List.copyOf(JOBS)) if (previous.player == player && previous.crew.isEmpty()) {
            finish(previous, Problem.VACANT, true);
        }
        RtsOrders.replaceWithTrench(player, units);
        List<BaseCombatEntity> exact = new ArrayList<>(units);
        MarchFormationManager.beforeExternalCommandExact(player, exact);
        PathingTaskManagerRegistry.getInstance().clearTasksForEntities(exact);
        int n = job.route.size(), count = Math.min(n, units.size());
        for (int i = 0; i < count; i++) job.parts.add(new Part(i * n / count, (i + 1) * n / count));
        for (var u : units) {
            TrenchWork.resetCommands(u);
            var w = new Worker(job, u);
            job.crew.add(w);
            WORKERS.put(u, w);
            u.setForceMoveOnly(true);
        }
        JOBS.add(job);
        dispatch(job);
        // 全员当场领段，首次寻路分散到最多四个游戏刻，避免同一刻抢光寻路额度。
        for (int i = 0; i < job.crew.size(); i++) job.crew.get(i).next = job.level.getGameTime() + i % 4;
        if (wall != null) message(job, "started", n, count, units.size() - count, paid);
        else sync(job, Phase.WORKING, Problem.OK);
    }

    private static void dispatch(Job job) {
        for (var p : job.parts) if (!p.done() && p.worker == null) {
            var backup = nearestIdle(job, p);
            if (backup == null) return;
            backup.assign(p);
        }
        // 优先补无人段，其次接替长时间无法靠近的同伴。保留该段已放数量和沙袋层数。
        long now = job.level.getGameTime();
        for (var p : job.parts) if (p.worker != null && p.problem == Problem.ACCESS && now - p.worker.progress >= 100) {
            var backup = nearestIdle(job, p);
            if (backup == null) return;
            p.worker.assign(null);
            backup.assign(p);
        }
    }
    private static Worker nearestIdle(Job job, Part p) {
        var at = Vec3.atBottomCenterOf(job.route.get(p.next));
        return job.crew.stream().filter(w -> w.part == null)
                .min(Comparator.comparingDouble(w -> w.unit.distanceToSqr(at))).orElse(null);
    }
    static void cancel(BaseCombatEntity unit) {
        var w = WORKERS.remove(unit);
        if (w == null) return;
        if (w.part != null) w.part.worker = null;
        w.job.crew.remove(w);
        unit.stopActiveMovementIntent();
        unit.setForceMoveOnly(false);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (var job : List.copyOf(JOBS)) {
            var player = job.player;
            if (!player.isAlive() || player.isRemoved() || player.level() != job.level || player.isSpectator()
                    || !player.getAbilities().mayBuild) { finish(job, Problem.PROTECTED, false); continue; }
            long now = job.level.getGameTime();
            var crew = List.copyOf(job.crew);
            int first = Math.floorMod(now, Math.max(1, crew.size()));
            for (int i = 0; i < crew.size(); i++) {
                var w = crew.get((first + i) % crew.size());
                var u = w.unit;
                if (!TrenchWork.infantry(u) || !RtsOrders.allowed(player, u) || !player.getUUID().equals(u.getOwnerUUID())) {
                    cancel(u); continue;
                }
                // 短期区块票跟着工兵走，不沿整条长途路线常驻加载区块。
                if (now >= w.nextTicket) {
                    job.level.getChunkSource().addRegionTicket(MARCH, u.chunkPosition(), 3, u.getId());
                    w.nextTicket = now + 15;
                }
                if (u.commandHold()) u.setCommandHold(false);
                if (u.isHolding()) u.setHolding(false);
                if (u.getCurrentCommandedGoal() != null || !u.getGoalQueue().isEmpty()) {
                    u.clearCommandedGoals(); u.clearGoalQueue(); u.stopActiveMovementIntent();
                }
                u.setForceMoveOnly(true);
                if (now < w.next) continue;
                if (w.part != null) work(w, now);
                else standby(w, now);
            }
            if (job.placed == job.total()) { finish(job, Problem.OK, true); continue; }
            if (job.crew.isEmpty()) { finish(job, Problem.VACANT, true); continue; }
            dispatch(job);
            if (job.wall == null && now >= job.nextSync) sync(job, Phase.WORKING, Problem.OK);
        }
    }

    private static void standby(Worker w, long now) {
        var u = w.unit;
        w.next = now + 10;
        if (reserves(w.job.level, u.getBoundingBox()) || WireClearance.blocked(u, u.position(), u.position())) {
            // 待命人员优先退出施工格，不能堵住队友的下一颗龙牙。
            approach(w, u.blockPosition(), now);
            return;
        }
        var nearest = w.job.route.stream().min(Comparator.comparingDouble(p -> u.distanceToSqr(Vec3.atBottomCenterOf(p)))).orElseThrow();
        if (u.distanceToSqr(Vec3.atBottomCenterOf(nearest)) > 36) {
            approach(w, w.destination == null ? nearest : w.destination, now);
        } else if (w.destination != null) w.resetWalk(now);
    }

    // 龙牙各点独立。被占用的点只在本人未完成的区间内后移，不跳进度、不重复扣费。
    private static boolean postponeTooth(Job job, Part part) {
        for (int i = part.next + 1; i < part.end; i++) {
            var candidate = job.route.get(i);
            if (!SandbagWall.loaded(job.level, candidate) || DragonTeethLayout.occupied(job.level, candidate)) continue;
            Collections.rotate(job.route.subList(part.next, part.end), part.next - i);
            Collections.rotate(job.footprints.subList(part.next, part.end), part.next - i);
            Collections.rotate(job.states.subList(part.next, part.end), part.next - i);
            part.problem = Problem.OK;
            return true;
        }
        return false;
    }

    private static void work(Worker w, long now) {
        var job = w.job;
        var u = w.unit;
        var part = w.part;
        var base = job.route.get(part.next);
        BlockPos pos = job.wall == null ? base : job.wall.cell(part.next, part.layer % 2, part.layer / 2);
        w.next = now + 4;
        // 如果蓝图刚好穿过队伍，先从脚下横向撤出，再去各自的远端工位。
        boolean exitWire = WireClearance.blocked(u, u.position(), u.position());
        if (exitWire || !u.onGround() || u.distanceToSqr(Vec3.atCenterOf(pos)) > 4.5 * 4.5 || reserves(job.level, u.getBoundingBox())
                || claimed(w, u.getBoundingBox()) || crowded(w)) {
            if (part.problem == Problem.BUSY) part.problem = Problem.OK;
            approach(w, exitWire ? u.blockPosition() : pos, now);
            return;
        }
        w.resetWalk(now);
        var state = job.states.get(part.next);
        Problem result = job.dragon ? BarbedWireWork.placeTooth(job.player, pos, state)
                : DefenseTerrain.place(job.player, pos, state, part.layer >= 2, job.wall == null);
        if (result != Problem.OK) {
            if (result == Problem.BUSY && job.dragon && postponeTooth(job, part)) {
                w.next = now + 1;
                return;
            }
            if (job.wall != null && part.problem != result) message(job, result.name().toLowerCase(Locale.ROOT));
            part.problem = result;
            w.next = now + (result == Problem.BUSY ? 6 : 20);
            return;
        }
        part.problem = Problem.OK;
        var at = Vec3.atCenterOf(pos);
        u.getLookControl().setLookAt(at.x, at.y, at.z, 45, 45);
        u.swing(InteractionHand.MAIN_HAND);
        job.placed++;
        w.hammerUntil = now + 8;
        if (job.wall == null || ++part.layer == 4) {
            part.next++; part.layer = 0;
            if (part.done()) w.assign(null);
        }
        w.next = now + (job.wall == null ? 10 : 7);
    }

    // 站位和施工格分开登记：一个站位只能由一名正在赶路的工兵认领。
    private static boolean claimed(Worker self, AABB body) {
        for (var other : self.job.crew) if (other != self && other.stand != null
                && new AABB(other.stand).expandTowards(0, 1, 0).intersects(body)) return true;
        return false;
    }

    // 两人交错行进时允许擦身，但不能在队友身上停工。已站稳的优先，两人同时到达按编号让位。
    private static boolean crowded(Worker self) {
        for (var other : self.job.crew) {
            if (other == self || !other.unit.getBoundingBox().intersects(self.unit.getBoundingBox())) continue;
            if (other.destination == null && self.destination != null) return true;
            if ((other.destination == null) == (self.destination == null) && other.unit.getId() < self.unit.getId()) return true;
        }
        return false;
    }

    static boolean shareTransit(CommandableGunner unit, Entity other) {
        if (unit.level().isClientSide || !(unit instanceof EngineerUnit) || !(other instanceof EngineerUnit)) return false;
        var a = WORKERS.get(unit);
        var b = WORKERS.get(other);
        return a != null && b != null && a.job == b.job && (a.destination != null || b.destination != null);
    }

    // 普通导航可能在格子边缘判定抵达。最后一步沿已检查的平地走到格心，不传送、不改高度。
    static Vec3 preciseTarget(CommandableGunner unit) {
        if (!(unit instanceof EngineerUnit) || unit.level().isClientSide) return null;
        var w = WORKERS.get(unit);
        if (w == null || w.stand == null) return null;
        var at = Vec3.atBottomCenterOf(w.stand);
        return CoverLayout.straight(unit.level(), unit, unit.position(), at, 1.6)
                && !WireClearance.blocked(unit, unit.position(), at)
                && VehicleClearance.clearStep(unit.level(), unit.getBoundingBox(), at.subtract(unit.position())) ? at : null;
    }

    private static void approach(Worker w, BlockPos base, long now) {
        var u = w.unit;
        var nav = u.getNavigation();
        if (!base.equals(w.destination)) {
            w.resetWalk(now);
            w.destination = base;
        }
        var delta = Vec3.atBottomCenterOf(base).subtract(u.position());
        double distance = delta.horizontalDistance();
        // 绕到长网端点时可能暂时离工位越来越远，不能因此把这段施工改派给别人。
        boolean detouring = !nav.isDone() && nav.getPath() instanceof VehicleFootpath
                && w.mark.subtract(u.position()).horizontalDistanceSqr() > .16;
        if (distance < w.closest - .4 || detouring) {
            w.closest = Math.min(w.closest, distance);
            w.progress = now;
            if (w.part != null && w.part.problem == Problem.ACCESS) w.part.problem = Problem.OK;
        }
        if (w.part != null && now - w.progress >= 60 && w.part.problem != Problem.ACCESS) {
            w.part.problem = Problem.ACCESS;
            if (w.job.wall != null) message(w.job, "access");
        }
        // 原地跳跃不算行进。仍在走有效路线时不反复清空导航。
        if (w.mark.subtract(u.position()).horizontalDistanceSqr() > .16) { w.moved = now; w.mark = u.position(); }
        if (now - w.moved >= 30) {
            u.stopActiveMovementIntent(); w.stand = null; w.attempt++; w.moved = now;
        } else if (!nav.isDone()) {
            // 队友新开工或导航跳过拐点后，原来的下一步也可能不再安全。
            var path = nav.getPath();
            if (path == null || path.isDone() || !WireClearance.blocked(u, u.position(), path.getNextEntityPos(u))) return;
            u.stopActiveMovementIntent();
        } else if (preciseTarget(u) != null) return;
        w.stand = null;
        if (!u.onGround() && !u.isInWater() && !u.onClimbable()) return;
        // 依赖的本地寻路半径只有 8 格。远处的工地分步走，给绕行和高度差留出余量。
        if (distance > 7) {
            int side = w.attempt % 3;
            var step = delta.scale(5.5 / distance).yRot(side == 0 ? 0 : side == 1 ? .65f : -.65f);
            var target = BlockPos.containing(u.position().add(step.x, Math.max(-3, Math.min(3, step.y)), step.z));
            target = WireClearance.waypoint(u, target, base);
            if (target != null && SandbagWall.loaded(w.job.level, target) && tryPath(w, target, now)) return;
            w.attempt++; w.next = now + 4;
            return;
        }
        var candidates = new ArrayList<BlockPos>();
        var acrossWire = new ArrayList<BlockPos>();
        var level = w.job.level;
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            if (x * x + z * z > 10) continue;
            for (int y : new int[]{0, 1, -1, 2, -2}) {
                var p = base.offset(x, y, z);
                if (!SandbagWall.loaded(level, p.below()) || !SandbagWall.loaded(level, p.above())
                        || !SandbagWall.support(level, p.below()) || !level.getFluidState(p).isEmpty()) continue;
                var body = u.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(u.position())).deflate(.01);
                if (reserves(level, body) || claimed(w, body) || level.getBlockCollisions(u, body).iterator().hasNext()) continue;
                var at = Vec3.atBottomCenterOf(p);
                if (WireClearance.blocked(u, at, at)) continue;
                if (WireClearance.blocked(u, u.position(), at)) acrossWire.add(p);
                else candidates.add(p);
                break;
            }
        }
        // 同侧能施工就不绕到另一侧；同侧全被占用时，另一侧仍须沿安全路线抵达。
        var byDistance = Comparator.comparingDouble((BlockPos p) -> u.distanceToSqr(Vec3.atBottomCenterOf(p)) + p.distSqr(base));
        candidates.sort(byDistance);
        acrossWire.sort(byDistance);
        candidates.addAll(acrossWire);
        int n = candidates.size();
        for (int i = 0; i < n; i++) {
            var p = candidates.get(Math.floorMod(w.attempt, n));
            var room = new AABB(p).expandTowards(0, 1, 0);
            if (!level.getEntities(u, room, e -> e.isAlive() && !e.isSpectator()
                    && (e.blocksBuilding || e instanceof LivingEntity)).isEmpty() || !VehicleClearance.clear(level, room)) {
                w.attempt++;
                continue;
            }
            w.stand = p;
            if (preciseTarget(u) != null || tryPath(w, p, now)) return;
            w.stand = null;
            w.attempt++;
            break;
        }
        w.next = now + 4;
    }

    // 普通寻路额度不足时下一刻优先重试；只有路线碰网时才另算绕行路。
    private static boolean tryPath(Worker w, BlockPos target, long now) {
        var nav = w.unit.getNavigation();
        var path = nav.createPath(target, 0);
        if (path == null && nav instanceof BaseCombatNavigation ground && ground.wasSearchDeferred()) {
            w.next = now + 1;
            return true;
        }
        if (WireClearance.blocked(w.unit, w.unit.position(), Vec3.atBottomCenterOf(target))
                || path != null && WireClearance.crosses(w.unit, path)) {
            // 一批人同时遇到旧防线时，按轮转顺序分摊长距离绕行计算。
            if (now < w.job.nextWireSearch) {
                w.next = now + 1;
                return true;
            }
            w.job.nextWireSearch = now + 1;
            path = VehicleFootpath.find(w.unit, Set.of(target), VehicleFootpath.nearby(w.unit));
        }
        if (path == null || path.getNodeCount() < 2 || !nav.moveTo(path, 1.05)) return false;
        if (path.canReach()) w.attempt = 0;
        else w.attempt++;
        return true;
    }

    private static void message(Job job, String key, Object... args) {
        job.player.displayClientMessage(Component.translatable(SandbagWall.LANG + key, args), true);
    }
    private static void sync(Job job, Phase phase, Problem reason) {
        job.nextSync = job.level.getGameTime() + 10;
        var parts = job.parts.stream().map(p -> new BarbedWirePacket.Segment(p.first, p.end, p.next,
                p.done() ? p.lastWorker : p.worker == null ? -1 : p.worker.unit.getId(),
                !p.done() && p.worker == null ? Problem.VACANT : p.problem)).toList();
        int idle = (int) job.crew.stream().filter(w -> w.part == null).count();
        BarbedWirePacket.send(job.player, new BarbedWirePacket.Progress(job.id, job.dragon, phase, job.route, parts, idle,
                phase == Phase.CANCELLED ? job.refund() : 0, reason));
    }
    private static void finish(Job job, Problem why, boolean notify) {
        if (!JOBS.remove(job)) return;
        RtsResources.credit(job.player, job.refund());
        if (notify) {
            if (job.wall == null) sync(job, why == Problem.OK ? Phase.FINISHED : Phase.CANCELLED, why);
            else if (job.placed == job.total()) message(job, "finished");
            else message(job, "partial", job.total() - job.placed, job.refund());
        }
        for (var w : List.copyOf(job.crew)) {
            // 验收后就地待命，防止恢复普通行动时自动穿过新防线返回旧驻点。
            if (why == Problem.OK && !job.wireCells.isEmpty()) w.unit.setHomePosition(w.unit.blockPosition());
            cancel(w.unit);
        }
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone e) {
        if (!e.isWasDeath()) return;
        for (var job : List.copyOf(JOBS)) if (job.player == e.getOriginal()) {
            finish(job, Problem.VACANT, false);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        var id = e.getEntity().getUUID();
        ORDERS.remove(id); PROBES.remove(id);
        for (var job : List.copyOf(JOBS)) if (job.player == e.getEntity()) finish(job, Problem.VACANT, false);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e) {
        for (var job : List.copyOf(JOBS)) finish(job, Problem.VACANT, false);
        ORDERS.clear(); PROBES.clear();
    }
}

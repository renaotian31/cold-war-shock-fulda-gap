package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.BuilderWorkManager;
import cn.blockforge.generated.entity_walls.GarrisonManager;
import cn.blockforge.generated.entity_walls.UnitRallyGoal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFormationManager;
import ydmsama.hundred_years_war.main.entity.utils.PathingTaskManagerRegistry;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import ydmsama.hundred_years_war.main.utils.FreecamStateManager;

import java.util.*;

import static cn.blockforge.generated.commandablegunners.TrenchPlan.*;

/** 只在服务器主线程推进任务；取消保留已经挖好的格子。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class TrenchWork {
    private static final Map<CommandableGunner, Crew> CREWS = new IdentityHashMap<>();
    private static final Map<CommandableGunner, Station> STATIONS = new IdentityHashMap<>();
    private static final Map<CommandableGunner, Passage> PASSAGES = new IdentityHashMap<>();
    // 行进中意外落壕只借用移动控制，不替换原目标、队列、编队或蓝标。
    private static final Map<CommandableGunner, Passage> RECOVERY = new IdentityHashMap<>();
    private static final Set<Job> JOBS = new LinkedHashSet<>();
    private static final List<Runnable> AFTER_AI = new ArrayList<>();
    private static final Map<UUID, Long> PROBES = new HashMap<>(), ORDERS = new HashMap<>();
    private static final int STALE = 20 * 35;
    private static final double WORK_REACH = 2.45;

    private static final class Job {
        final ServerPlayer player;
        final ServerLevel level;
        final Plan plan;
        final List<Crew> workers = new ArrayList<>();
        final Set<Long> built = new HashSet<>();
        final double reach = TrenchConfig.settings().maxDistanceFromSquad();
        long progress;
        boolean finished, interrupted, postsChanged;
        final UUID id = UUID.randomUUID();
        Job(ServerPlayer player, Plan plan) {
            this.player = player;
            this.level = player.serverLevel();
            this.plan = plan;
            this.progress = level.getGameTime();
        }
    }

    private static final class Crew {
        final Job job;
        final CommandableGunner unit;
        final List<Column> portion;
        Column slot;
        float yaw;
        final Vec3 origin;
        double bestDistance = Double.POSITIVE_INFINITY;
        long progressAt, nextHelp;
        Passage approach;
        Entry entry;
        final Set<Entry> triedEntries = new HashSet<>();
        int index;
        int effort;
        long nextPath;
        Vec3 staging;
        Crew(Job job, CommandableGunner unit, List<Column> portion) {
            this.job = job;
            this.unit = unit;
            this.portion = portion;
            this.origin = unit.position();
            this.approach = new Passage(job.plan, null, job.level.getGameTime() + STALE * 2);
        }
    }

    private record Station(Plan plan) {}
    private record Entry(Column tile, BlockPos landing, boolean ladder) {}

    private static final class Passage {
        final Plan plan;
        Runnable onExit;
        long expires;
        long nextPath;
        Column ladder;
        Column next;
        Column goal;
        Column destinationTile;
        Column entry;
        Vec3 approachLip;
        boolean climbing, atLip, landed, finished;
        Deque<BlockPos> rim = new ArrayDeque<>();
        Object intent;
        BlockPos destination;
        ServerPlayer commander;
        Vec3 lastProgress;
        long progressAt;
        final Set<Long> tried = new HashSet<>();
        Passage(Plan plan, Runnable onExit, long expires) {
            this.plan = plan;
            this.onExit = onExit;
            this.expires = expires;
        }
    }

    private TrenchWork() {}

    public static boolean infantry(CommandableGunner unit) {
        return unit.isAlive() && !unit.isRemoved() && !unit.isPassenger() && !unit.isArmyRecallFrozen()
                && !unit.isNoAi() && !GarrisonManager.isGarrisonForbidden(unit) && !GarrisonManager.isParked(unit);
    }

    static void handle(ServerPlayer player, TrenchPacket packet) {
        if (player == null || !player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild
                || !FreecamStateManager.isPlayerInFreecam(player)) return;
        long now = player.server.getTickCount();
        Map<UUID, Long> rate = packet.build() ? ORDERS : PROBES;
        Long last = rate.get(player.getUUID());
        if (last != null && now - last < (packet.build() ? 5 : 4)) return;
        rate.put(player.getUUID(), now);
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        Set<UUID> requested = new HashSet<>(packet.units());
        var units = new ArrayList<CommandableGunner>();
        for (var unit : selection.getEntities().stream().distinct().toList()) {
            if (unit instanceof CommandableGunner foot && infantry(foot) && RtsOrders.allowed(player, foot)) units.add(foot);
        }
        if (units.isEmpty() || units.size() != requested.size() || units.stream().anyMatch(u -> !requested.contains(u.getUUID()))) {
            reply(player, packet, Problem.CHANGED);
            return;
        }
        var settings = TrenchConfig.settings();
        var layout = TrenchGeometry.layout(packet.shape(), packet.points(), settings);
        if (layout.cells().isEmpty() || layout.tooLong() || layout.path().tooShort() || layout.path().incomplete()) {
            reply(player, packet, layout.tooLong() ? Problem.TOO_LONG : layout.path().incomplete() ? Problem.HAND_GAP : Problem.TOO_SHORT);
            return;
        }
        var level = player.serverLevel();
        var start = packet.points().get(0).at();
        var anchor = TrenchGeometry.origin(TrenchGeometry.leader(units));
        if (start.subtract(anchor).horizontalDistanceSqr() > 3 * 3 || Math.abs(start.y - anchor.y) > 4) {
            reply(player, packet, Problem.CHANGED);
            return;
        }
        var permits = (java.util.function.Predicate<BlockPos>)(p -> permitted(player, p));
        var controlProblems = new LinkedHashSet<Problem>();
        for (var point : packet.points()) {
            var problem = controlProblem(level, point.at(), permits);
            if (problem != null) controlProblems.add(problem);
        }
        var plan = inspect(level, layout, permits);
        var problems = new LinkedHashSet<>(controlProblems);
        problems.addAll(plan.problems());
        var issues = new ArrayList<TrenchPacket.Issue>();
        for (var col : plan.columns()) {
            Problem issue = col.problem();
            if (issue == null && units.stream().noneMatch(u -> withinReach(u, col, settings.maxDistanceFromSquad()))) issue = Problem.TOO_FAR;
            if (issue == null && reserved(level, col, units)) issue = Problem.BUSY;
            if (issue != null) {
                issues.add(new TrenchPacket.Issue(col.key(), issue));
                if (issue != Problem.TOO_FAR || packet.build()) problems.add(issue);
            }
        }
        if (units.stream().anyMatch(u -> DefenseWork.controls(u) || PASSAGES.containsKey(u) || isInsideStation(u))) problems.add(Problem.BUSY);
        if (plan.columns().size() < units.size()) problems.add(Problem.TOO_CROWDED);
        var payment = Map.of(BuildCost.Material.valueOf("NATO_SUPPLY"), plan.footprint().cost());
        if (!BuildCost.freeInCreative(player) && !BuildCost.affordableMaterials(BuildCost.countPayMaterials(player), payment)) {
            problems.add(Problem.NO_RESOURCES);
        }
        if (!packet.build()) {
            new TrenchPacket.Probe(packet.token(), plan.signature(), List.copyOf(issues), List.copyOf(problems)).send(player);
            return;
        }
        if (plan.signature() != packet.signature()) problems.add(Problem.CHANGED);
        if (!problems.isEmpty()) { message(player, problems.iterator().next().key()); return; }
        var ranges = assign(plan, units, settings.maxDistanceFromSquad());
        if (ranges == null) { reply(player, packet, Problem.TOO_FAR); return; }
        // 真正动工前，让已有的 Forge 保护事件看到所有要挖的格；渲染预览不伪造破坏事件。
        for (var tile : plan.columns()) for (int i = 0; i < tile.cut(); i++) {
            if (!canBreak(player, tile.top().below(i))) { reply(player, packet, Problem.PROTECTED); return; }
        }
        if (BuildCost.chargePayMaterials(player, payment) == null) { reply(player, packet, Problem.NO_RESOURCES); return; }
        RtsOrders.replaceWithTrench(player, units);
        for (var unit : units) cancelUnit(unit);
        List<BaseCombatEntity> workers = new ArrayList<>(units);
        MarchFormationManager.beforeExternalCommandExact(player, workers);
        PathingTaskManagerRegistry.getInstance().clearTasksForEntities(workers);
        var job = new Job(player, plan);
        for (var range : ranges) {
            if (range.unit instanceof EngineerUnit engineer) BuilderWorkManager.cancelJob(engineer);
            resetCommands(range.unit);
            var crew = new Crew(job, range.unit, range.tiles);
            job.workers.add(crew);
            CREWS.put(crew.unit, crew);
        }
        JOBS.add(job);
        message(player, LANG + "started", units.size(), BuildCost.freeInCreative(player) ? 0 : plan.footprint().cost());
    }

    private static boolean isInsideStation(CommandableGunner unit) {
        var station = STATIONS.get(unit);
        return station != null && inside(unit, station.plan) != null;
    }

    private static boolean withinReach(CommandableGunner unit, Column col, double reach) {
        return withinReach(unit.position(), col, reach);
    }

    private static boolean withinReach(Vec3 origin, Column col, double reach) {
        return origin.subtract(col.stand()).horizontalDistanceSqr() <= reach * reach
                && Math.abs(origin.y - col.surface()) <= 32;
    }

    private static boolean reserved(ServerLevel level, Column col, List<CommandableGunner> units) {
        for (var job : JOBS) {
            if (job.level != level || job.workers.stream().anyMatch(c -> units.contains(c.unit))) continue;
            if (job.plan.byCell().containsKey(col.key()) || job.plan.exits().stream().anyMatch(l -> l.exit().getX() == col.top().getX()
                    && l.exit().getZ() == col.top().getZ())) return true;
        }
        return false;
    }

    private static boolean permitted(ServerPlayer player, BlockPos pos) {
        return player.serverLevel().mayInteract(player, pos)
                && !MinecraftForge.EVENT_BUS.post(new TrenchPermissionEvent(player, pos));
    }

    private static boolean canBreak(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        return permitted(player, pos) && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
    }

    private static void reply(ServerPlayer player, TrenchPacket packet, Problem problem) {
        if (packet.build()) message(player, problem.key());
        else new TrenchPacket.Probe(packet.token(), 0, List.of(), List.of(problem)).send(player);
    }

    private static void message(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }

    private record Range(CommandableGunner unit, List<Column> tiles) {}
    private static List<Range> assign(Plan plan, List<CommandableGunner> units, double reach) {
        var sorted = units.stream().sorted(Comparator.comparing(CommandableGunner::getUUID)).toList();
        int count = plan.columns().size();
        double[][] costs = new double[sorted.size()][count];
        var portions = new ArrayList<List<Column>>();
        for (int i = 0; i < sorted.size(); i++) {
            portions.add(new ArrayList<>());
            var u = sorted.get(i);
            for (int j = 0; j < count; j++) {
                var c = plan.columns().get(j);
                costs[i][j] = withinReach(u, c, reach) ? u.position().distanceToSqr(c.stand()) : Double.POSITIVE_INFINITY;
            }
        }
        int[] owners = TrenchAllocation.owners(costs);
        if (owners == null) return null;
        for (int j = 0; j < count; j++) portions.get(owners[j]).add(plan.columns().get(j));
        var result = new ArrayList<Range>();
        for (int i = 0; i < sorted.size(); i++) {
            var tiles = portions.get(i);
            var unit = sorted.get(i);
            var start = unit.position();
            if (start.distanceToSqr(tiles.get(0).stand()) > start.distanceToSqr(tiles.get(tiles.size() - 1).stand()))
                Collections.reverse(tiles);
            result.add(new Range(unit, tiles));
        }
        return result;
    }

    private record Post(Column tile, float yaw, double penalty) {}

    private static Post post(Job job, Column tile) {
        var trail = job.plan.footprint().path().trails().get(tile.cell().trail());
        var path = trail.points();
        var tangent = path.get(path.size() - 1).subtract(path.get(0));
        // 环壕向外守，直壕优先守同一岸；转角按实际相邻壕壁选朝向。
        var front = trail.closed() ? tile.stand().subtract(path.get(0).lerp(path.get((path.size() - 1) / 2), .5))
                : new Vec3(tangent.z, 0, -tangent.x);
        double length = Math.max(.001, front.horizontalDistance());
        double best = -2;
        Direction face = Direction.NORTH;
        for (Direction d : SIDES) {
            var wall = tile.top().relative(d);
            if (job.plan.byCell().containsKey(TrenchGeometry.Cell.key(wall.getX(), wall.getZ()))
                    || !job.level.hasChunkAt(wall) || !job.level.getBlockState(wall).isFaceSturdy(job.level, wall, d.getOpposite())) continue;
            double score = (front.x * d.getStepX() + front.z * d.getStepZ()) / length;
            if (score > best) { best = score; face = d; }
        }
        double penalty = (tile.ladder() == null ? 0 : job.plan.footprint().length() + 8) + (best == -2 ? 3 : (1 - best) * .45);
        return new Post(tile, face.toYRot(), penalty);
    }

    private static boolean occupied(Job job, Column tile) {
        var box = net.minecraft.world.phys.AABB.ofSize(tile.stand().add(0, .91, 0), .62, 1.8, .62);
        return !job.level.getEntities((Entity)null, box, e -> e instanceof net.minecraft.world.entity.LivingEntity
                && e.isAlive() && !e.isSpectator() && (!(e instanceof CommandableGunner u) || CREWS.get(u) == null
                || CREWS.get(u).job != job)).isEmpty();
    }

    private static boolean deploy(Job job, long now) {
        var open = openTiles(job.workers.get(0).unit, job.plan);
        var posts = job.plan.columns().stream().filter(c -> open.containsKey(c.key()) && !occupied(job, c))
                .map(c -> post(job, c)).toList();
        int count = job.workers.size();
        if (posts.size() < count) return false;
        double[][] travel = new double[count][posts.size()];
        for (int i = 0; i < count; i++) {
            var unit = job.workers.get(i).unit;
            var here = inside(unit, job.plan);
            var steps = new HashMap<Long, Integer>();
            if (here != null) walk(open, here, steps);
            for (int j = 0; j < posts.size(); j++) {
                var tile = posts.get(j).tile;
                Integer distance = steps.get(tile.key());
                travel[i][j] = here == null ? unit.position().distanceToSqr(tile.stand())
                        : distance == null ? Double.POSITIVE_INFINITY : distance * distance;
            }
        }
        var assigned = TrenchAllocation.posts(job.plan.footprint().length(), posts.stream().mapToDouble(p -> p.tile.cell().along()).toArray(),
                posts.stream().mapToDouble(Post::penalty).toArray(), travel);
        if (assigned == null) return false;
        for (int i = 0; i < count; i++) {
            var crew = job.workers.get(i);
            var post = posts.get(assigned[i]);
            crew.slot = post.tile;
            crew.yaw = post.yaw;
            crew.approach = new Passage(job.plan, null, now + STALE * 2);
            crew.unit.setTrenchDigging(false);
            crew.unit.stopActiveMovementIntent();
        }
        job.finished = job.postsChanged = true;
        job.progress = now;
        message(job.player, LANG + "deploying", count);
        return true;
    }

    static void resetCommands(CommandableGunner unit) {
        UnitRallyGoal.clear(unit);
        unit.clearCommandedGoals();
        unit.clearGoalQueue();
        unit.clearFollowTargets();
        unit.clearPatrolPoints();
        unit.clearFormationGroup();
        unit.clearCombinedFormation();
        unit.setFormationHold(false);
        unit.setCommandHold(false);
        unit.setHolding(false);
        unit.setForceMoveOnly(false);
        unit.setForceAttackTarget(false);
        unit.setHywTarget(null);
        unit.setTarget(null);
        unit.stopActiveMovementIntent();
        unit.resetTrenchAttack();
        UnitStance.standToRun(unit);
    }

    public static boolean assigned(CommandableGunner unit) { return !unit.level().isClientSide && (CREWS.containsKey(unit) || PASSAGES.containsKey(unit)); }
    static Object constructionApproach(EngineerUnit unit) {
        var crew = CREWS.get(unit);
        // 不把完工后的进驻、出壕或普通壕内移动当作施工赶路。
        return crew != null && !crew.job.finished && crew.index < crew.portion.size() && crew.effort == 0
                ? crew.approach : null;
    }
    static boolean trenchMovement(BaseCombatEntity unit) { return PASSAGES.containsKey(unit); }
    static boolean leaving(BaseCombatEntity unit) {
        var passage = PASSAGES.get(unit);
        return passage != null && passage.destinationTile == null;
    }

    static boolean shareWork(CommandableGunner unit, Entity other) {
        if (unit.level().isClientSide || !(other instanceof CommandableGunner gunner)) return false;
        var a = CREWS.get(unit);
        var b = CREWS.get(gunner);
        if (a != null && b != null && a.job == b.job) return true;
        var station = STATIONS.get(gunner);
        if (a != null && a.job.finished && station != null && station.plan == a.job.plan) return true;
        var passage = PASSAGES.getOrDefault(unit, RECOVERY.get(unit));
        return passage != null && (inside(gunner, passage.plan) != null || PASSAGES.containsKey(gunner) || RECOVERY.containsKey(gunner));
    }
    public static boolean movingFromTrench(List<BaseCombatEntity> units) {
        return units.stream().anyMatch(u -> u instanceof CommandableGunner soldier && infantry(soldier)
                && (assigned(soldier) || stationFor(soldier) != null));
    }

    // 除施工队原有登记外，还从真实地形识别后来进入战壕或读档后的士兵。
    private static Station stationFor(CommandableGunner unit) {
        var station = STATIONS.get(unit);
        if (station != null && inside(unit, station.plan) != null) return station;
        var plan = discover(unit);
        if (plan == null) return null;
        station = new Station(plan);
        STATIONS.put(unit, station);
        return station;
    }

    public static void cancelSelected(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        for (var u : selection.getEntities()) if (u instanceof CommandableGunner unit && RtsOrders.allowed(player, unit)) {
            CoverOrders.cancel(unit);
            DefenseWork.cancel(unit);
            cancelUnit(unit);
        }
    }

    private static void cancelUnit(CommandableGunner unit) {
        var crew = CREWS.get(unit);
        if (crew != null) withdraw(crew);
        var recovery = RECOVERY.remove(unit);
        if (PASSAGES.remove(unit) != null || recovery != null) unit.stopActiveMovementIntent();
    }

    /** 地面移动保留点击位置和高度，壕底命令由壕底寻路处理。 */
    static boolean move(ServerPlayer player, BaseCombatEntity entity, BlockPos dest, BlockHitResult hit, Runnable continuation) {
        return order(player, entity, dest, hit, true, false, continuation);
    }

    static boolean depart(ServerPlayer player, BaseCombatEntity entity, BlockPos dest, Runnable continuation) {
        return order(player, entity, dest, null, false, false, continuation);
    }

    static boolean departForVehicle(ServerPlayer player, BaseCombatEntity entity, BlockPos dest, Runnable continuation) {
        return order(player, entity, dest, null, false, true, continuation);
    }

    private static boolean order(ServerPlayer player, BaseCombatEntity entity, BlockPos dest, BlockHitResult hit,
                                 boolean moveInTrench, boolean forceExit, Runnable continuation) {
        if (!(entity instanceof CommandableGunner unit) || !infantry(unit) || !RtsOrders.allowed(player, unit)) return false;
        CoverOrders.cancel(unit);
        var active = PASSAGES.get(unit);
        RECOVERY.remove(unit);
        var crew = CREWS.get(unit);
        if (crew != null) withdraw(crew);
        var station = STATIONS.get(unit);
        var current = discover(unit);
        Plan plan = current != null ? current : active != null ? active.plan : station == null ? null : station.plan;
        Column from = plan == null ? null : inside(unit, plan);
        // 改令时如果还在梯子所在列，允许先退回壕底，不必继续跨上地面。
        if (from == null && active != null && active.ladder != null && active.ladder == plan.at(unit.getX(), unit.getZ())
                && usableLadder(unit, active.ladder)) from = active.ladder;
        if (from == null && (active == null || active.landed || !active.climbing)) {
            PASSAGES.remove(unit);
            STATIONS.remove(unit);
            return false;
        }
        Column target = forceExit || from == null ? null : trenchTarget(unit, plan, from, dest, hit);
        if (target != null && !moveInTrench && inside(unit, plan) != null) {
            cancelUnit(unit);
            return false; // 同一战壕内跟随非载具时，仍使用原来的跟随命令。
        }
        long now = unit.level().getGameTime();
        if (target == null && active != null && active.destinationTile == null) {
            if (!dest.equals(active.destination)) {
                if (!active.climbing) resetExit(active);
                active.rim.clear();
                active.tried.clear();
            }
            active.destination = dest;
            active.onExit = continuation;
            active.commander = player;
            active.expires = now + STALE;
            return true;
        }
        List<BaseCombatEntity> single = List.of(unit);
        MarchFormationManager.beforeExternalCommandExact(player, single);
        PathingTaskManagerRegistry.getInstance().clearTasksForEntities(single);
        resetCommands(unit);
        // 已经转向下梯时又收到出壕指令，沿同一梯子反向爬，避免卡在梯顶与壕底之间。
        var passage = new Passage(plan, target == null || !moveInTrench ? continuation : null, now + STALE);
        if (active != null && from == active.ladder && from != null && inside(unit, plan) == null) {
            passage.ladder = from;
            passage.climbing = true;
        }
        passage.destination = dest;
        passage.destinationTile = target;
        passage.commander = player;
        passage.lastProgress = unit.position();
        passage.progressAt = now;
        PASSAGES.put(unit, passage);
        return true;
    }

    private static Column trenchTarget(CommandableGunner unit, Plan plan, Column from, BlockPos point, BlockHitResult hit) {
        var tiles = openTiles(unit, plan);
        var reached = walk(tiles, from);
        if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
            // 点到壕壁的内侧时，原命令给的是墙砖，真正要走的是紧邻墙面的空格。
            var block = hit.getBlockPos();
            var adjacent = block.relative(hit.getDirection());
            for (var candidate : List.of(block, adjacent)) {
                var tile = tiles.get(TrenchGeometry.Cell.key(candidate.getX(), candidate.getZ()));
                if (tile != null && reached.containsKey(tile.key()) && hit.getLocation().y >= tile.stand().y - .15
                        && hit.getLocation().y < tile.surface() - .12) return tile;
            }
            return null;
        }
        var tile = tiles.get(TrenchGeometry.Cell.key(point.getX(), point.getZ()));
        if (tile == null || !reached.containsKey(tile.key())) return null;
        if (hit != null) return hit.getLocation().y >= tile.stand().y - .15 && hit.getLocation().y < tile.surface() - .12 ? tile : null;
        return point.getY() >= tile.floor().getY() && point.getY() <= tile.top().getY() ? tile : null;
    }

    // 动工时清单属于整队；完工后每个人的进壕命令独立，单人改令不影响队友。
    private static void withdraw(Crew crew) {
        var job = crew.job;
        if (!job.finished) { end(job, null); return; }
        job.interrupted = true;
        crew.unit.stopActiveMovementIntent();
        if (infantry(crew.unit) && inside(crew.unit, job.plan) != null) STATIONS.put(crew.unit, new Station(job.plan));
        release(crew);
    }

    private static void release(Crew crew) {
        CREWS.remove(crew.unit, crew);
        crew.job.workers.remove(crew);
        crew.job.postsChanged = true;
    }

    private static void end(Job job, Problem problem) {
        if (!JOBS.remove(job)) return;
        boolean done = job.finished && job.workers.isEmpty();
        Plan available = job.plan;
        if (!job.finished && !job.built.isEmpty()) {
            // 中止后仍能从已经挖好的梯子离开。未挖好的列不会参与寻路。
            var built = new HashMap<Long, Column>();
            for (long key : job.built) built.put(key, job.plan.byCell().get(key));
            available = new Plan(job.plan.footprint(), List.copyOf(built.values()), Map.copyOf(built), List.of(), 0);
        }
        for (var crew : job.workers) {
            CREWS.remove(crew.unit, crew);
            crew.unit.setTrenchDigging(false);
            crew.unit.stopActiveMovementIntent();
            if (!job.built.isEmpty() && infantry(crew.unit) && inside(crew.unit, available) != null) {
                STATIONS.put(crew.unit, new Station(available));
            }
        }
        if (job.player.isRemoved()) return;
        if (job.finished) new TrenchPacket.Posts(job.id, List.of()).send(job.player);
        if (problem != null) message(job.player, job.built.size() == job.plan.columns().size() ? LANG + "blocked" : problem.key());
        else if (!job.interrupted) message(job.player, LANG + (done ? "finished" : "stopped"));
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            var ready = List.copyOf(AFTER_AI);
            AFTER_AI.clear();
            for (var action : ready) action.run();
            return;
        }
        for (Job job : List.copyOf(JOBS)) {
            long now = job.level.getGameTime();
            if (job.player.isRemoved() || !job.player.isAlive() || job.player.level() != job.level) {
                end(job, null);
                continue;
            }
            for (var worker : List.copyOf(job.workers)) {
                if (infantry(worker.unit) && RtsOrders.allowed(job.player, worker.unit)) continue;
                withdraw(worker);
                if (!job.finished) break;
            }
            if (!JOBS.contains(job)) continue;
            if (job.workers.isEmpty()) { end(job, null); continue; }
            if (now - job.progress > (job.finished ? STALE * 2 : STALE)) {
                end(job, job.built.size() == job.plan.columns().size() ? Problem.OBSTRUCTION : Problem.BUSY);
                continue;
            }
            if (!job.finished && job.built.size() == job.plan.columns().size() && (now - job.progress) % 20 == 0) {
                // 末格刚开挖时若有其他单位临时占满壕底，等空出位置再试，不往同一格塞人。
                if (!deploy(job, now)) for (var worker : job.workers) worker.unit.setTrenchDigging(false);
            }
            if (job.postsChanged) {
                var posts = job.workers.stream().map(c -> new TrenchPacket.Post(c.unit.getId(), TrenchGeometry.Point.of(c.slot.stand()), c.yaw)).toList();
                new TrenchPacket.Posts(job.id, posts).send(job.player);
                job.postsChanged = false;
            }
        }
        STATIONS.entrySet().removeIf(e -> !infantry(e.getKey()) || !PASSAGES.containsKey(e.getKey()) && inside(e.getKey(), e.getValue().plan) == null);
        PASSAGES.entrySet().removeIf(e -> !infantry(e.getKey()));
        RECOVERY.entrySet().removeIf(e -> !infantry(e.getKey()) || e.getKey().level().getGameTime() > e.getValue().expires);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        var id = event.getEntity().getUUID();
        PROBES.remove(id);
        ORDERS.remove(id);
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        CREWS.clear(); STATIONS.clear(); PASSAGES.clear(); RECOVERY.clear(); JOBS.clear(); PROBES.clear(); ORDERS.clear(); AFTER_AI.clear();
    }

    public static final class WorkGoal extends Goal {
        private final CommandableGunner unit;
        WorkGoal(CommandableGunner unit) {
            this.unit = unit;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
        }
        @Override public boolean canUse() { return assigned(unit); }
        @Override public boolean canContinueToUse() { return assigned(unit); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            var passage = PASSAGES.get(unit);
            if (passage != null) {
                if (!validOrder(unit, passage)) return;
                if (passage.destinationTile != null) walkInside(unit, passage);
                else climbOut(unit, passage);
                return;
            }
            var crew = CREWS.get(unit);
            if (crew == null) return;
            if (crew.job.finished) enter(crew);
            else work(crew);
        }
    }

    private static void resetWorkStep(Crew crew) {
        crew.effort = 0;
        crew.bestDistance = Double.POSITIVE_INFINITY;
        crew.progressAt = 0;
        crew.staging = null;
        crew.nextPath = 0;
        crew.approach = new Passage(crew.job.plan, null, crew.job.level.getGameTime() + STALE);
    }

    /** 在服务器主线程直接移交格子的所有权，不复制任务，也不抢正在挥铲的格子。 */
    private static boolean helpNearby(Crew helper, long now) {
        if (now < helper.nextHelp) return false;
        helper.nextHelp = now + 12;
        Crew owner = null;
        int index = -1;
        double best = Double.POSITIVE_INFINITY;
        for (var other : helper.job.workers) {
            if (other == helper) continue;
            for (int i = other.index; i < other.portion.size(); i++) {
                boolean active = i == other.index;
                if (active && (other.effort != 0 || other.approach.climbing || other.progressAt == 0 || now - other.progressAt < 60)) continue;
                var tile = other.portion.get(i);
                if (!withinReach(helper.origin, tile, helper.job.reach)) continue;
                double distance = helper.unit.position().distanceToSqr(tile.stand());
                if (active && distance >= other.unit.position().distanceToSqr(tile.stand())) continue;
                if (distance < best) { best = distance; index = i; owner = other; }
            }
        }
        if (owner == null) return false;
        helper.portion.add(owner.portion.remove(index));
        if (index == owner.index) {
            owner.unit.stopActiveMovementIntent();
            resetWorkStep(owner);
        }
        resetWorkStep(helper);
        return true;
    }

    private static void work(Crew crew) {
        var unit = crew.unit;
        long now = crew.job.level.getGameTime();
        if (crew.index >= crew.portion.size() && !helpNearby(crew, now)) { unit.setTrenchDigging(false); return; }
        var col = crew.portion.get(crew.index);
        var aim = Vec3.atCenterOf(col.top()).add(0, .35, 0);
        var delta = aim.subtract(unit.position());
        if (delta.length() + .25 < crew.bestDistance) {
            crew.bestDistance = delta.length();
            crew.progressAt = now;
        }
        if (crew.approach.destination != null) {
            climbOut(unit, crew.approach);
            if (crew.approach.finished) resetWorkStep(crew);
            return;
        }
        // 绕向网端可能暂时离施工列更远，不能中途换列或用新的直线路径覆盖绕行段。
        boolean detouring = unit.getMoveControl() instanceof FootMoveControl control && control.detouringTo(crew.approach);
        if (detouring) crew.progressAt = now;
        if (now - crew.progressAt > 85 && crew.effort == 0 && crew.index + 1 < crew.portion.size()) {
            crew.portion.add(crew.portion.remove(crew.index));
            unit.stopActiveMovementIntent();
            resetWorkStep(crew);
            return;
        }
        if (delta.horizontalDistanceSqr() > WORK_REACH * WORK_REACH || Math.abs(delta.y) > 2.35) {
            unit.setTrenchDigging(false);
            crew.effort = 0;
            var here = inside(unit, crew.job.plan);
            if (here != null) {
                if (now >= crew.approach.nextPath) {
                    crew.approach.nextPath = now + 14;
                    var reached = walk(openTiles(unit, crew.job.plan), here);
                    var target = crew.job.plan.columns().stream()
                            .filter(c -> reached.containsKey(c.key()) && c.stand().subtract(aim).horizontalDistanceSqr() <= WORK_REACH * WORK_REACH
                                    && Math.abs(c.stand().y - aim.y) < 2.35)
                            .min(Comparator.comparingDouble(c -> c.stand().distanceToSqr(aim))).orElse(null);
                    if (target != crew.approach.goal) { crew.approach.goal = target; crew.approach.next = null; }
                    if (target == null) {
                        // 壕底暂时断开，先挖身边能接通的格子，再考虑经已完工的梯子换到另一段。
                        for (int i = crew.index + 1; i < crew.portion.size(); i++) {
                            var nearby = crew.portion.get(i).stand().subtract(unit.position());
                            if (nearby.horizontalDistanceSqr() > WORK_REACH * WORK_REACH || Math.abs(nearby.y) > .95) continue;
                            Collections.swap(crew.portion, crew.index, i);
                            resetWorkStep(crew);
                            return;
                        }
                        if (crew.job.plan.exits().stream().anyMatch(c -> reached.containsKey(c.key()) && usableLadder(unit, c))) {
                            crew.approach.destination = col.top().above();
                            crew.approach.nextPath = now;
                        }
                    }
                }
                if (crew.approach.goal != null) follow(unit, crew.approach, here, crew.approach.goal);
                else unit.stopActiveMovementIntent();
                return;
            }
            if (detouring) return;
            if (now >= crew.nextPath) {
                crew.nextPath = now + 14;
                if (unit.onGround()) {
                    var oldTrench = discover(unit);
                    if (oldTrench != null) {
                        crew.approach = new Passage(oldTrench, null, now + STALE);
                        crew.approach.destination = col.top().above();
                        unit.stopActiveMovementIntent();
                        return;
                    }
                }
                crew.staging = approachWork(crew, col);
            }
            if (crew.staging != null && unit.getNavigation().isDone()) stepOnGround(unit, crew.staging);
            return;
        }
        crew.approach.goal = null;
        crew.staging = null;
        unit.stopActiveMovementIntent();
        unit.setHywTarget(null);
        unit.setTarget(null);
        unit.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30, 25);
        unit.setTrenchDigging(true);
        if (crew.effort++ == 0) unit.swing(InteractionHand.MAIN_HAND, true);
        if (crew.effort < 10) return;
        Problem error = dig(crew.job, col);
        if (error != null) { end(crew.job, error); return; }
        crew.job.built.add(col.key());
        crew.job.progress = now;
        crew.index++;
        resetWorkStep(crew);
    }

    private static Vec3 approachWork(Crew crew, Column col) {
        var level = crew.job.level;
        var unit = crew.unit;
        var candidates = new ArrayList<Vec3>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x * x + z * z > 4) continue;
            var p = col.top().offset(x, 1, z);
            var tile = crew.job.plan.at(p.getX() + .5, p.getZ() + .5);
            if (tile != null && crew.job.built.contains(tile.key())) continue;
            for (int dy : new int[]{0, 1, -1}) {
                var pos = p.above(dy);
                if (!walkable(level, pos)) continue;
                Vec3 at = Vec3.atBottomCenterOf(pos);
                if (!WireClearance.blocked(unit, at, at)) candidates.add(at);
                break;
            }
        }
        // 优先站在不会被挖走的地面，并错开同队已选的落脚点。
        var reserved = new HashSet<Vec3>();
        for (var other : crew.job.workers) if (other != crew && other.staging != null) reserved.add(other.staging);
        candidates.sort(Comparator.comparingDouble(p -> p.subtract(unit.position()).horizontalDistance()
                + (crew.job.plan.at(p.x, p.z) == null ? 0 : 3) + (reserved.contains(p) ? 6 : 0)));
        net.minecraft.world.level.pathfinder.Path partial = null;
        for (int i = 0; i < Math.min(candidates.size(), 4); i++) {
            var point = candidates.get(i);
            var path = unit.getNavigation().createPath(BlockPos.containing(point), 0);
            if (path == null) continue;
            if (path.canReach()) {
                unit.getNavigation().moveTo(path, 1.05);
                return point;
            }
            if (partial == null) partial = path;
        }
        if (partial != null) unit.getNavigation().moveTo(partial, 1.05);
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private static Problem dig(Job job, Column col) {
        var level = job.level;
        if (!level.hasChunkAt(col.top())) return Problem.UNLOADED;
        if (!unchanged(level, col)) return Problem.CHANGED;
        var permits = (java.util.function.Predicate<BlockPos>)(p -> permitted(job.player, p));
        var houses = buildings(level, List.of(col.cell()));
        var problem = restriction(level, col, permits, houses);
        if (problem != null) return problem;
        if (col.ladder() != null && landing(level, col, job.plan.byCell(), permits, houses) == null) return Problem.LADDER;
        for (int i = 0; i < col.cut(); i++) if (!canBreak(job.player, col.top().below(i))) return Problem.PROTECTED;
        if (!unchanged(level, col)) return Problem.CHANGED;
        // 壕底和梯口都铺橡木下半砖，出口只在上格放梯子。
        final int silent = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        var snapshots = new ArrayList<BlockSnapshot>(col.cut());
        for (int i = 0; i < col.cut(); i++) snapshots.add(BlockSnapshot.create(level.dimension(), level, col.top().below(i)));
        boolean allowed = true;
        for (int i = col.cut() - 1; i >= 0; i--) allowed &= level.setBlock(col.top().below(i), col.result(i), silent);
        for (int i = 0; i < col.cut() && allowed; i++) {
            if (!col.result(i).isAir()) allowed = !ForgeEventFactory.onBlockPlace(job.player, snapshots.get(i),
                    col.slab() && i == col.cut() - 1 ? Direction.DOWN : col.ladder());
        }
        if (!allowed) {
            for (int i = 0; i < col.cut(); i++) level.setBlock(col.top().below(i), col.original().get(i), silent);
            return Problem.PROTECTED;
        }
        for (int i = col.cut() - 1; i >= 0; i--) {
            var pos = col.top().below(i);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), col.original().get(i), col.result(i), Block.UPDATE_ALL, 512);
        }
        level.levelEvent(2001, col.top(), Block.getId(col.cap()));
        return null;
    }

    private static boolean unchanged(ServerLevel level, Column col) {
        for (int i = 0; i < col.cut(); i++) if (level.getBlockState(col.top().below(i)) != col.original().get(i)) return false;
        return true;
    }

    private static Column inside(CommandableGunner unit, Plan plan) {
        var col = plan.at(unit.getX(), unit.getZ());
        return col != null && unit.getY() < col.surface() - .22 && unit.getY() > col.stand().y - .65 && openFloor(unit.level(), col) ? col : null;
    }

    // 兼容半砖梯口和旧式双梯口。只扫描加载中的、相连的壕底，不跨越实心墙。
    private static Plan discover(CommandableGunner unit) {
        Level level = unit.level();
        Column start = null;
        for (int dy : new int[]{1, 0}) {
            var c = liveColumn(level, unit.blockPosition().above(dy));
            if (c != null && unit.getY() < c.surface() - .22 && unit.getY() > c.stand().y - .65) { start = c; break; }
        }
        return start == null ? null : discover(unit, start);
    }

    private static Plan discover(CommandableGunner unit, Column start) {
        Level level = unit.level();
        var tiles = new LinkedHashMap<Long, Column>();
        var queue = new ArrayDeque<Column>();
        tiles.put(start.key(), start);
        queue.add(start);
        while (!queue.isEmpty() && tiles.size() < TrenchGeometry.MAX_CELLS) {
            var c = queue.removeFirst();
            for (Direction side : SIDES) {
                var neighbor = c.top().relative(side);
                long key = TrenchGeometry.Cell.key(neighbor.getX(), neighbor.getZ());
                if (tiles.containsKey(key)) continue;
                for (int dy : new int[]{0, 1, -1}) {
                    var next = liveColumn(level, neighbor.above(dy));
                    if (next == null) continue;
                    tiles.put(key, next);
                    queue.addLast(next);
                    break;
                }
            }
        }
        // 普通半砖地板不是战壕。即使梯口临时封住也保留识别，原地等候复查而非撞墙。
        if (tiles.values().stream().noneMatch(c -> c.ladder() != null && (c.slab() || usableLadder(unit, c)))) return null;
        return new Plan(null, List.copyOf(tiles.values()), Map.copyOf(tiles), List.of(), 0);
    }

    private static Column liveColumn(Level level, BlockPos top) {
        if (!level.hasChunkAt(top) || top.getY() - 2 < level.getMinBuildHeight()) return null;
        var upper = level.getBlockState(top);
        var lower = level.getBlockState(top.below());
        if (!level.getBlockState(top.above()).getCollisionShape(level, top.above()).isEmpty()
                || !level.getFluidState(top.above()).isEmpty()) return null;
        boolean slab = lower == SLAB;
        Direction side = upper.is(Blocks.LADDER) ? upper.getValue(LadderBlock.FACING).getOpposite() : null;
        if (side == null ? !slab || !upper.isAir() : !slab && lower != upper) return null;
        var cell = new TrenchGeometry.Cell(top.getX(), top.getZ(), top.getY() + 1, 0, 0, 0);
        var tile = new Column(cell, top, top.getY() + 1, TrenchShapeGenerator.DEPTH,
                List.of(), side, null, side != null && !slab);
        if (!openFloor(level, tile)) return null;
        if (side == null) {
            boolean wall = false;
            for (Direction d : SIDES) for (int distance = 1; distance <= 2; distance++) {
                var p = top.relative(d, distance);
                if (level.hasChunkAt(p) && level.getBlockState(p).isFaceSturdy(level, p, d.getOpposite())) wall = true;
            }
            if (!wall) return null;
        }
        return tile;
    }

    private static boolean openFloor(Level level, Column tile) {
        if (!level.hasChunkAt(tile.top()) || !level.getWorldBorder().isWithinBounds(tile.top())
                || (tile.slab() ? level.getBlockState(tile.floor()) != SLAB
                : !level.getBlockState(tile.floor()).isFaceSturdy(level, tile.floor(), Direction.UP))) return false;
        for (int i = 0; i < tile.cut(); i++) if (level.getBlockState(tile.top().below(i)) != tile.result(i)) return false;
        var head = tile.top().above();
        return level.getBlockState(head).getCollisionShape(level, head).isEmpty() && level.getFluidState(head).isEmpty();
    }

    static boolean walkable(Level level, BlockPos feet) {
        return level.hasChunkAt(feet) && level.getWorldBorder().isWithinBounds(feet)
                && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() && level.getFluidState(feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty() && level.getFluidState(feet.above()).isEmpty();
    }

    private static void enter(Crew crew) {
        var unit = crew.unit;
        var passage = crew.approach;
        Column here = inside(unit, passage.plan);
        long now = unit.level().getGameTime();
        boolean atPost = here == crew.slot && near(unit, crew.slot.stand(), .10, .10);
        if (atPost || (now + unit.getId()) % 20 == 0) {
            if (!openFloor(unit.level(), crew.slot) || occupied(crew.job, crew.slot)) {
                unit.stopActiveMovementIntent();
                if ((now + unit.getId()) % 20 == 0) replacePost(crew, here, now);
                return;
            }
            if (atPost) {
                unit.setDeltaMovement(Vec3.ZERO);
                holdPosition(unit, passage.plan);
                unit.setIdleFacingDirection(crew.yaw);
                unit.setImmediateVisualRotation(crew.yaw, crew.yaw, 0);
                release(crew);
                return;
            }
        }
        if (here != null && (!passage.climbing || crew.entry == null || here != crew.entry.tile()
                || near(unit, here.stand(), .22, .23))) {
            passage.climbing = passage.atLip = false;
            follow(unit, passage, here, crew.slot);
            if (passage.next == null && (now + unit.getId()) % 20 == 0) replacePost(crew, here, now);
            return;
        }
        if (passage.lastProgress == null || unit.position().distanceToSqr(passage.lastProgress) > .25 * .25) {
            passage.lastProgress = unit.position();
            passage.progressAt = now;
        }
        if (crew.entry != null && (!entryOpen(unit, crew.entry) || now - passage.progressAt > 100)) {
            crew.triedEntries.add(crew.entry);
            crew.entry = null;
            passage.climbing = passage.atLip = false;
            unit.stopActiveMovementIntent();
        }
        if (crew.entry == null) {
            if (now < passage.nextPath) return;
            crew.entry = chooseEntry(crew);
            if (crew.entry == null) {
                crew.triedEntries.clear();
                passage.nextPath = now + 12;
                return;
            }
            passage.nextPath = now;
            passage.progressAt = now;
        }
        var entry = crew.entry;
        Vec3 landing = Vec3.atBottomCenterOf(entry.landing());
        if (passage.climbing || near(unit, landing, .27, .32)) {
            if (!passage.climbing) unit.stopActiveMovementIntent();
            passage.climbing = true;
            descend(unit, passage, entry.tile());
        } else {
            // 寻到入口那一格，不让原寻路在相邻一格就认为到达。
            if (now >= passage.nextPath && unit.getNavigation().isDone()) {
                passage.nextPath = now + 12;
                var path = unit.getNavigation().createPath(entry.landing(), 0);
                if (path != null) unit.getNavigation().moveTo(path, 1.05);
            }
            if (unit.getNavigation().isDone()) stepOnGround(unit, landing);
        }
    }

    private static void replacePost(Crew crew, Column here, long now) {
        var job = crew.job;
        var open = openTiles(crew.unit, job.plan);
        var reachable = here == null ? open.keySet() : walk(open, here).keySet();
        var reserved = new HashSet<Long>();
        for (var other : job.workers) reserved.add(other.slot.key());
        var next = job.plan.columns().stream().filter(c -> reachable.contains(c.key()) && !reserved.contains(c.key()) && !occupied(job, c))
                .map(c -> post(job, c)).min(Comparator.comparingDouble(p -> p.penalty + p.tile.stand().distanceTo(crew.slot.stand()))).orElse(null);
        if (next == null) return;
        crew.slot = next.tile;
        crew.yaw = next.yaw;
        crew.entry = null;
        crew.triedEntries.clear();
        crew.approach = new Passage(job.plan, null, now + STALE * 2);
        job.postsChanged = true;
    }

    private static Entry chooseEntry(Crew crew) {
        var unit = crew.unit;
        var passage = crew.approach;
        var tiles = openTiles(unit, passage.plan);
        if (!tiles.containsKey(crew.slot.key())) return null;
        var connected = walk(tiles, crew.slot);
        Entry best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (var tile : passage.plan.columns()) {
            if (!connected.containsKey(tile.key())) continue;
            for (Direction side : SIDES) {
                var landing = tile.top().relative(side).above();
                if (passage.plan.at(landing.getX() + .5, landing.getZ() + .5) != null) continue;
                boolean ladder = side == tile.ladder();
                var feet = Vec3.atBottomCenterOf(landing);
                // 脚边可直接入壕。远处优先梯口，也允许从同岸的安全壕沿下去，避免绕去对岸。
                var candidate = new Entry(tile, landing, ladder);
                double score = feet.distanceToSqr(unit.position()) + Math.min(18, tile.stand().distanceToSqr(crew.slot.stand()) * .25)
                        + (ladder || near(unit, feet, 1.55, .33) ? 0 : 3);
                if (score < bestScore && !crew.triedEntries.contains(candidate) && entryOpen(unit, candidate)) {
                    bestScore = score;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private static boolean entryOpen(CommandableGunner unit, Entry entry) {
        var level = unit.level();
        var tile = entry.tile();
        var head = tile.top().above(2);
        return openFloor(level, tile) && walkable(level, entry.landing())
                && level.getBlockState(head).getCollisionShape(level, head).isEmpty()
                && level.getFluidState(head).isEmpty() && (!entry.ladder() || usableLadder(unit, tile));
    }

    private static void descend(CommandableGunner unit, Passage passage, Column tile) {
        Vec3 bottom = tile.stand();
        if (!passage.atLip) {
            // 先对齐列中心，再垂直下落；不要斜着蹭着墙往下。
            var center = new Vec3(bottom.x, unit.getY(), bottom.z);
            // 梯子还占了一截格宽，身体没对正时脚会踩在梯子顶面。
            if (!near(unit, center, tile.ladder() == null ? .14 : .03, .01)) {
                micro(unit, center, .15);
                return;
            }
            passage.atLip = true;
        }
        micro(unit, bottom, .20);
    }

    private static void holdPosition(CommandableGunner unit, Plan plan) {
        unit.stopActiveMovementIntent();
        unit.setHomePosition(unit.blockPosition());
        unit.setCommandHold(true);
        STATIONS.put(unit, new Station(plan));
    }

    private static void walkInside(CommandableGunner unit, Passage passage) {
        var here = inside(unit, passage.plan);
        var target = passage.destinationTile;
        if (here == target && near(unit, target.stand(), .25, .23)) {
            if (passage.onExit == null) {
                PASSAGES.remove(unit, passage);
                holdPosition(unit, passage.plan);
            } else AFTER_AI.add(() -> {
                if (PASSAGES.remove(unit, passage)) passage.onExit.run();
            });
        } else if (passage.climbing && passage.ladder != null && (here == null
                || here == passage.ladder && !near(unit, here.stand(), .22, .23))) {
            descend(unit, passage, passage.ladder);
        } else if (here != null) {
            passage.climbing = passage.atLip = false;
            follow(unit, passage, here, target);
        }
    }

    private static boolean validOrder(CommandableGunner unit, Passage passage) {
        if (unit.level().getGameTime() <= passage.expires && passage.commander != null && passage.commander.isAlive()
                && !passage.commander.isRemoved() && RtsOrders.allowed(passage.commander, unit)) return true;
        PASSAGES.remove(unit, passage);
        unit.stopActiveMovementIntent();
        if (passage.destinationTile == null && passage.commander != null && !passage.commander.isRemoved()) {
            message(passage.commander, Problem.LADDER.key());
        }
        return false;
    }

    static boolean controlling(CommandableGunner unit) {
        if (unit.level().isClientSide) return false;
        if (PASSAGES.containsKey(unit) || RECOVERY.containsKey(unit)) return true;
        var crew = CREWS.get(unit);
        return crew != null && (crew.approach.destination != null || crew.approach.climbing || inside(unit, crew.job.plan) != null);
    }

    static boolean recovering(CommandableGunner unit) { return RECOVERY.containsKey(unit); }

    // 虚影给的是半砖上的脚底坐标，普通移动也可能给出其上方的空气格。
    private static Column markerColumn(Level level, BlockPos point) {
        if (point == null || !level.hasChunkAt(point)) return null;
        var state = level.getBlockState(point);
        if (state == SLAB) return liveColumn(level, point.above());
        if (level.getBlockState(point.below()) == SLAB) return liveColumn(level, point);
        if (!state.is(Blocks.LADDER)) return null;
        return liveColumn(level, level.getBlockState(point.above()) == state ? point.above() : point);
    }

    // 普通移动的到达半径可能同时包含岸上和壕底。仅在原命令准备结束时核对实际落脚高度。
    public static boolean aboveTrenchMarker(BaseCombatEntity entity, BlockPos point) {
        if (!(entity instanceof CommandableGunner unit) || unit.level().isClientSide || unit.isPassenger()
                || point == null) return false;
        var pass = RECOVERY.get(unit);
        if (pass != null && pass.destinationTile != null && point.equals(pass.destination)) {
            return unit.getY() > pass.destinationTile.stand().y + .1;
        }
        if (unit.getY() <= point.getY() && unit.onGround()) return false;
        var tile = markerColumn(unit.level(), point);
        return tile != null && unit.getY() > tile.stand().y + .1 && discover(unit, tile) != null;
    }

    /** 先验脚边，再从目标格反查连通的壕底。普通地面行军不扫描整条战壕。 */
    private static Passage markerDrop(CommandableGunner unit, BlockPos feet, BlockPos point, long now) {
        var level = unit.level();
        if (point.getY() >= feet.getY()) return null;
        var target = markerColumn(level, point);
        if (target == null) return null;
        boolean nearby = false;
        for (int dx = -1; dx <= 1 && !nearby; dx++) for (int dz = -1; dz <= 1; dz++) {
            var p = feet.offset(dx, -2, dz);
            if (!level.hasChunkAt(p)) continue;
            var state = level.getBlockState(p);
            if (state == SLAB || state.is(Blocks.LADDER)) { nearby = true; break; }
        }
        if (!nearby) return null;
        var plan = discover(unit, target);
        if (plan == null) return null;
        var pass = new Passage(plan, null, now + STALE);
        pass.destinationTile = target;
        double best = Double.POSITIVE_INFINITY;
        for (var tile : plan.columns()) {
            var top = tile.top();
            int dx = top.getX() - feet.getX(), dz = top.getZ() - feet.getZ();
            if (Math.abs(dx) > 1 || Math.abs(dz) > 1 || top.getY() != feet.getY() - 1) continue;
            var head = top.above(2);
            if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty() || !level.getFluidState(head).isEmpty()) continue;
            // 身体中心已经越过边线、脚后跟还踩在岸上时，脚下不是完整方块，不应再要求岸上有路。
            if (dx == 0 && dz == 0) {
                pass.entry = tile;
                pass.approachLip = null;
                break;
            }
            for (var side : SIDES) {
                var bank = top.relative(side).above();
                if (bank.distManhattan(feet) > 1) continue;
                var lip = Vec3.atBottomCenterOf(bank);
                double score = unit.position().distanceToSqr(lip) + .1 * tile.stand().distanceTo(target.stand());
                if (score >= best || !entryOpen(unit, new Entry(tile, bank, side == tile.ladder()))) continue;
                // 斜着走到壕角，先沿有承重的岸边对齐，再直着跨入壕内。
                if (!bank.equals(feet) && !CoverLayout.straight(level, unit, unit.position(), lip, 1.6)) continue;
                best = score;
                pass.entry = tile;
                pass.approachLip = bank.equals(feet) ? null : lip;
            }
        }
        return pass.entry == null ? null : pass;
    }

    /** 普通命令半路落壕时从移动控制器接管脚步，不清掉正在执行的目标。 */
    static boolean recover(CommandableGunner unit, Object intent, Vec3 dest) {
        var pass = RECOVERY.get(unit);
        if (pass != null && (pass.intent != intent || assigned(unit) || unit.commandHold() || unit.isHolding())) {
            RECOVERY.remove(unit);
            pass = null;
        }
        if (assigned(unit) || unit.commandHold() || unit.isHolding() || unit.isPassenger() || unit.isArmyRecallFrozen()) return false;
        if (unit.coverOrder != null && unit.coverOrder.precise && unit.onGround()) {
            // 同一格里的虚影未必在正中心。最后一段直线由掩体命令走完，避免两种移动来回抢方向。
            RECOVERY.remove(unit);
            return false;
        }
        long now = unit.level().getGameTime();
        if (pass == null) {
            if (dest == null || unit.isInWater()) return false;
            var level = unit.level();
            var feet = unit.blockPosition();
            var floor = level.getBlockState(feet);
            // 绝大多数地面步兵在这里返回；不对每名士兵每帧扫描整条战壕。
            boolean below = floor == SLAB || floor.is(Blocks.LADDER) || level.getBlockState(feet.below()) == SLAB;
            var point = BlockPos.containing(dest);
            if (!below) {
                if (!unit.onGround() || (now + unit.getId()) % 5 != 0) return false;
                // 明确指向壕底的命令优先，不能套用跨壕绕行的距离和路径完成条件。
                pass = markerDrop(unit, feet, point, now);
            }
            if (pass == null) {
                Column entry = null;
                Plan plan;
                if (below) plan = discover(unit);
                else {
                    // 目标在壕外时，仍只在普通导航无路可走且能爬出时借道。
                    var path = unit.getNavigation().getPath();
                    if (path != null && !path.isDone() && path.canReach()) return false;
                    Vec3 delta = dest.subtract(unit.position());
                    if (delta.horizontalDistanceSqr() < 1) return false;
                    Direction side = Direction.getNearest(delta.x, 0, delta.z);
                    var top = feet.below().relative(side);
                    if (!level.hasChunkAt(top) || level.getBlockState(top.below()) != SLAB || !walkable(level, feet)) return false;
                    entry = liveColumn(level, top);
                    if (entry == null || !entryOpen(unit, new Entry(entry, feet, false))) return false;
                    plan = discover(unit, entry);
                }
                if (plan == null) return false;
                var from = entry != null ? entry : inside(unit, plan);
                if (from == null) return false;
                pass = new Passage(plan, null, now + STALE);
                pass.entry = entry;
                pass.destinationTile = trenchTarget(unit, plan, from, point, null);
                if (entry != null && pass.destinationTile == null && plan.exits().stream().noneMatch(c -> usableLadder(unit, c))) return false;
                if (pass.destinationTile == from && near(unit, from.stand(), .28, .3)) return false;
            }
            if (!infantry(unit)) return false;
            pass.intent = intent;
            pass.destination = point;
            pass.lastProgress = unit.position();
            pass.progressAt = now;
            RECOVERY.put(unit, pass);
        }
        if (dest != null && !pass.climbing && !pass.landed && !pass.destination.equals(BlockPos.containing(dest))) {
            var here = inside(unit, pass.plan);
            if (here != null) {
                var next = BlockPos.containing(dest);
                var tile = trenchTarget(unit, pass.plan, here, next, null);
                if (tile != pass.destinationTile || pass.destination.distSqr(next) > 16) resetExit(pass);
                pass.destination = next;
                pass.destinationTile = tile;
            }
        }
        var here = inside(unit, pass.plan);
        if (pass.entry != null) {
            // 刚低于壕沿时 inside 已经有值，但此时身体还没落稳，不能抢先沿壕底转弯。
            if ((here == null || here == pass.entry && !near(unit, here.stand(), .22, .1))
                    && now - pass.progressAt < 40 && openFloor(unit.level(), pass.entry)) {
                if (pass.approachLip != null && !near(unit, pass.approachLip, .16, .25)) {
                    stepOnGround(unit, pass.approachLip);
                } else {
                    pass.approachLip = null;
                    descend(unit, pass, pass.entry);
                }
                return true;
            }
            pass.entry = null;
            pass.atLip = false;
        }
        if (pass.destinationTile != null) {
            if (here == null || near(unit, pass.destinationTile.stand(), .28, .3)) pass.finished = true;
            else follow(unit, pass, here, pass.destinationTile);
        } else climbOut(unit, pass);
        if (pass.finished) {
            RECOVERY.remove(unit);
            if (!unit.getNavigation().isDone()) unit.getNavigation().recomputePath();
            CoverOrders.resumeAfterTrench(unit);
        }
        return true;
    }

    private static void resetExit(Passage pass) {
        pass.ladder = pass.next = pass.goal = null;
        pass.rim.clear();
        pass.climbing = pass.atLip = pass.landed = false;
        pass.nextPath = 0;
    }

    private static void finishExit(CommandableGunner unit, Passage pass) {
        if (pass.finished) return;
        pass.finished = true;
        STATIONS.remove(unit);
        if (pass.onExit != null) AFTER_AI.add(() -> {
            if (PASSAGES.remove(unit, pass)) pass.onExit.run();
        });
    }

    private static void climbOut(CommandableGunner unit, Passage passage) {
        long now = unit.level().getGameTime();
        Column inside = inside(unit, passage.plan);
        if (passage.lastProgress == null || unit.position().subtract(passage.lastProgress).horizontalDistanceSqr() > .25 * .25
                || passage.climbing && unit.getY() > passage.lastProgress.y + .25) {
            passage.lastProgress = unit.position();
            passage.progressAt = now;
            passage.expires = now + STALE;
        }
        if (passage.landed && inside == null) {
            var next = passage.rim.peekFirst();
            if (next == null || !walkable(unit.level(), next) || now - passage.progressAt > 30
                    || !near(unit, Vec3.atBottomCenterOf(next), 1.55, .35)) finishExit(unit, passage);
            else {
                var at = Vec3.atBottomCenterOf(next);
                micro(unit, at, .18);
                if (near(unit, at, .12, .2)) passage.rim.removeFirst();
            }
            return;
        }
        if (passage.ladder != null && (passage.landed || !usableLadder(unit, passage.ladder) || now - passage.progressAt > 35)) {
            passage.tried.add(passage.ladder.key());
            resetExit(passage);
        }
        if (passage.ladder == null) {
            if (inside == null) {
                if (unit.onGround()) finishExit(unit, passage);
                return;
            }
            if (now < passage.nextPath) return;
            passage.nextPath = now + 10;
            var route = bestExit(unit, passage, inside);
            if (route == null) { passage.tried.clear(); return; }
            passage.ladder = passage.plan.byCell().get(route.key());
            for (var point : route.rim()) passage.rim.addLast(new BlockPos(point.x(), point.y(), point.z()));
            passage.progressAt = now;
        }
        var ladder = passage.ladder;
        Vec3 exit = Vec3.atBottomCenterOf(ladder.exit());
        if (passage.climbing || near(unit, ladder.stand(), .28, .8)) {
            passage.climbing = true;
            Vec3 lip = new Vec3(ladder.stand().x, exit.y + .06, ladder.stand().z);
            if (!passage.atLip) {
                // 先贴到梯子所在格的中心，再直着爬到墙面以上，避免横着顶墙。
                if (unit.position().subtract(lip).horizontalDistanceSqr() > .13 * .13) {
                    micro(unit, new Vec3(lip.x, unit.getY(), lip.z), .16);
                    return;
                }
                if (unit.getY() < exit.y + .035) micro(unit, lip, .24);
                if (unit.getY() < exit.y + .035) return;
                passage.atLip = true;
            }
            if (unit.getY() < exit.y - .04) micro(unit, new Vec3(unit.getX(), lip.y, unit.getZ()), .24);
            else {
                // 爬到顶后连续跨上地面；不在梯顶等待、也不在人为停步后才开始寻路。
                micro(unit, exit, .19);
                if (near(unit, exit, .14, .2) && unit.getY() >= exit.y - .04) {
                    passage.landed = true;
                    if (passage.rim.isEmpty()) finishExit(unit, passage);
                }
            }
        } else if (inside != null) follow(unit, passage, inside, ladder);
        else if (near(unit, exit, .4, .4)) {
            // 士兵已在梯口外（例如被其他单位挤上去），仍先走到出口中心再交还命令。
            passage.climbing = passage.atLip = true;
        }
    }

    private static boolean usableLadder(CommandableGunner unit, Column tile) {
        var level = unit.level();
        if (tile.ladder() == null || !openFloor(level, tile) || !walkable(level, tile.exit())) return false;
        var head = tile.top().above(2);
        if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty() || !level.getFluidState(head).isEmpty()) return false;
        for (int i = 0; i < tile.cut() - (tile.slab() ? 1 : 0); i++) {
            var support = tile.top().below(i).relative(tile.ladder());
            if (!level.hasChunkAt(support) || !level.getBlockState(support).isFaceSturdy(level, support, tile.ladder().getOpposite())) return false;
        }
        return true;
    }

    // 只读预览：沿用实际出壕时的梯口和绕岸规则，不创建移动任务。上岸后仍由掩体指令接管。
    static CoverLayout.Route coverExit(CommandableGunner unit, Vec3 target) {
        var plan = discover(unit);
        if (plan == null) return null;
        var from = inside(unit, plan);
        if (from == null) return null;
        var pass = new Passage(plan, null, 0);
        pass.destination = BlockPos.containing(target);
        var exit = bestExit(unit, pass, from);
        if (exit == null) return null;
        var ladder = plan.byCell().get(exit.key());
        var parents = walk(openTiles(unit, plan), from);
        var steps = new ArrayDeque<Vec3>();
        for (long key = ladder.key(); key != from.key(); key = parents.get(key)) {
            steps.addFirst(plan.byCell().get(key).stand());
        }
        steps.addFirst(unit.position());
        steps.add(Vec3.atBottomCenterOf(ladder.exit()));
        for (var p : exit.rim()) steps.add(new Vec3(p.x() + .5, p.y(), p.z() + .5));
        if (!CoverLayout.straight(unit.level(), unit, steps.getLast(), target, 18)) return null;
        steps.add(target);
        return new CoverLayout.Route(null, List.copyOf(steps));
    }

    private static TrenchBank.Route bestExit(CommandableGunner unit, Passage passage, Column from) {
        var open = openTiles(unit, passage.plan);
        var parents = walk(open, from);
        var exits = new ArrayList<TrenchBank.Exit>();
        var traffic = new HashMap<BlockPos, Integer>();
        if (!unit.level().isClientSide) for (var group : List.of(PASSAGES, RECOVERY)) group.forEach((other, pass) -> {
            if (other != unit && other.level() == unit.level() && pass.ladder != null && !pass.landed)
                traffic.merge(pass.ladder.top(), 1, Integer::sum);
        });
        for (var c : passage.plan.exits()) {
            if (!parents.containsKey(c.key()) || passage.tried.contains(c.key()) || !usableLadder(unit, c)) continue;
            int length = 0;
            for (long key = c.key(); key != from.key(); key = parents.get(key)) length++;
            var p = c.exit();
            exits.add(new TrenchBank.Exit(c.key(), new TrenchBank.Point(p.getX(), p.getY(), p.getZ()),
                    length + traffic.getOrDefault(c.top(), 0) * 3.5));
        }
        return TrenchBank.choose((x, z) -> open.containsKey(TrenchGeometry.Cell.key(x, z)),
                p -> walkable(unit.level(), new BlockPos(p.x(), p.y(), p.z())),
                passage.destination.getX(), passage.destination.getZ(), exits);
    }

    private static Map<Long, Column> openTiles(CommandableGunner unit, Plan plan) {
        var map = new HashMap<Long, Column>();
        for (var c : plan.columns()) if (openFloor(unit.level(), c)) map.put(c.key(), c);
        return map;
    }

    private static void follow(CommandableGunner unit, Passage pass, Column from, Column goal) {
        if (pass.goal != goal || pass.next == null || !openFloor(unit.level(), pass.next) || near(unit, pass.next.stand(), .25, .6)) {
            pass.goal = goal;
            long next = goal.key();
            if (!from.equals(goal)) {
                var route = walk(openTiles(unit, pass.plan), from);
                Long parent = route.get(next);
                if (parent == null) { pass.next = null; return; }
                while (parent != from.key()) { next = parent; parent = route.get(next); }
            }
            pass.next = pass.plan.byCell().get(next);
        }
        if (pass.next != null && openFloor(unit.level(), pass.next)) {
            Vec3 point = pass.next.stand();
            double rise = point.y - unit.getY();
            // 只允许沿已验证的相邻壕底跨阶，不再朝墙面连续发跳跃指令。
            if (rise > .01 && point.y - from.stand().y > .04) {
                if (point.y - from.stand().y > 1.05 && from.ladder() == null) { pass.next = null; return; }
                micro(unit, new Vec3(from.stand().x, point.y + .04, from.stand().z), .19);
            } else {
                micro(unit, new Vec3(point.x, unit.getY() - (rise < -.1 ? .08 : 0), point.z), pass.commander == null ? .14 : .18);
            }
        }
    }

    private static void stepOnGround(CommandableGunner unit, Vec3 point) {
        var delta = point.subtract(unit.position());
        if (delta.horizontalDistanceSqr() > 2.5 || Math.abs(delta.y) > .4) return;
        // 入口落脚格本身是安全地面，但它和壕沿之间的中点可能正好落在壕沟空格上。
        // 先确认终点有承重，再做受碰撞限制的短步；不能用中点是否有地面来否决最后一步。
        var target = BlockPos.containing(point);
        if (walkable(unit.level(), target)) {
            micro(unit, new Vec3(point.x, unit.getY(), point.z), .12);
            return;
        }
        // 只在地面连续、下一小步有承重点时对齐出口，不跳下外墙。
        var next = unit.position().add(delta.x * .55, 0, delta.z * .55);
        var check = BlockPos.containing(next.x, next.y + .06, next.z);
        if (walkable(unit.level(), check)) micro(unit, new Vec3(point.x, unit.getY(), point.z), .12);
    }

    private static boolean near(CommandableGunner unit, Vec3 at, double horizontal, double vertical) {
        Vec3 delta = at.subtract(unit.position());
        return delta.horizontalDistanceSqr() <= horizontal * horizontal && Math.abs(delta.y) <= vertical;
    }

    /** 依靠真实碰撞移动半步，不传送；最后在梯子外的台面交还控制。 */
    private static boolean micro(CommandableGunner unit, Vec3 target, double speed) {
        Vec3 delta = target.subtract(unit.position());
        if (delta.lengthSqr() < .0004) return false;
        // 清掉地表导航上一拍留下的转向，避免它在同一拍把单位带离壕底路线。
        if (!RECOVERY.containsKey(unit)) unit.stopActiveMovementIntent();
        unit.setDeltaMovement(Vec3.ZERO);
        unit.resetFallDistance();
        if (delta.horizontalDistanceSqr() > .0025) unit.setYRot((float)Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
        unit.move(MoverType.SELF, delta.scale(Math.min(1, speed / delta.length())));
        return true;
    }
}

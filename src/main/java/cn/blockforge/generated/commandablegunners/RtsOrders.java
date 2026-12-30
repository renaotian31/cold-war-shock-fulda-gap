package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.RoutePreview.Kind;
import cn.blockforge.generated.commandablegunners.RoutePreview.Phase;
import cn.blockforge.generated.commandablegunners.RoutePreview.Mark;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFormationManager;
import ydmsama.hundred_years_war.main.entity.utils.CombatSurfaceTarget;
import ydmsama.hundred_years_war.main.entity.utils.ManualOrderAdmission;
import ydmsama.hundred_years_war.main.entity.utils.ManualSurfaceMovement;
import ydmsama.hundred_years_war.main.entity.utils.PathingTaskManagerRegistry;
import ydmsama.hundred_years_war.main.entity.goals.FollowEntityGoal;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import ydmsama.hundred_years_war.main.utils.FreecamStateManager;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.*;

/** 每个玩家有自己的草稿。执行时只让参与上一步的兵等待，互不重叠的分队可以同时出发。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class RtsOrders {
    private static final int LIMIT = 64;
    private static final Map<ServerPlayer, RtsOrders> plans = new HashMap<>();
    private static Step dispatch;
    private static boolean forwardingMove;
    private final List<Step> draft = new ArrayList<>();
    private final List<Step> remaining = new ArrayList<>();
    private record Running(Step step, Set<Goal> goals, PassengerStop stop) {}

    // 只从正在执行的路线查名单。撤销、下线、完成后自动释放，不保留全局乘客引用。
    static boolean assignedForPickup(BaseCombatEntity passenger) {
        for (var plan : plans.values()) for (var run : plan.waiting.values()) {
            if (run.stop != null && run.stop.assigned(passenger)) return true;
        }
        return false;
    }
    private final Map<UUID, Running> waiting = new LinkedHashMap<>();
    private boolean recording;
    private boolean dirty;

    private static final class Step {
        final Set<UUID> units;
        final BlockPos point;
        final Runnable action;
        final int number;
        final Kind kind;
        boolean fast;
        Float facing;
        BlockHitResult hit;
        boolean queue;
        Kind transfer;
        UUID follow;
        Step(int number, Kind kind, Set<UUID> units, BlockPos point, Runnable action) {
            this.number = number;
            this.kind = kind;
            this.units = units;
            this.point = point;
            this.action = action;
        }
    }

    public enum Key { ROUTE, POSTURE, LOAD, UNLOAD;
        public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }
    }

    static void register(SimpleChannel channel) {
        channel.messageBuilder(Key.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder((key, buf) -> buf.writeEnum(key)).decoder(buf -> buf.readEnum(Key.class))
                .consumerMainThread((key, ctx) -> press(ctx.get().getSender(), key)).add();
    }

    static boolean replaying() { return dispatch != null; }
    static boolean fastLeg() { return dispatch != null && dispatch.fast; }
    public static boolean tracking(ServerPlayer player) { return !replaying() && plans.containsKey(player); }
    static boolean coverRecording(ServerPlayer player) {
        var plan = plans.get(player);
        return plan != null && plan.recording;
    }

    private static void press(ServerPlayer player, Key key) {
        if (player == null || !player.isAlive() || player.isSpectator() || !FreecamStateManager.isPlayerInFreecam(player)) return;
        if (key == Key.LOAD || key == Key.UNLOAD) {
            RtsOrders plan = plans.get(player);
            if (plan == null || !plan.recording) return;
            Step last = plan.draft.isEmpty() ? null : plan.draft.get(plan.draft.size() - 1);
            if (last == null || last.kind != Kind.MOVE || last.point == null || last.units.stream()
                    .noneMatch(id -> GroundVehicleOperator.vehicleOf(resolve(player, id)) != null)) {
                message(player, "vehicle_first", 0);
                return;
            }
            Kind transfer = key == Key.LOAD ? Kind.LOAD : Kind.UNLOAD;
            last.transfer = last.transfer == transfer ? null : transfer;
            plan.dirty = true;
            message(player, last.transfer == null ? "drive" : transfer == Kind.LOAD ? "load" : "unload", last.number);
            return;
        }
        if (key == Key.POSTURE) {
            Runnable change = () -> UnitStance.cycle(player, SelectionSystem.getSelection(player).getEntities());
            RtsOrders plan = plans.get(player);
            if (plan != null && plan.recording) intercept(player, null, change);
            else change.run();
            return;
        }
        RtsOrders plan = plans.computeIfAbsent(player, ignored -> new RtsOrders());
        plan.recording = !plan.recording;
        plan.dirty = true;
        if (plan.recording) {
            message(player, "start", 0);
        } else {
            int count = plan.draft.size();
            Set<UUID> replaced = new HashSet<>();
            for (Step step : plan.draft) replaced.addAll(step.units);
            plan.cancel(replaced);
            plan.remaining.addAll(plan.draft);
            plan.draft.clear();
            message(player, count == 0 ? "empty" : "execute", count);
        }
    }

    static boolean allowed(ServerPlayer player, BaseCombatEntity unit) {
        return unit.isAlive() && unit.level() == player.level() && !unit.isArmyRecallFrozen()
                && ServerRelationHelper.hasControlOver(player, unit);
    }

    private static void message(ServerPlayer player, String key, int count) {
        player.displayClientMessage(Component.translatable("message.commandable_gunners.route." + key, count), true);
    }

    public static boolean intercept(ServerPlayer player, BlockPos point, Runnable action) {
        return intercept(player, point, Kind.MOVE, action);
    }

    public static boolean intercept(ServerPlayer player, BlockPos point, Kind kind, Runnable action) {
        if (player == null || !tracking(player)) return false;
        RtsOrders plan = plans.get(player);
        Set<UUID> selected = new LinkedHashSet<>();
        for (var unit : SelectionSystem.getSelection(player).getEntities())
            if (allowed(player, unit)) selected.add(unit.getUUID());
        return plan.record(player, selected, point, kind, action);
    }

    /** 右键跟随载具使用原跟随命令，但战壕内的兵需先爬出；路线录制也保留目标实体。 */
    public static boolean interceptFollow(ServerPlayer player, UUID target, boolean queue, Runnable action) {
        if (player == null || replaying() || forwardingMove || !player.isAlive() || player.isSpectator()) return false;
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        var units = selection.getEntities().stream().filter(u -> allowed(player, u)).distinct().toList();
        Set<UUID> selected = new LinkedHashSet<>();
        for (var unit : units) selected.add(unit.getUUID());
        var plan = plans.get(player);
        if (plan != null) {
            int before = plan.draft.size();
            if (plan.record(player, selected, null, Kind.MOVE, action, null, null, queue)) {
                if (plan.draft.size() > before) plan.draft.get(before).follow = target;
                return true;
            }
        }
        if (player.serverLevel().getEntity(target) != null) {
            for (var unit : units) if (unit instanceof CommandableGunner gunner) CoverOrders.cancel(gunner);
        }
        if (!TrenchWork.movingFromTrench(units)) return false;
        var step = new Step(0, Kind.MOVE, selected, null, action);
        step.follow = target;
        step.queue = queue;
        dispatchStep(player, step, units);
        return true;
    }

    public static boolean interceptAttack(ServerPlayer player, Runnable action) {
        if (player == null || !tracking(player)) return false;
        RtsOrders plan = plans.get(player);
        if (plan.recording) return intercept(player, null, action);
        // 临时点名射击不取消正在执行的路线，也不删掉后面的路点。
        Set<UUID> replaced = new HashSet<>();
        for (var unit : SelectionSystem.getSelection(player).getEntities()) {
            if (allowed(player, unit) && !MarchFire.moving(unit)) replaced.add(unit.getUUID());
        }
        plan.cancel(replaced);
        return false;
    }

    public static boolean individual(ServerPlayer player, int id, Runnable action) {
        if (player == null || !tracking(player) || !(player.level().getEntity(id) instanceof BaseCombatEntity unit)
                || !EnemyUnitPacket.supports(unit) || !allowed(player, unit)) return false;
        return plans.get(player).record(player, new LinkedHashSet<>(Set.of(unit.getUUID())), null, Kind.MOVE, action);
    }

    public static boolean interceptMove(ServerPlayer player, BlockPos point, BlockHitResult hit, boolean queue, Runnable originalMove) {
        if (player == null || replaying() || forwardingMove || !player.isAlive() || player.isSpectator()) return false;
        boolean inRts = FreecamStateManager.isPlayerInFreecam(player);
        RtsOrders plan = plans.get(player);
        if (!inRts && plan == null) return false;
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        var units = selection.getEntities().stream().filter(unit -> allowed(player, unit)).distinct().toList();
        if (!queue && hit != null && CoverOrders.overridesMove(player, units, hit.getBlockPos(), point)) return true;
        return move(player, units, point, null, hit, queue, originalMove, inRts);
    }

    static void formation(ServerPlayer player, List<BaseCombatEntity> units, BlockPos point,
                          float yaw, boolean queue, Runnable originalMove) {
        move(player, units, point, yaw, null, queue, originalMove, true);
    }

    private static boolean move(ServerPlayer player, List<BaseCombatEntity> units, BlockPos point,
                                Float yaw, BlockHitResult hit, boolean queue, Runnable originalMove, boolean inRts) {
        Set<UUID> selected = new LinkedHashSet<>();
        for (var unit : units) selected.add(unit.getUUID());
        RtsOrders plan = plans.get(player);
        if (plan != null && plan.record(player, selected, point, Kind.MOVE, originalMove, yaw, hit, queue)) return true;
        if (point != null && player.serverLevel().isInWorldBounds(point) && player.serverLevel().getWorldBorder().isWithinBounds(point)) {
            for (var unit : units) {
                // 同选驾驶员和已在这台车后探头的兵时，共用车辆命令；单选步兵仍可直接改令。
                if (unit instanceof CommandableGunner gunner && !RearEscort.paired(unit, units)) CoverOrders.cancel(gunner);
                // 防御工单只由停止按钮解除，普通移动不能撤销已经付款的工程。
            }
        }
        // 混编轻点也使用同一套车前兵后规则，纯步兵和单车保留原来的点按操作。
        if (yaw == null && !TrenchWork.movingFromTrench(units)) {
            if (!inRts) return false;
            long count = units.stream().filter(VehicleFormation::groundDriver).limit(2).count();
            if (count == 0 || count == 1 && units.stream().noneMatch(VehicleFormation::foot)
                    && FormationRules.allows(units)) return false;
        }
        if (point == null || !player.serverLevel().isInWorldBounds(point)
                || !player.serverLevel().getWorldBorder().isWithinBounds(point)) return true;
        var step = new Step(0, Kind.MOVE, selected, point, originalMove);
        step.facing = yaw;
        step.hit = hit;
        step.queue = queue;
        dispatchStep(player, step, units);
        return true;
    }

    private boolean record(ServerPlayer player, Set<UUID> selected, BlockPos point, Kind kind, Runnable action) {
        return record(player, selected, point, kind, action, null, null, false);
    }

    private boolean record(ServerPlayer player, Set<UUID> selected, BlockPos point, Kind kind, Runnable action,
                           Float yaw, BlockHitResult hit, boolean queue) {
        if (!recording || !FreecamStateManager.isPlayerInFreecam(player)) {
            cancel(selected);
            return false;
        }
        if (selected.isEmpty()) {
            message(player, "select", 0);
            return true;
        }
        if (kind == Kind.MOVE && point != null) {
            // 录制时就剔除同车乘客，避免在卸客点下车后又跟着车跑向下一点。
            for (UUID id : List.copyOf(selected)) {
                var driver = resolve(player, id);
                var vehicle = GroundVehicleOperator.vehicleOf(driver);
                if (vehicle != null) for (var rider : vehicle.getPassengers()) {
                    if (rider != driver) selected.remove(rider.getUUID());
                }
            }
        }
        int count = draft.size();
        Step previous = count > 0 ? draft.get(count - 1) : null;
        if (point != null && previous != null && kind == Kind.MOVE && previous.kind == kind
                && point.equals(previous.point) && selected.equals(previous.units) && Objects.equals(yaw, previous.facing)) {
            previous.fast = true;
            dirty = true;
            message(player, "sprint", count);
        } else if (count >= LIMIT) {
            message(player, "limit", LIMIT);
        } else {
            Step step = new Step(count + 1, kind, selected, point, action);
            step.facing = yaw;
            step.hit = hit;
            step.queue = queue;
            draft.add(step);
            dirty = true;
            message(player, "record", count + 1);
        }
        return true;
    }

    static void replaceWithTrench(ServerPlayer player, Collection<? extends BaseCombatEntity> units) {
        var plan = plans.get(player);
        if (plan == null) return;
        var ids = new HashSet<UUID>();
        for (var unit : units) ids.add(unit.getUUID());
        plan.cancel(ids);
    }

    private void cancel(Set<UUID> units) {
        for (Step step : remaining) dirty |= step.units.removeAll(units);
        remaining.removeIf(step -> step.units.isEmpty());
        dirty |= waiting.keySet().removeAll(units);
    }

    // 按每个士兵的上一个位置连线。分队拆分、合并或部分改令时，不会把无关的两队连起来。
    private static void append(ServerPlayer player, List<Mark> marks, Map<UUID, Integer> last, Step step,
                               Collection<UUID> units, Phase phase) {
        if (step.point == null || marks.size() >= RoutePreview.MAX_MARKS) return;
        Set<Integer> from = new LinkedHashSet<>();
        for (UUID id : units) {
            Integer previous = last.put(id, marks.size());
            if (previous != null) from.add(previous);
        }
        int leader = 0;
        if (from.isEmpty()) {
            for (UUID id : units) {
                var unit = resolve(player, id);
                if (unit != null) { leader = unit.getId(); break; }
            }
        }
        Kind icon = step.transfer != null ? step.transfer : step.fast ? Kind.SPRINT : step.kind;
        marks.add(new Mark(step.point, step.number, icon, phase, leader,
                from.stream().mapToInt(Integer::intValue).toArray()));
    }

    private void sync(ServerPlayer player) {
        if (!dirty) return;
        dirty = false;
        List<Mark> marks = new ArrayList<>();
        Map<UUID, Integer> last = new HashMap<>();
        for (Step step : draft) append(player, marks, last, step, step.units, Phase.DRAFT);
        last.clear();
        Map<Step, List<UUID>> active = new LinkedHashMap<>();
        waiting.forEach((id, run) -> active.computeIfAbsent(run.step, key -> new ArrayList<>()).add(id));
        active.forEach((step, ids) -> append(player, marks, last, step, ids, Phase.ACTIVE));
        for (Step step : remaining) append(player, marks, last, step, step.units, Phase.QUEUED);
        new RoutePreview(recording, draft.size(), marks).send(player);
    }

    private static BaseCombatEntity resolve(ServerPlayer player, UUID id) {
        return player.serverLevel().getEntity(id) instanceof BaseCombatEntity unit && allowed(player, unit) ? unit : null;
    }

    private boolean nextIsMove(UUID id) {
        for (Step next : remaining) {
            if (next.units.contains(id)) return next.kind == Kind.MOVE && next.point != null;
        }
        return false;
    }

    private static void dispatchStep(ServerPlayer player, Step step, List<BaseCombatEntity> units) {
        List<BaseCombatEntity> ground = new ArrayList<>(units);
        List<BaseCombatEntity> drivers = new ArrayList<>();
        if (step.follow != null) {
            var target = player.serverLevel().getEntity(step.follow);
            if (target == null || !target.isAlive()) return;
            ground.removeIf(unit -> {
                Runnable resume = () -> resumeAfterLadder(player, step, unit, step.action);
                return target instanceof com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity
                        ? TrenchWork.departForVehicle(player, unit, target.blockPosition(), resume)
                        : TrenchWork.depart(player, unit, target.blockPosition(), resume);
            });
            if (!ground.isEmpty()) dispatchGround(player, step, ground);
            return;
        }
        if (step.kind == Kind.MOVE && step.point != null) {
            for (var unit : units) {
                var vehicle = GroundVehicleOperator.vehicleOf(unit);
                boolean flightLeg = step.number > 0 && step.facing == null;
                if (vehicle == null || !flightLeg && PilotAircraftControl.isAircraft(vehicle)) continue;
                drivers.add(unit);
                // 车身只领一个目的地，乘客不参与编队寻路。
                ground.remove(unit);
                ground.removeAll(vehicle.getPassengers());
            }
        }
        var level = player.serverLevel();
        if (!drivers.isEmpty() && (!level.isInWorldBounds(step.point) || !level.getWorldBorder().isWithinBounds(step.point))) return;
        drivers.removeIf(driver -> !ManualOrderAdmission.canMove(driver, CombatSurfaceTarget.ground(step.point)));
        if (!step.queue && !drivers.isEmpty()) {
            drivers.retainAll(MarchFormationManager.beforeExternalCommandExact(player, drivers));
            PathingTaskManagerRegistry.getInstance().clearTasksForEntities(drivers);
        }
        var vehicles = drivers.stream().filter(VehicleFormation::groundDriver).toList();
        if (!vehicles.isEmpty()) ground.removeIf(unit -> RearEscort.paired(unit, vehicles));
        var infantry = step.point == null ? List.<BaseCombatEntity>of() : ground.stream().filter(VehicleFormation::foot)
                .filter(u -> ManualOrderAdmission.canMove(u, CombatSurfaceTarget.ground(step.point))).toList();
        Float yaw = step.facing;
        float travelYaw = vehicles.isEmpty() ? 0 : VehicleFormation.defaultYaw(vehicles, level, step.point, step.queue);
        if (yaw == null && (vehicles.size() > 1 || !vehicles.isEmpty() && !infantry.isEmpty())) yaw = travelYaw;
        var combined = new ArrayList<>(vehicles);
        combined.addAll(infantry);
        var layout = yaw == null ? null : VehicleFormation.layout(combined, level, step.point, yaw, step.queue);
        var march = layout == null || layout.infantry().values().stream().noneMatch(VehicleFormation.FootSlot::usable)
                ? null : new MixedMarch(travelYaw);
        if (layout != null && layout.slots().size() < vehicles.size()) {
            player.displayClientMessage(Component.translatable("message.commandable_gunners.formation.no_ground",
                    vehicles.size() - layout.slots().size()), true);
        }

        if (step.kind == Kind.MOVE && step.point != null) {
            if (layout != null && !layout.infantry().isEmpty()) {
                // 红色虚影不向车阵中央补发移动；有效站位才生成跟车任务。
                ground.removeAll(layout.infantry().keySet());
                int rejected = 0;
                for (var entry : layout.infantry().entrySet()) {
                    var unit = entry.getKey();
                    var position = entry.getValue();
                    if (!position.usable()) { rejected++; continue; }
                    var foot = new MixedFootGoal(unit, position, march, yaw);
                    var target = BlockPos.containing(position.position());
                    Runnable issue = () -> {
                        if (!step.queue) {
                            var single = new ArrayList<>(List.of(unit));
                            if (!MarchFormationManager.beforeExternalCommandExact(player, single).contains(unit)) return;
                            PathingTaskManagerRegistry.getInstance().clearTasksForEntities(single);
                        }
                        MarchPace.order(List.of(unit), step.point, step.queue, false);
                        foot.issue(player, step.queue);
                    };
                    if (!TrenchWork.depart(player, unit, target, () -> resumeAfterLadder(player, step, unit, issue))) issue.run();
                }
                if (rejected > 0) player.displayClientMessage(Component.translatable(
                        "message.commandable_gunners.formation.foot_blocked", rejected), true);
            }
            moveFootGroup(player, step, ground, step.point, step.hit, step.action);
        } else if (!ground.isEmpty()) dispatchGround(player, step, ground);

        if (layout != null) drivers.removeIf(unit -> VehicleFormation.groundDriver(unit) && !layout.slots().containsKey(unit));
        if (drivers.isEmpty()) return;
        var assigned = new HashSet<UUID>();
        if (layout != null) for (var unit : drivers) {
            var vehicle = GroundVehicleOperator.vehicleOf(unit);
            if (vehicle != null && layout.slots().containsKey(unit)) assigned.add(vehicle.getUUID());
        }
        var parkingGroup = Set.copyOf(assigned);
        for (var unit : drivers) {
            var vehicle = GroundVehicleOperator.vehicleOf(unit);
            if (!allowed(player, unit) || vehicle == null) continue;
            PassengerStop stop = step.transfer == null ? null : new PassengerStop(player, vehicle, step.transfer);
            if (unit instanceof VehicleDriver pilot && PilotAircraftControl.isAircraft(vehicle)) {
                if (step.facing == null) new FlightWaypoint(pilot, step.point, step.number,
                        plans.get(player).nextIsMove(pilot.getUUID()), stop).issue(player, pilot);
            } else {
                var slot = layout == null ? VehicleFormation.Slot.at(step.point) : layout.slots().get(unit);
                if (slot != null) new GroundWaypoint(unit, vehicle, slot,
                        stop, yaw, layout != null, march, parkingGroup).issue(player, step.queue);
            }
        }
    }

    private static void moveFootGroup(ServerPlayer player, Step step, List<BaseCombatEntity> group, BlockPos point,
                                      BlockHitResult hit, Runnable action) {
        group.removeIf(unit -> TrenchWork.move(player, unit, point, hit, () -> resumeAfterLadder(player, step, unit, action)));
        if (!group.isEmpty()) dispatchGround(player, group, action);
    }

    private static void dispatchGround(ServerPlayer player, Step step, List<BaseCombatEntity> ground) {
        dispatchGround(player, ground, step.action);
    }

    private static void dispatchGround(ServerPlayer player, List<BaseCombatEntity> ground, Runnable action) {
        var selections = SelectionSystem.getSelections();
        var previous = selections.put(player, new SelectionSystem.Selection(ground));
        boolean wasForwarding = forwardingMove;
        try {
            forwardingMove = true;
            action.run();
        } finally {
            forwardingMove = wasForwarding;
            if (previous == null) selections.remove(player);
            else selections.put(player, previous);
        }
    }

    private static void resumeAfterLadder(ServerPlayer player, Step step, BaseCombatEntity unit, Runnable action) {
        if (player.isRemoved() || !player.isAlive() || !allowed(player, unit)) return;
        var plan = plans.get(player);
        var run = plan == null ? null : plan.waiting.get(unit.getUUID());
        if (step.number > 0 && (run == null || run.step != step)) return;
        List<BaseCombatEntity> single = List.of(unit);
        var before = ManualSurfaceMovement.existingCommands(single);
        var previous = dispatch;
        try {
            if (step.number > 0) dispatch = step;
            dispatchGround(player, single, action);
        } finally {
            dispatch = previous;
        }
        if (run != null && run.step == step) {
            var goals = ManualSurfaceMovement.existingCommands(single);
            goals.stream().filter(g -> !before.contains(g)).forEach(run.goals::add);
        }
    }

    private void advance(ServerPlayer player) {
        Set<UUID> interrupted = new HashSet<>();
        dirty |= waiting.entrySet().removeIf(entry -> {
            var unit = resolve(player, entry.getKey());
            Running run = entry.getValue();
            if (run.stop != null && !run.stop.matches(GroundVehicleOperator.vehicleOf(unit))) {
                interrupted.add(entry.getKey());
                if (unit != null && unit.getCurrentCommandedGoal() != null
                        && run.goals.contains(unit.getCurrentCommandedGoal().goal)) unit.clearCommandedGoals();
                return true;
            }
            if (unit == null) return true;
            if (TrenchWork.trenchMovement(unit)) return false;
            var current = unit.getCurrentCommandedGoal();
            if (current != null && entry.getValue().goals.contains(current.goal)) {
                // 跟随是常驻目标；后面还有命令时，以到达跟随对象身边作为本段终点。
                if (current.goal instanceof FollowEntityGoal follow) {
                    var target = follow.getCommandMarkerEntity();
                    return target != null && (unit.getVehicle() == target || unit.distanceToSqr(target) <= 9);
                }
                return false;
            }
            for (var queued : unit.getGoalQueue()) if (run.goals.contains(queued.goal)) return false;
            // 被别的命令打断不等于装卸完毕，不能继续发后面的路点。
            if (run.stop != null && !run.stop.complete()) interrupted.add(entry.getKey());
            return true;
        });
        if (!interrupted.isEmpty()) {
            cancel(interrupted);
            interrupted.clear();
        }
        Set<UUID> blocked = new HashSet<>(waiting.keySet());
        for (var it = remaining.iterator(); it.hasNext();) {
            Step step = it.next();
            boolean busy = !Collections.disjoint(blocked, step.units);
            blocked.addAll(step.units);
            if (busy) continue;
            it.remove();
            dirty = true;
            List<BaseCombatEntity> units = new ArrayList<>();
            for (UUID id : step.units) {
                var unit = resolve(player, id);
                if (unit != null) units.add(unit);
            }
            if (units.isEmpty()) continue;
            var before = ManualSurfaceMovement.existingCommands(units);
            dispatch = step;
            try {
                dispatchStep(player, step, units);
            } catch (RuntimeException error) {
                LogUtils.getLogger().warn("Could not dispatch recorded unit order", error);
                message(player, "failed", 0);
            } finally {
                dispatch = null;
            }
            for (var unit : units) {
                Set<Goal> started = new HashSet<>(ManualSurfaceMovement.existingCommands(List.of(unit)));
                started.removeAll(before);
                PassengerStop stop = null;
                for (var goal : started) {
                    if (goal instanceof GroundWaypoint leg) stop = leg.stop;
                    if (goal instanceof FlightWaypoint leg) stop = leg.stop;
                }
                if (step.transfer != null && GroundVehicleOperator.vehicleOf(unit) != null && stop == null) {
                    interrupted.add(unit.getUUID());
                } else if (!started.isEmpty() || TrenchWork.trenchMovement(unit)) waiting.put(unit.getUUID(), new Running(step, started, stop));
            }
        }
        if (!interrupted.isEmpty()) {
            cancel(interrupted);
            message(player, "failed", 0);
        }
        // 最后一段也要显示到实际完成；无地点的常驻命令不需要一直追踪。
        if (remaining.isEmpty()) waiting.entrySet().removeIf(e -> e.getValue().step.point == null
                && !TrenchWork.trenchMovement(resolve(player, e.getKey())));
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        RtsOrders plan = plans.get(player);
        if (plan == null) return;
        if (!player.isAlive() || player.isSpectator()) {
            plans.remove(player);
            new RoutePreview(false, 0, List.of()).send(player);
            return;
        }
        if (plan.recording && !FreecamStateManager.isPlayerInFreecam(player)) {
            plan.draft.clear();
            plan.recording = false;
            plan.dirty = true;
            message(player, "cancel", 0);
        }
        if (!plan.remaining.isEmpty() || !plan.waiting.isEmpty()) plan.advance(player);
        plan.sync(player);
        if (!plan.recording && plan.remaining.isEmpty() && plan.waiting.isEmpty()) plans.remove(player);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { plans.remove(e.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { plans.remove(e.getEntity()); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { plans.clear(); }
}

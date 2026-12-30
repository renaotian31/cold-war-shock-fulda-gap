package cn.blockforge.generated.commandablegunners;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.slf4j.Logger;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.goals.FormMoveGoal;
import ydmsama.hundred_years_war.main.entity.goals.MarchFormationGoal;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFormationManager;
import ydmsama.hundred_years_war.main.entity.utils.PathingTaskManagerRegistry;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import ydmsama.hundred_years_war.main.utils.FreecamStateManager;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

import java.util.*;
import java.util.function.Predicate;

/** A cover order owns only foot movement, the reserved position, and the automatic stance. */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class CoverOrders {
    // 百年战争普通移动和行军编队的任务等级是 1，数字越小越先执行。
    private static final int MOVE_PRIORITY = 1;
    static final int COVER_PRIORITY = MOVE_PRIORITY - 1;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROTOCOL = "8";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GeneratedMod.MOD_ID, "cover_order"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static final Map<ServerLevel, Set<CommandableGunner>> ACTIVE = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_ORDER = new WeakHashMap<>();

    private CoverOrders() {}

    private record Wall(BlockPos seed, boolean alongX, int side) {
        static Wall of(CoverLayout.Line line) { return new Wall(line.seed(), line.alongX(), line.side()); }
    }

    private record Wanted(UUID unit, Vec3 at, int row, byte stance, float yaw, Wall wall) {
        void write(FriendlyByteBuf b) {
            b.writeUUID(unit).writeDouble(at.x).writeDouble(at.y).writeDouble(at.z);
            b.writeByte(row).writeByte(stance).writeFloat(yaw);
            b.writeBlockPos(wall.seed).writeBoolean(wall.alongX).writeBoolean(wall.side > 0);
        }
        static Wanted read(FriendlyByteBuf b) {
            return new Wanted(b.readUUID(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                    b.readUnsignedByte(), b.readByte(), b.readFloat(),
                    new Wall(b.readBlockPos(), b.readBoolean(), b.readBoolean() ? 1 : -1));
        }
    }

    private record Order(CoverLayout.Aim aim, boolean alongX, int side, List<UUID> units, List<Wanted> slots) {
        private void write(FriendlyByteBuf b) {
            b.writeBlockPos(aim.block()).writeEnum(aim.face()).writeBoolean(aim.east()).writeBoolean(aim.south());
            b.writeBoolean(aim.vehicle() != null);
            if (aim.vehicle() != null) b.writeUUID(aim.vehicle());
            b.writeBoolean(alongX).writeBoolean(side > 0);
            b.writeVarInt(units.size());
            units.forEach(b::writeUUID);
            b.writeVarInt(slots.size());
            slots.forEach(s -> s.write(b));
        }
        private static Order read(FriendlyByteBuf b) {
            var aim = new CoverLayout.Aim(b.readBlockPos(), b.readEnum(Direction.class), b.readBoolean(), b.readBoolean(),
                    b.readBoolean() ? b.readUUID() : null);
            boolean alongX = b.readBoolean();
            int side = b.readBoolean() ? 1 : -1;
            int n = b.readVarInt();
            if (n < 1 || n > CoverLayout.MAX_UNITS) throw new IllegalArgumentException("Invalid cover selection size");
            List<UUID> ids = new ArrayList<>(n);
            for (int i = 0; i < n; i++) ids.add(b.readUUID());
            int count = b.readVarInt();
            if (count < 1 || count > n) throw new IllegalArgumentException("Invalid cover slot count");
            List<Wanted> slots = new ArrayList<>(count);
            for (int i = 0; i < count; i++) slots.add(Wanted.read(b));
            return new Order(aim, alongX, side, List.copyOf(ids), List.copyOf(slots));
        }
    }

    static void register() {
        CHANNEL.messageBuilder(Order.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Order::write).decoder(Order::read)
                .consumerMainThread((packet, context) -> accept(context.get().getSender(), packet)).add();
    }

    public static void send(CoverLayout.Aim aim, List<CommandableGunner> units, CoverLayout.Plan preview) {
        var line = preview.line();
        var slots = preview.slots().stream().filter(CoverLayout.Placement::valid)
                .map(p -> new Wanted(p.unit().getUUID(), p.slot().at(), p.slot().row(), p.slot().stance(), p.slot().yaw(),
                        Wall.of(p.line()))).toList();
        LOGGER.info("[掩体站位] 右键提交 {} 个预览站位，掩体 {}", slots.size(), aim.block());
        CHANNEL.sendToServer(new Order(aim, line.alongX(), line.side(), units.stream().map(Entity::getUUID).toList(), slots));
    }

    public static boolean infantry(CommandableGunner u) { return infantry(u, null); }

    static boolean infantry(CommandableGunner u, Entity following) {
        return u.isAlive() && !u.isPassenger() && !u.isNoAi() && !u.isArmyRecallFrozen() && !u.isInWater()
                && u.canUseIndependentNavigation() && !u.isTrenchDigging()
                && (u.getFollowVehicleTarget() == null || u.getFollowVehicleTarget() == following)
                && (!(u instanceof EngineerUnit engineer) || !engineer.isBuilding())
                && (u.level().isClientSide || !cn.blockforge.generated.entity_walls.GarrisonManager.isParked(u));
    }

    private static void accept(ServerPlayer player, Order order) {
        if (player == null) return;
        var level = player.serverLevel();
        long now = level.getGameTime();
        if (now < LAST_ORDER.getOrDefault(player, Long.MIN_VALUE)) {
            player.displayClientMessage(Component.literal("掩体指令过快，请稍后再试"), true);
            return;
        }
        LAST_ORDER.put(player, now + 3);
        if (!player.isAlive() || player.isSpectator() || !FreecamStateManager.isPlayerInFreecam(player)
                || RtsOrders.coverRecording(player) || player.containerMenu != player.inventoryMenu) {
            player.displayClientMessage(Component.literal("请在战术视角下退出路线录制和菜单，再下达掩体指令"), true);
            return;
        }
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        var wire = new HashSet<>(order.units);
        if (wire.size() != order.units.size()) return;
        var units = new ArrayList<CommandableGunner>();
        for (var entity : selection.getEntities()) {
            if (entity instanceof CommandableGunner u && wire.remove(u.getUUID()) && infantry(u) && RtsOrders.allowed(player, u)
                    && !DefenseWork.controls(u) && !TrenchWork.assigned(u) && !RtsOrders.assignedForPickup(u)) units.add(u);
        }
        var cfg = CoverConfig.get();
        var vehicleLine = order.aim.vehicle() == null ? null : VehicleCover.line(level, order.aim, cfg);
        if (order.aim.vehicle() != null && (vehicleLine == null
                || ServerRelationHelper.isEnemyRelation(player, vehicleLine.vehicleFace().vehicle())
                || vehicleLine.vehicleFace().vehicle().getPassengers().stream().anyMatch(p -> ServerRelationHelper.isEnemyRelation(player, p)))) {
            player.displayClientMessage(Component.literal("掩体指令未执行：载具已移动或不可用，请重新选择"), true);
            return;
        }
        var anchor = vehicleLine == null ? Vec3.atCenterOf(order.aim.block()) : vehicleLine.center();
        double radius = cfg.range() + Math.max(cfg.length(), CoverSpacing.RADIUS) + 4;
        if (units.stream().noneMatch(u -> anchor.distanceToSqr(u.position()) <= radius * radius)) {
            player.displayClientMessage(Component.literal(units.isEmpty() ? "掩体指令未执行：请重新选择可指挥的步兵"
                    : "掩体指令未执行：距离过远"), true);
            return;
        }
        var line = vehicleLine != null ? vehicleLine : CoverLayout.findLine(level, order.aim, cfg);
        if (line == null || line.alongX() != order.alongX || line.side() != order.side) {
            player.displayClientMessage(Component.literal("掩体指令未执行：这段掩体已失效，请重新选择"), true);
            return;
        }
        var plan = verifyPreview(level, line, order.slots, units, order.units.size(), cfg);
        if (plan.slots().isEmpty()) {
            player.displayClientMessage(Component.literal("掩体指令未执行：蓝标被占用或已不可达，请重新选择"), true);
            return;
        }
        var accepted = plan.slots().stream().map(CoverLayout.Placement::unit).toList();
        RtsOrders.replaceWithTrench(player, accepted);
        MarchFormationManager.beforeExternalCommandExact(player, new ArrayList<>(accepted));
        PathingTaskManagerRegistry.getInstance().clearTasksForEntities(new ArrayList<>(accepted));
        boolean rearTeam = line.vehicleFace() != null && line.vehicleFace().side() == Direction.NORTH
                && plan.slots().stream().anyMatch(p -> p.slot().leaning());
        var group = new Group(player.getUUID(), now, Set.copyOf(order.units), line, rearTeam);
        // 先为全队建立独立的蓝标任务，再处理已经站在终点附近的人，不能按名单顺序互相挡住。
        units.forEach(CoverOrders::cancel);
        var assigned = new ArrayList<CommandableGunner>();
        for (var p : plan.slots()) {
            var unit = p.unit();
            TrenchWork.resetCommands(unit);
            if (!travelStance(unit, p.route())) continue;
            unit.coverStandPending = false;
            var assignment = new Assignment(group, p.line(), p.slot(), p.route(), now + 600,
                    now + Math.floorMod(unit.getId(), cfg.interval()));
            unit.coverOrder = assignment;
            unit.setCoverDestination(p.slot());
            ACTIVE.computeIfAbsent(level, k -> new LinkedHashSet<>()).add(unit);
            assigned.add(unit);
        }
        int prone = 0;
        for (var unit : assigned) {
            if (unit.coverOrder.slot.proneStandby()) prone++;
            tryArrive(unit, unit.coverOrder, cfg);
        }
        int count = assigned.size();
        String result = count == 0 ? "掩体指令未执行：士兵头顶没有站立空间"
                : "掩体指令：" + count + "/" + order.units.size() + " 名士兵前往虚影站位"
                + (prone > 0 ? "，其中 " + prone + " 名卧倒待命" : "")
                + (count < order.units.size() ? "，其余士兵无可用站位" : "");
        player.displayClientMessage(Component.literal(result).withStyle(count == 0 ? ChatFormatting.RED : ChatFormatting.AQUA), true);
        LOGGER.info("[掩体站位] 已安排 {}/{} 名士兵，未安排者原地无法站起 {} 名", count, order.slots.size(),
                plan.slots().size() - count);
    }

    private static CoverLayout.Plan verifyPreview(ServerLevel level, CoverLayout.Line line, List<Wanted> requests,
                                                  List<CommandableGunner> units, int previewSize, CoverConfig.Settings cfg) {
        var selected = new HashMap<UUID, CommandableGunner>();
        units.forEach(u -> selected.put(u.getUUID(), u));
        var squad = new HashSet<Entity>(units);
        var reserved = reservations(level, new HashSet<>(units));
        var verified = new ArrayList<CoverLayout.Placement>();
        var occupied = new ArrayList<AABB>();
        // 只认可与悬停时相同规则生成的墙面；如果围墙已打开，不再接受原来的转角站位。
        boolean vehicle = line.vehicleFace() != null;
        var area = vehicle ? null : CoverLayout.area(level, line);
        var walls = new HashMap<Wall, CoverLayout.Line>();
        walls.put(Wall.of(line), line);
        if (!vehicle && requests.stream().anyMatch(w -> !walls.containsKey(w.wall))) {
            for (var other : CoverLayout.nearbyLines(level, line, area, cfg)) walls.put(Wall.of(other), other);
        }
        boolean back = false;
        int notSelected = 0, terrain = 0, blocked = 0, noRoute = 0;
        for (var wanted : requests) {
            var unit = selected.remove(wanted.unit);
            if (unit == null) { notSelected++; continue; }
            var wall = vehicle && wanted.wall.alongX == line.alongX() && wanted.wall.side == line.side()
                    ? line : walls.get(wanted.wall);
            // 普通待命仍须跟随一个有效掩体位。原红标的卧倒点可以单独成队，但只能在主墙两端。
            boolean fallback = wanted.row == 2 && wanted.stance == UnitStance.CRAWL;
            if (wall == null || wanted.row == 2 && (wall != line || !fallback && verified.isEmpty())) {
                terrain++; continue;
            }
            // 若主站位在点击后失效，第一名卧倒者仍沿用预览朝向；只允许主墙法线的两个方向。
            boolean facingBack = verified.isEmpty() && fallback
                    ? Math.abs(Mth.wrapDegrees(wanted.yaw - line.facing(true))) <= .01F : back;
            var match = vehicle ? (wanted.row == 0 ? VehicleCover.requested(level, line, cfg, wanted.at, wanted.stance, wanted.yaw) : null)
                    : CoverLayout.requestedSlot(level, wall, cfg, previewSize, wanted.row, wanted.at, wanted.stance, facingBack);
            if (match == null || match.stance() != wanted.stance || !Float.isFinite(wanted.yaw) || Math.abs(wanted.yaw) > 180
                    || !vehicle && (!CoverLayout.allowed(area, wall, match)
                    || !verified.isEmpty() && !match.standby() && match.backsToWall() != back
                    || Math.abs(Mth.wrapDegrees(wanted.yaw - match.yaw())) > .01F)) {
                terrain++; continue;
            }
            // 墙体、坐标与姿态核验通过后，沿用客户端实际画出的脚下坐标，而不是重新生成站位。
            var exact = new CoverLayout.Slot(wanted.at, match.along(), wanted.row, true, match.height(), wanted.stance, wanted.yaw);
            var footprint = CoverLayout.footprint(unit, exact);
            if (occupied.stream().anyMatch(footprint::intersects) || !CoverLayout.fits(level, exact, unit, cfg, squad, reserved)
                    || vehicle && CoverLayout.checkMarker(level, line, exact, cfg) != CoverLayout.MarkerState.VALID) {
                blocked++; continue;
            }
            var route = route(level, unit, wall, exact, cfg.range());
            if (route == null) { noRoute++; continue; }
            if (verified.isEmpty()) back = fallback ? facingBack : match.backsToWall();
            verified.add(new CoverLayout.Placement(wall, exact, unit, route));
            occupied.add(footprint);
        }
        if (verified.size() != requests.size()) {
            LOGGER.info("[掩体站位] 核验 {}/{}：名单或状态不符 {}，地形或姿态不符 {}，超距或占位 {}，不可达 {}",
                    verified.size(), requests.size(), notSelected, terrain, blocked, noRoute);
        }
        return new CoverLayout.Plan(line, List.copyOf(verified));
    }

    private static Predicate<AABB> reservations(ServerLevel level, Set<CommandableGunner> exempt) {
        var boxes = new ArrayList<AABB>();
        for (var unit : ACTIVE.getOrDefault(level, Set.of())) {
            if (unit.coverOrder != null && !exempt.contains(unit)) boxes.add(CoverLayout.footprint(unit, unit.coverOrder.slot));
        }
        return box -> boxes.stream().anyMatch(box::intersects);
    }

    private record Group(UUID issuer, long issuedAt, Set<UUID> selection, CoverLayout.Line primary, boolean rearTeam) {}

    static boolean takeOver(ServerPlayer commander, CommandableGunner u, CoverLayout.Line line, CoverLayout.Slot slot) {
        var level = commander.serverLevel();
        var cfg = CoverConfig.get();
        if (!CoverLayout.fits(level, slot, u, cfg, Set.of(u), reservations(level, Set.of(u)))) return false;
        var route = VehicleCover.route(level, u, line, slot, cfg.range());
        if (route == null || !CoverLayout.bodyClear(level, u, u.position())) return false;
        // 先验证原侧的站位和路线，再让这一人脱离原编队，不操作玩家的整个选区。
        var single = new ArrayList<BaseCombatEntity>(List.of(u));
        if (!MarchFormationManager.beforeExternalCommandExact(commander, single).contains(u)) return false;
        RtsOrders.replaceWithTrench(commander, single);
        PathingTaskManagerRegistry.getInstance().clearTasksForEntities(single);
        TrenchWork.resetCommands(u);
        if (!travelStance(u, route)) return false;
        long now = level.getGameTime();
        var group = new Group(commander.getUUID(), now, Set.of(u.getUUID()), line, true);
        var a = new Assignment(group, line, slot, route, now + 140, now + cfg.interval());
        u.coverStandPending = false;
        u.coverOrder = a;
        ACTIVE.computeIfAbsent(level, k -> new LinkedHashSet<>()).add(u);
        RearEscort.attach(u, a);
        return true;
    }

    // 必须在普通移动清队、拆编队之前仲裁。只挡同一指挥官对本次选区和同一段墙的重复点击，
    // 不锁玩家或全队：另点空地、换选区、排队和显式攻击仍是新的命令。
    static boolean overridesMove(ServerPlayer player, List<BaseCombatEntity> units, BlockPos hit, BlockPos target) {
        long now = player.serverLevel().getGameTime();
        for (var entity : units) {
            if (!(entity instanceof CommandableGunner unit)) continue;
            var a = unit.coverOrder;
            if (a == null || !a.group.issuer.equals(player.getUUID())) continue;
            boolean recent = now - a.group.issuedAt <= 6;
            if (!recent && a.ready) continue;
            // 上半砖与窗台不连续，不在测得的矮墙高度内，但点中它下达的仍是同一条指令。
            if (!a.group.primary.seed().equals(hit) && !a.group.primary.contains(hit) && !a.line.contains(hit)
                    && !(recent && BlockPos.containing(a.slot.at()).equals(target))) continue;
            if (units.stream().allMatch(u -> a.group.selection.contains(u.getUUID()))) return true;
        }
        return false;
    }

    // 异步寻路也可能晚于掩体指令才交回普通移动。新的人为改令会先显式解除掩体，此处只处理残留任务。
    static boolean supersedes(CommandableGunner unit, int priority, Goal goal) {
        return active(unit) && priority > COVER_PRIORITY && (goal instanceof MoveToBlockGoal
                || goal instanceof FormMoveGoal || goal instanceof MarchFormationGoal march
                && !march.isAttackMove() && march.getCommandFollowTarget() == null);
    }

    static final class Assignment {
        final Group group;
        final CoverLayout.Line line;
        CoverLayout.Slot slot;
        RearEscort escort;
        CoverLayout.Route route;
        long expires, nextCheck, progressAt;
        int attempts;
        CoverLayout.MarkerState lastCheck = CoverLayout.MarkerState.VALID;
        boolean ready, started, precise;
        Vec3 last;
        BlockPos temporaryHome;

        Assignment(Group group, CoverLayout.Line line, CoverLayout.Slot slot, CoverLayout.Route route, long expires, long nextCheck) {
            this.group = group;
            this.line = line;
            this.slot = slot;
            this.route = route;
            this.expires = expires;
            this.nextCheck = nextCheck;
        }
    }

    static boolean active(CommandableGunner unit) { return unit.coverOrder != null; }

    public static void cancelSelected(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        var selection = SelectionSystem.getSelection(player);
        selection.refreshEntities();
        for (var entity : selection.getEntities()) {
            if (entity instanceof CommandableGunner unit && RtsOrders.allowed(player, unit)) cancel(unit);
        }
    }

    static boolean shareTransit(CommandableGunner self, Entity other) {
        if (!(other instanceof CommandableGunner u)) return false;
        var a = self.coverOrder;
        var b = u.coverOrder;
        return a != null && b != null && a.group == b.group && (!a.ready || !b.ready);
    }

    private static void releaseHold(CommandableGunner u, Assignment a) {
        if (a.escort != null) {
            if (a.slot.leaning() && u.isDeadOrDying()) {
                RearRelief.vacate(a.line.vehicleFace().vehicle(), a.group.issuer, a.slot.along() > 0 ? 1 : -1);
            }
            a.escort.detach();
            a.escort = null;
        }
        if (!a.ready) return;
        u.setCommandHold(false);
        u.clearIdleFacingDirection();
        if (a.temporaryHome != null && a.temporaryHome.equals(u.getHomePosition())) u.setHomePosition(null);
        a.temporaryHome = null;
    }

    static void removeTemporaryHold(CommandableGunner u, CompoundTag tag) {
        var a = u.coverOrder;
        if (a == null || !a.ready) return;
        // Cover assignments are transient; don't restore a bare Hold without its cover after chunk reload.
        tag.remove("CommandHold");
        tag.remove("FormationHold");
        tag.remove("HasIdleFacing");
        tag.remove("IdleFacingYaw");
        if (a.temporaryHome != null && a.temporaryHome.equals(u.getHomePosition())) {
            tag.remove("HomePosX"); tag.remove("HomePosY"); tag.remove("HomePosZ");
        }
    }

    // 补位途中路线被堵死时放开车辆，并允许后面另一人接替。玩家主动改令只走 cancel。
    static void failedTravel(CommandableGunner unit) {
        var a = unit.coverOrder;
        if (a != null && a.escort != null && !a.ready && unit.isAlive()) {
            RearRelief.vacate(a.line.vehicleFace().vehicle(), a.group.issuer, a.slot.along() > 0 ? 1 : -1);
        }
        cancel(unit);
    }

    static void cancel(CommandableGunner unit) {
        if (unit.coverOrder == null) return;
        var a = unit.coverOrder;
        MarchFire.cancelPositionAttacks(unit);
        unit.coverOrder = null;
        var set = ACTIVE.get(unit.level());
        if (set != null) {
            set.remove(unit);
            if (set.isEmpty()) ACTIVE.remove(unit.level());
        }
        releaseHold(unit, a);
        unit.setCoverDestination(null);
        unit.stopActiveMovementIntent();
        unit.coverStandPending = !unit.stance.change(unit, UnitStance.STAND);
    }

    @SubscribeEvent public static void infantryShot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk() || !(event.getEntity() instanceof Projectile shot)) return;
        boolean tacz = shot.getClass().getName().equals("com.tacz.guns.entity.EntityKineticBullet");
        if (!tacz && !(shot instanceof com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity)) return;
        if (!(shot.getOwner() instanceof CommandableGunner unit) || unit instanceof LauncherGunner
                || !unit.usingCoverSight()) return;
        if (!tacz) {
            checkSpread(unit, shot);
        } else if (shot.position().distanceToSqr(unit.getEyePosition()) < 2.25
                && shot.position().distanceToSqr(unit.firingEye()) > 1e-8) {
            // 不同枪包并不一定经过百年战争的可选 shootOnce 钩子。只补处理仍从原眼位
            // 出生的近身新弹，沿用原方法同步弹道起点和散布；不重置已飞行的子弹。
            TaczIntegration.adjustNpcBulletSpawn(shot, unit, unit.getMainHandItem());
        }
    }

    // 两套枪械都在计算散布之后检查实际出射方向。只收窄会撞上本段掩体的散布，
    // 不把起点挪到墙外，不改变弹速、伤害或后续的方块碰撞。
    public static void checkSpread(CommandableGunner unit, Entity shot) {
        var order = unit.coverOrder;
        if (order == null || !order.ready || order.line.vehicleFace() != null || order.slot.prone() || !unit.usingCoverSight()) return;
        Vec3 from = shot.position(), velocity = shot.getDeltaMovement();
        if (from.distanceToSqr(unit.firingEye()) > .01 || velocity.lengthSqr() < 1e-6) return;
        var line = order.line;
        double depth = (line.across(from) - line.mid()) * line.side() + .55;
        Vec3 direction = velocity.normalize();
        double forward = -line.across(direction) * line.side();
        if (forward < .25 || depth <= 0 || CoverLayout.clear(unit.level(), unit, from, from.add(direction.scale(depth / forward)))) return;
        var target = SquadCombat.currentTarget(unit);
        if (target == null) return;
        Vec3 aim = unit.firingAim(target), straight = aim.subtract(from).normalize();
        if (straight.dot(direction) < .97 || !CoverLayout.clear(unit.level(), unit, from, aim)
                || SquadCombat.protectedLivingInLine(unit, from, aim)) return;
        for (double keep = .5; keep >= .25; keep *= .5) {
            Vec3 reduced = straight.lerp(direction, keep).normalize();
            double across = -line.across(reduced) * line.side();
            if (across > 0 && CoverLayout.clear(unit.level(), unit, from, from.add(reduced.scale(depth / across)))) {
                shot.setDeltaMovement(reduced.scale(velocity.length()));
                return;
            }
        }
        shot.setDeltaMovement(straight.scale(velocity.length()));
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e) {
        if (e.getLevel().isClientSide) return;
        if (e.getEntity() instanceof CommandableGunner u) cancel(u);
        else if (e.getEntity() instanceof com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity vehicle)
            RearEscort.disband(vehicle);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload e) {
        if (e.getLevel() instanceof ServerLevel level) {
            var set = ACTIVE.remove(level);
            if (set != null) List.copyOf(set).forEach(CoverOrders::cancel);
        }
    }

    private static CoverLayout.Route route(ServerLevel level, CommandableGunner unit, CoverLayout.Line line,
                                           CoverLayout.Slot slot, double range) {
        return line.vehicleFace() == null ? CoverLayout.route(level, unit, slot, range)
                : VehicleCover.route(level, unit, line, slot, range);
    }

    private static boolean travelStance(CommandableGunner unit, CoverLayout.Route route) {
        return unit.stance.change(unit, route.crawl() ? UnitStance.CRAWL : UnitStance.STAND);
    }

    private static boolean roomAtMarker(CommandableGunner u, CoverLayout.Slot slot) {
        // 站位的占地范围已逐个核验，错身经过的同组士兵有自己的终点，不能互相等死。
        Predicate<Entity> passing = other -> other instanceof CommandableGunner mate
                && shareTransit(u, mate) && !mate.coverOrder.ready;
        if (!VehicleClearance.clear(u.level(), CoverLayout.footprint(u, slot))) return false;
        if (!slot.proneStandby()) return CoverLayout.roomAt(u.level(), u, slot.at(), passing);
        return u.level().getEntities(u, CoverLayout.footprint(u, slot), other -> other.isAlive() && !passing.test(other)
                && (other.isPickable() || other.canBeCollidedWith())).isEmpty();
    }

    private static boolean settle(CommandableGunner u, CoverLayout.Slot slot) {
        var at = slot.at();
        if (!u.onGround() || !CoverLayout.near(u, at) || !roomAtMarker(u, slot)
                || !CoverLayout.straight(u.level(), u, u.position(), at, .3, slot.proneStandby() && UnitStance.of(u) == UnitStance.CRAWL)) return false;
        u.stopActiveMovementIntent();
        // Finish only the last few centimetres; feet match the marker rather than the navigation node.
        u.setPos(at.x, at.y, at.z);
        u.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    private static boolean tryArrive(CommandableGunner u, Assignment a, CoverConfig.Settings cfg) {
        if (!u.onGround() || !CoverLayout.near(u, a.slot.at())) return false;
        var slot = a.slot;
        if (CoverLayout.checkMarker(u.level(), a.line, slot, cfg) != CoverLayout.MarkerState.VALID) return false;
        a.lastCheck = CoverLayout.MarkerState.VALID;
        if (!settle(u, slot) || !u.stance.change(u, slot.stance())) return false;
        a.ready = true;
        a.route = null;
        a.attempts = 0;
        var target = u.getHywTarget();
        boolean hadHome = u.getHomePosition() != null;
        u.setCommandHold(true);
        a.temporaryHome = hadHome ? null : u.getHomePosition();
        if (target != null && target.isAlive()) u.setHywTarget(target);
        u.setIdleFacingDirection(slot.yaw());
        u.setImmediateVisualRotation(slot.yaw(), slot.yaw(), 0);
        if (a.group.rearTeam) RearEscort.attach(u, a);
        return true;
    }

    static void tick(CommandableGunner u) {
        var a = u.coverOrder;
        if (!(u.level() instanceof ServerLevel level)) return;
        if (a == null) {
            if (u.coverStandPending && (u.tickCount + u.getId()) % 10 == 0 && u.isAlive()) {
                u.coverStandPending = !u.stance.change(u, UnitStance.STAND);
            }
            return;
        }
        if (!infantry(u) || TrenchWork.assigned(u) || RtsOrders.assignedForPickup(u)
                || a.escort != null && !a.escort.valid()) {
            cancel(u); return;
        }
        var current = u.getCurrentCommandedGoal();
        if (current != null && !MarchFire.positionAttack(current.goal)) {
            if (!supersedes(u, current.priority, current.goal)) { cancel(u); return; }
            // 编队恢复也可以直接重建整个队列，绕过 addCustomGoal。只移除低优先级的旧路点。
            u.removeCustomGoal(current.goal);
            u.getGoalQueue().removeIf(entry -> supersedes(u, entry.priority, entry.goal));
            u.executeNextGoal();
            if (u.coverOrder != a) return;
            current = u.getCurrentCommandedGoal();
            if (current != null && !MarchFire.positionAttack(current.goal)) { cancel(u); return; }
        }
        long now = level.getGameTime();
        var cfg = CoverConfig.get();
        // 移动后也验收一次，跨入容差的当刻就收住惯性，不能等下一次 AI 选任务才纠偏。
        if (!a.ready && tryArrive(u, a, cfg)) return;
        if (a.ready && u.onGround()) {
            if (a.escort == null && CoverLayout.near(u, a.slot.at()) && u.position().distanceToSqr(a.slot.at()) > .005 * .005) {
                settle(u, a.slot);
            }
            // 射孔、探头和卧射的身体朝向锁在蓝标上，跟踪目标只改变瞄准方向。
            var target = u.getHywTarget();
            if (a.slot.fixedSight() && target != null && target.isAlive()) {
                Vec3 aim = u.firingAim(target).subtract(u.firingEye());
                float yaw = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
                float pitch = (float)-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance()));
                u.setImmediateVisualRotation(a.slot.yaw(), yaw, pitch);
            } else if ((target == null || !target.isAlive()) && !(u instanceof LauncherGunner launcher && launcher.launcherRaised())) {
                u.setIdleFacingDirection(a.slot.yaw());
                if (Math.abs(Mth.wrapDegrees(u.getYRot() - a.slot.yaw())) > .5F
                        || Math.abs(Mth.wrapDegrees(u.yBodyRot - a.slot.yaw())) > .5F
                        || Math.abs(Mth.wrapDegrees(u.getYHeadRot() - a.slot.yaw())) > .5F) {
                    u.setImmediateVisualRotation(a.slot.yaw(), a.slot.yaw(), 0);
                }
            }
        }
        if (now < a.nextCheck) return;
        a.nextCheck = now + cfg.interval();
        var commander = level.getServer().getPlayerList().getPlayer(a.group.issuer);
        if (commander == null || !RtsOrders.allowed(commander, u)) { cancel(u); return; }
        if (a.escort != null && a.ready) {
            // 车尾站位已由实车逐步更新，不能再拿停车时的坐标和静止速度做验收。
            var vehicle = a.line.vehicleFace().vehicle();
            if (ServerRelationHelper.isEnemyRelation(commander, vehicle)
                    || vehicle.getPassengers().stream().anyMatch(p -> ServerRelationHelper.isEnemyRelation(commander, p))) {
                cancel(u);
            } else {
                u.stance.change(u, a.slot.stance());
                u.setIdleFacingDirection(a.slot.yaw());
            }
            return;
        }
        if (!a.ready && now > a.expires) {
            LOGGER.info("[掩体站位] 士兵 {} 未能按时到达 {}", u.getId(), a.slot.at());
            if (a.escort == null) commander.displayClientMessage(net.minecraft.network.chat.Component.literal("士兵未能到达原蓝标，请重新选择掩体"), true);
            failedTravel(u);
            return;
        }
        var slot = a.slot;
        var previous = a.lastCheck;
        a.lastCheck = CoverLayout.checkMarker(level, a.line, slot, cfg);
        if (a.lastCheck == CoverLayout.MarkerState.VALID
                && !VehicleClearance.clear(level, CoverLayout.footprint(u, slot)))
            a.lastCheck = CoverLayout.MarkerState.VEHICLE_BLOCKED;
        if (a.lastCheck != CoverLayout.MarkerState.VALID) {
            // 到达时的每帧检查不累计失败。只有两次定时复查都确认同一种失效才撤销该士兵的站位。
            if (a.lastCheck == CoverLayout.MarkerState.UNLOADED || a.lastCheck != previous) return;
            LOGGER.info("[掩体站位] 士兵 {} 原站位 {} 连续复查失败：{}", u.getId(), slot.at(), a.lastCheck);
            if (a.escort == null) commander.displayClientMessage(Component.translatable("cover.commandable_gunners."
                    + a.lastCheck.name().toLowerCase(Locale.ROOT)), true);
            failedTravel(u);
            return;
        }
        if (a.ready) {
            if (u.position().distanceToSqr(slot.at()) > .04 * .04 && !settle(u, slot)) {
                retrySameSlot(level, u, a, now, cfg);
                return;
            }
            a.attempts = 0;
            u.stance.change(u, slot.stance());
            u.setIdleFacingDirection(slot.yaw());
        } else if (a.started && now - a.progressAt > 45) {
            retrySameSlot(level, u, a, now, cfg);
        }
    }

    private static void resetTravel(CommandableGunner u, Assignment a, CoverLayout.Route route, long now) {
        u.stopActiveMovementIntent();
        releaseHold(u, a);
        a.route = route;
        a.ready = a.started = a.precise = false;
        a.expires = now + 600;
    }

    private static void retrySameSlot(ServerLevel level, CommandableGunner u, Assignment a, long now, CoverConfig.Settings cfg) {
        if (a.attempts++ >= cfg.retries()) {
            LOGGER.info("[掩体站位] 士兵 {} 多次尝试后仍未到达原站位 {}", u.getId(), a.slot.at());
            var commander = level.getServer().getPlayerList().getPlayer(a.group.issuer);
            if (commander != null && a.escort == null) commander.displayClientMessage(net.minecraft.network.chat.Component.literal("原蓝标被阻挡，士兵未换位，请重新下令"), true);
            failedTravel(u);
            return;
        }
        var route = route(level, u, a.line, a.slot, cfg.range());
        if (route != null && travelStance(u, route)) {
            resetTravel(u, a, route, now);
        } else if (!a.ready) {
            u.stopActiveMovementIntent();
            a.route = null;
            a.started = true;
            a.progressAt = now - 46;
        }
    }

    static void resumeAfterTrench(CommandableGunner unit) {
        var a = unit.coverOrder;
        if (a == null || a.ready || !(unit.level() instanceof ServerLevel level)) return;
        var route = route(level, unit, a.line, a.slot, CoverConfig.get().range());
        if (route != null && travelStance(unit, route)) resetTravel(unit, a, route, level.getGameTime());
        else {
            a.route = null;
            a.precise = false;
            a.started = true;
            a.progressAt = level.getGameTime() - 46;
        }
    }

    static Vec3 preciseTarget(CommandableGunner unit) {
        var a = unit.coverOrder;
        return a != null && a.precise && !a.ready && a.route != null ? a.slot.at() : null;
    }

    static final class CoverGoal extends Goal {
        private final CommandableGunner unit;
        CoverGoal(CommandableGunner unit) { this.unit = unit; setFlags(EnumSet.of(Flag.MOVE)); }
        private boolean traveling() { var a = unit.coverOrder; return a != null && !a.ready && a.route != null; }
        @Override public boolean canUse() { return traveling(); }
        @Override public boolean canContinueToUse() { return traveling(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            if (!traveling()) return;
            var a = unit.coverOrder;
            var at = a.slot.at();
            long now = unit.level().getGameTime();
            var cfg = CoverConfig.get();
            double speed = cfg.speed();
            if (tryArrive(unit, a, cfg)) return;
            if (CoverLayout.near(unit, at) && unit.onGround()
                    && !roomAtMarker(unit, a.slot)) {
                a.precise = false;
                unit.stopActiveMovementIntent();
                if (!a.started) { a.started = true; a.last = unit.position(); a.progressAt = now; }
                return;
            }
            var feet = unit.position();
            if (!a.started) {
                a.started = true;
                a.last = feet; a.progressAt = now;
                if (a.route.path() != null) unit.getNavigation().moveTo(a.route.path(), speed);
            }
            if (feet.distanceToSqr(a.last) > .12 * .12) {
                a.last = feet; a.progressAt = now;
            }
            // 导航走的是格子中心。最后一小段有直路时，提前交给精确的脚下坐标，避免走过头或贴错格。
            boolean finalStep = feet.distanceToSqr(at) < 1.6 * 1.6
                    && CoverLayout.straight(unit.level(), unit, feet, at, 1.6, a.route.crawl())
                    && VehicleClearance.clearStep(unit.level(), unit.getBoundingBox(), at.subtract(feet));
            if (a.precise && !finalStep) {
                // 被推离或路被封住时，禁止继续向墙内直走。下一次检查只重算通往同一蓝标的路线。
                a.precise = false;
                a.route = null;
                a.progressAt = now - 46;
                unit.stopActiveMovementIntent();
                return;
            }
            if (finalStep) {
                if (!a.precise) unit.stopActiveMovementIntent();
                a.precise = true;
                if (!(unit.getMoveControl() instanceof FootMoveControl)) {
                    unit.getMoveControl().setWantedPosition(at.x, at.y, at.z, .85);
                }
            } else if (a.route.path() == null) {
                unit.getMoveControl().setWantedPosition(at.x, at.y, at.z, speed);
            }
        }
    }
}

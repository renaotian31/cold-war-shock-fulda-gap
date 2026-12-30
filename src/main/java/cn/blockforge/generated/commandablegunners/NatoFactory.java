package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.mixin.NatoWarCrewAccess;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.StableEntity;
import cn.blockforge.generated.entity_walls.UnitRallyGoal;
import cn.blockforge.generated.entity_walls.WallEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 坐标相对建筑所在方块的西北底角。厂房朝北，维修台在门的西侧。 */
public final class NatoFactory {
    public static final String EXPANDED = "CGNatoFactoryExpanded";
    private static final double SCALE = 1.55;
    private static final double BAY_X = 0.5 + (4 + 2D / 3) * SCALE;
    private static final int DOOR_Z = -8;
    private static final String VEHICLE_RALLY = "commandable_gunners:factory_vehicle_rally";
    private static final String EXIT = "commandable_gunners:factory_exit";
    // 从中心到门片约五格，预留坐骑的半身长，让门在单位抵达前升完 20 刻。
    private static final double EXIT_SPEED = 0.20;
    // 俯视图红框，包括条纹斜坡和吊臂下的混凝土地面，不含吊车底座。
    static final AABB SERVICE = expandedBox(-5.75, -0.25, -7.16, 0.32, 1.0, -2.32);

    private static final AABB INTERIOR = expandedBox(1.56, 0.10, -4.50, 8.77, 4.04, 5.25);
    private static final AABB THRESHOLD = expandedBox(2.38, 0.10, -5.20, 7.95, 4.04, -4.24);
    private static final AABB APPROACH = THRESHOLD.inflate(4, 2, 5);
    private static final double[] NATO_BAY_SHIFTS = {0, 0.75, -0.75, 1.5, -1.5};
    // 华约仍在南侧交车，先沿原来的东向车道试，再略往厂区外侧挪。
    private static final int[][] WARSAW_BAY_SHIFTS = {{0, 0}, {1, 0}, {-1, 0}, {0, 1},
            {1, 1}, {-1, 1}, {0, 2}, {1, 2}, {-1, 2}};
    // 指挥所沿北侧通道向外找空地，不能退进厂房或帐篷。
    private static final int[] COMMAND_FORWARD_SHIFTS = {0, 2, 4, 6, 8};
    private static final int[] COMMAND_SIDE_SHIFTS = {0, 2, -2, 4, -4};
    private static final double COMMAND_EXIT_CLEARANCE = 6;
    private static final double GROUND_STEP_ALLOWANCE = 1D / 16;
    private static final WeakHashMap<WallEntity, Long> NEXT_DELIVERY_NOTICE = new WeakHashMap<>();

    private static AABB expandedBox(double x, double y, double z, double X, double Y, double Z) {
        return new AABB(.5 + (x - .5) * SCALE, y * SCALE, .5 + (z - .5) * SCALE,
                .5 + (X - .5) * SCALE, Y * SCALE, .5 + (Z - .5) * SCALE);
    }
    public static final int FULL = 20;

    /** 每座厂房单独同步门高。零为关闭，只有生产成功才从零启动。 */
    public interface Shutter {
        int cg$lift();
        void cg$setLift(int lift);
    }

    private NatoFactory() {}

    public static Vec3 spawn(BlockPos origin) {
        return Vec3.atLowerCornerOf(origin).add(BAY_X, 12D / 64, 0.5);
    }

    public static Vec3 spawn(WallEntity factory) {
        BlockPos origin = factory.blockPosition();
        return WarsawBuilding.isWarsaw(factory) ? warsawSpawn(origin) : spawn(origin);
    }

    public static Vec3 warsawSpawn(BlockPos origin) {
        // 图二：北侧木箱在上，红框在南侧地基外，箭头朝东。取红框所在格中心。
        return Vec3.atBottomCenterOf(origin.offset(-5, 0, 11));
    }

    public static BlockPos rally(WallEntity factory) {
        BlockPos origin = factory.blockPosition();
        return WarsawBuilding.isWarsaw(factory) ? origin.offset(15, 0, 11) : rally(origin);
    }

    private static BlockPos rally(BlockPos origin) {
        return origin.offset((int) BAY_X, 0, DOOR_Z).north(8);
    }

    /** 华约在南侧交车区交付，北约在厂内交付；没有可用位置时保留订单。 */
    public static boolean produceVehicle(WallEntity factory, EntityType<?> type) {
        if (!(factory.level() instanceof ServerLevel level) || RtsCapacity.vehicleLocked(factory)) return false;
        BlockPos origin = factory.blockPosition();
        boolean warsaw = WarsawBuilding.isWarsaw(factory);
        Vec3 bay = warsaw ? warsawSpawn(origin) : NatoBuildingCollision.expandedFactory(factory) ? spawn(origin)
                : Vec3.atLowerCornerOf(origin).add(5 + 1D / 6, 7D / 64, .5);
        BlockPos feet = BlockPos.containing(bay);
        if (!level.hasChunkAt(feet)) return blocked(level, factory, VehiclePlacement.Problem.BOUNDARY);
        if (type == null || !(type.create(level) instanceof VehicleEntity vehicle)) {
            return blocked(level, factory, VehiclePlacement.Problem.TYPE);
        }
        VehiclePlacement.Problem primary = null;
        if (warsaw) {
            for (int[] shift : WARSAW_BAY_SHIFTS) {
                Vec3 spot = bay.add(shift[0], 0, shift[1]);
                var problem = tryPlacement(level, factory, vehicle, spot, -90F, true, false);
                if (problem == null) return deliverVehicle(level, factory, vehicle, spot, true, false);
                if (primary == null) primary = problem;
            }
        } else {
            if (!NatoBuildingCollision.Kind.FACTORY.isCell(level.getBlockState(feet))) {
                return blocked(level, factory, VehiclePlacement.Problem.GROUND);
            }
            for (double shift : NATO_BAY_SHIFTS) {
                Vec3 spot = bay.add(0, 0, shift);
                var problem = tryPlacement(level, factory, vehicle, spot, 180F, false, false);
                if (problem == null) return deliverVehicle(level, factory, vehicle, spot, false, false);
                if (primary == null) primary = problem;
            }
            if (primary == VehiclePlacement.Problem.BLOCKS) {
                var problem = tryPlacement(level, factory, vehicle, bay, 180F, false, true);
                if (problem == null) return deliverVehicle(level, factory, vehicle, bay, false, false);
                primary = problem;
            }
        }
        return blocked(level, factory, primary);
    }

    public static boolean produceCommandVehicle(WallEntity site, EntityType<?> type) {
        if (!(site.level() instanceof ServerLevel level) || !NatoCommandSite.matches(site)) return false;
        if (type == null || !(type.create(level) instanceof VehicleEntity vehicle)) {
            return blocked(level, site, VehiclePlacement.Problem.TYPE);
        }
        Vec3 bay = CommandPostProduction.spawn(site);
        boolean warsaw = WarsawBuilding.isWarsaw(site);
        VehiclePlacement.Problem primary = null;
        for (int forward : COMMAND_FORWARD_SHIFTS) {
            for (int side : COMMAND_SIDE_SHIFTS) {
                Vec3 spot = bay.add(side, 0, -forward);
                // 单格道路可能比两侧地面低一截；每个备选点都按实际地面和完整车身重新检查。
                var problem = tryPlacement(level, site, vehicle, spot, 180F, true, false);
                if (problem == null) return deliverVehicle(level, site, vehicle, spot, warsaw, true);
                if (primary == null) primary = problem;
            }
        }
        return blocked(level, site, primary);
    }

    private static VehiclePlacement.Problem tryPlacement(ServerLevel level, WallEntity site, VehicleEntity vehicle,
                                                          Vec3 spot, float yaw, boolean followGround, boolean oversized) {
        if (!level.hasChunkAt(BlockPos.containing(spot))) return VehiclePlacement.Problem.BOUNDARY;
        if (followGround) {
            double surface = VehiclePlacement.groundNear(level, spot);
            if (!Double.isFinite(surface)) return VehiclePlacement.Problem.GROUND;
            spot = new Vec3(spot.x, surface, spot.z);
        }
        AABB bounds = VehiclePlacement.position(vehicle, spot, yaw);
        var problem = VehiclePlacement.obstruction(level, site, vehicle, bounds, oversized);
        if (followGround && problem == VehiclePlacement.Problem.BLOCKS) {
            // 草径与地基拼片可能比相邻地面低一个像素；抬到这个高度后再完整检查，不豁免任何障碍。
            bounds = VehiclePlacement.position(vehicle, spot.add(0, GROUND_STEP_ALLOWANCE, 0), yaw);
            return VehiclePlacement.obstruction(level, site, vehicle, bounds, oversized);
        }
        return problem;
    }

    static boolean blocked(ServerLevel level, WallEntity site, VehiclePlacement.Problem problem) {
        if (problem == null || NatoWarCrewAccess.cg$isManaged(site)) return false;
        long now = level.getGameTime();
        if (now < NEXT_DELIVERY_NOTICE.getOrDefault(site, Long.MIN_VALUE)) return false;
        var owner = FactionTags.ownerUuidOf(site);
        var player = owner == null ? null : level.getPlayerByUUID(owner);
        if (player != null && player.distanceToSqr(site) <= 96 * 96) {
            NEXT_DELIVERY_NOTICE.put(site, now + 100);
            String key = NatoAirport.matches(site) ? "message.commandable_gunners.airport_waiting"
                    : "message.commandable_gunners.vehicle_delivery.waiting";
            player.displayClientMessage(Component.translatable(key,
                    Component.translatable(problem.key)).withStyle(ChatFormatting.YELLOW), true);
        }
        return false;
    }

    private static boolean deliverVehicle(ServerLevel level, WallEntity factory, VehicleEntity vehicle, Vec3 bay,
                                          boolean warsaw, boolean commandPost) {
        VehicleDeployItem.applyFactionAppearance(vehicle);
        FactionTags.copyData(factory, vehicle);
        var owner = FactionTags.ownerUuidOf(factory);
        if (owner != null) vehicle.setLastDriverUUID(owner.toString());
        if (!VehicleCrew.deliverGroundVehicle(level, vehicle, warsaw, unit -> {
            SquadRecruitment.enlistProduced(unit, owner, vehicle.blockPosition(), vehicle.getYRot());
            FactionTags.copyData(factory, unit);
            NatoWarCrewAccess.cg$inherit(factory, unit);
        })) return blocked(level, factory, VehiclePlacement.Problem.CREW);
        if (vehicle.hasEnergyStorage() && vehicle.getEnergy() <= 0) vehicle.setEnergy(vehicle.getMaxEnergy());
        RtsCapacity.registerVehicle(factory, vehicle);
        NEXT_DELIVERY_NOTICE.remove(factory);
        if (!commandPost) onProduced(factory);
        if (vehicle.getNthEntity(0) instanceof VehicleDriver driver) {
            BlockPos target = factory.rallyPoint();
            BlockPos defaultRally = commandPost ? CommandPostProduction.rally(factory) : rally(factory);
            CompoundTag route = new CompoundTag();
            route.putUUID("Factory", factory.getUUID());
            route.putUUID("Vehicle", vehicle.getUUID());
            route.putLong("Origin", factory.blockPosition().asLong());
            route.putDouble("LaneX", bay.x);
            route.putLong("Target", (target == null ? defaultRally : target).asLong());
            if (warsaw) route.putBoolean("Warsaw", true);
            if (warsaw || commandPost) route.putDouble("LaneZ", bay.z);
            if (commandPost) route.putLong("CommandExit", defaultRally.asLong());
            driver.getPersistentData().put(VEHICLE_RALLY, route);
        }
        return true;
    }

    /** 在驾驶员的正常车辆控制循环里走集结路线，不给乘员发步行命令。 */
    static boolean driveToRally(VehicleEntity vehicle, VehicleDriver driver) {
        var data = driver.getPersistentData();
        if (!data.contains(VEHICLE_RALLY)) return false;
        var route = data.getCompound(VEHICLE_RALLY);
        if (!route.hasUUID("Vehicle") || !vehicle.getUUID().equals(route.getUUID("Vehicle"))
                || driver.getCurrentCommandedGoal() != null || driver.commandHold()) {
            data.remove(VEHICLE_RALLY);
            return false;
        }
        DriverVehicleControl.release(vehicle);
        if (driver.isNoAi() || driver.isArmyRecallFrozen() || !(vehicle.level() instanceof ServerLevel level)) return true;
        BlockPos origin = BlockPos.of(route.getLong("Origin"));
        BlockPos target = BlockPos.of(route.getLong("Target"));
        Vec3 point = Vec3.atBottomCenterOf(target);
        if (route.contains("CommandExit")) {
            BlockPos exit = BlockPos.of(route.getLong("CommandExit"));
            Vec3 laneEnd = Vec3.atBottomCenterOf(exit);
            if (route.contains("LaneZ")) {
                // 备用车道不向原交付点并线；如果交付点已外移，停车位置也往外留够间距。
                laneEnd = new Vec3(route.getDouble("LaneX"), laneEnd.y,
                        Math.min(laneEnd.z, route.getDouble("LaneZ") - COMMAND_EXIT_CLEARANCE));
            }
            if (exit.equals(target)) return driveToPoint(vehicle, data, laneEnd);
            // 自定义点在侧面时也要先沿车道驶出，不能在帐篷间提前转弯。
            if (!route.getBoolean("Exited") && vehicle.getZ() > laneEnd.z + 0.9) {
                DriverVehicleControl.steer(vehicle, laneEnd, false);
                return true;
            }
            route.putBoolean("Exited", true);
            return driveToPoint(vehicle, data, point);
        }
        boolean warsaw = route.getBoolean("Warsaw");
        if (warsaw && target.equals(origin.offset(15, 0, 11)) && route.contains("LaneZ")) {
            // 备用车道沿厂房外墙开远，不在车身尚未驶离厂区时向内并线。
            point = new Vec3(point.x, point.y, route.getDouble("LaneZ"));
        }
        if (!warsaw && !route.getBoolean("Exited")) {
            if (level.getEntity(route.getUUID("Factory")) instanceof StableEntity factory
                    && ((Shutter) factory).cg$lift() < FULL && vehicle.getZ() >= origin.getZ() + DOOR_Z) {
                onProduced(factory);
                return true;
            }
            boolean straight = target.equals(rally(origin));
            double lane = route.contains("LaneX") ? route.getDouble("LaneX") : origin.getX() + BAY_X;
            Vec3 gate = new Vec3(lane, origin.getY(), straight ? target.getZ() + 0.5 : origin.getZ() + DOOR_Z - 6.5);
            if (vehicle.getZ() > gate.z + 0.65) {
                DriverVehicleControl.steer(vehicle, gate, false);
                return true;
            }
            route.putBoolean("Exited", true);
        }
        // 目的地在厂房后方时先沿厂区外侧绕行，不在门口掉头撞回厂房。
        AABB yard = warsaw ? new AABB(origin.offset(-14, -8, -12), origin.offset(15, 16, 10))
                : new AABB(origin.offset(-18, -8, -15), origin.offset(19, 16, 14));
        int bypass = route.getInt("Bypass");
        if (bypass == 0 && (warsaw || point.z > origin.getZ() + DOOR_Z - 1)
                && SquadCombat.intersectsLine(yard, vehicle.position(), new Vec3(point.x, vehicle.getY(), point.z))) {
            route.putInt("Side", point.x < origin.getX() + (warsaw ? 0.5 : BAY_X) ? -1 : 1);
            route.putInt("Bypass", bypass = 1);
        }
        if (bypass == 1 || bypass == 2) {
            double side = route.getInt("Side") < 0 ? yard.minX - 2 : yard.maxX + 2;
            boolean south = (bypass == 1) == warsaw;
            Vec3 corner = new Vec3(side, point.y, south ? yard.maxZ + 2 : yard.minZ - 2);
            if (vehicle.position().subtract(corner).horizontalDistanceSqr() > 2.25) {
                DriverVehicleControl.steer(vehicle, corner, false);
                return true;
            }
            route.putInt("Bypass", bypass + 1);
            return true;
        }
        return driveToPoint(vehicle, data, point);
    }

    private static boolean driveToPoint(VehicleEntity vehicle, CompoundTag data, Vec3 point) {
        if (point.subtract(vehicle.position()).horizontalDistance() <= 1.0) {
            data.remove(VEHICLE_RALLY);
            vehicle.setPower(0);
            vehicle.setDeltaMovement(vehicle.getDeltaMovement().multiply(0.3, 1, 0.3));
            return true;
        }
        DriverVehicleControl.steer(vehicle, point, false);
        return true;
    }

    /** 生产时门还没有升起，不让首次寻路把关闭的门当作路线终点。 */
    public static boolean depart(WallEntity factory, Mob unit, BlockPos target, boolean hold) {
        if (!(unit instanceof BaseCombatEntity) || NatoBuildingCollision.kind(factory) != NatoBuildingCollision.Kind.FACTORY
                || WarsawBuilding.isWarsaw(factory) || unit.position().distanceToSqr(spawn(factory.blockPosition())) > 1.0E-8) return false;
        CompoundTag route = new CompoundTag();
        route.putLong("Origin", factory.blockPosition().asLong());
        route.putLong("Rally", target.asLong());
        route.putBoolean("Hold", hold);
        unit.getPersistentData().put(EXIT, route);
        unit.setYRot(180F);
        unit.setYBodyRot(180F);
        unit.setYHeadRot(180F);
        return true;
    }

    /** 骑兵在加入世界后才配马。命令跟随骑手，实际运动只施加给脚踩地面的实体一次。 */
    static void advanceExit(LivingEntity mover) {
        if (mover.isPassenger()) return;
        Entity rider = mover instanceof AbstractHorse ? mover.getFirstPassenger() : mover;
        if (!(rider instanceof BaseCombatEntity unit) || !unit.isAlive()) return;
        CompoundTag data = unit.getPersistentData();
        if (!data.contains(EXIT)) return;
        if (unit.getCurrentCommandedGoal() != null || unit.commandHold()) {
            data.remove(EXIT); // 玩家接管后不能再补发旧集结令。
            return;
        }
        if (unit.isArmyRecallFrozen() || unit.isNoAi()) return;
        CompoundTag route = data.getCompound(EXIT);
        BlockPos origin = BlockPos.of(route.getLong("Origin"));
        BlockPos target = BlockPos.of(route.getLong("Rally"));
        boolean straight = target.equals(rally(origin));
        Vec3 end = straight ? Vec3.atBottomCenterOf(target)
                : Vec3.atLowerCornerOf(origin).add(BAY_X, 0, DOOR_Z - 2.25);
        Vec3 delta = end.subtract(mover.position()).multiply(1, 0, 1);
        double distance = delta.horizontalDistance();
        int ticks = route.getInt("Ticks");
        int stalled = ticks > 0 && distance >= route.getDouble("LastDistance") - 0.01
                ? route.getInt("Stalled") + 1 : 0;
        // 默认点一气走到；自定义点要等整个坐骑越过门槛再转向。真被堵住或门外无路时交回正常寻路。
        if (distance < 0.1 || delta.z > 0 || stalled >= 6 || ticks >= 70 || distance > 11
                || Math.abs(mover.getY() - origin.getY()) > 1.5
                || !NatoBuildingCollision.Kind.FACTORY.isCell(unit.level().getBlockState(origin.east((int) BAY_X)))
                || mover.getZ() < origin.getZ() + DOOR_Z && !supportedAhead(mover)) {
            data.remove(EXIT);
            UnitRallyGoal.setTargetAndAttach(unit, target, route.getBoolean("Hold"));
            return;
        }
        route.putInt("Ticks", ticks + 1);
        route.putDouble("LastDistance", distance);
        route.putInt("Stalled", stalled);
        unit.getNavigation().stop();
        if (mover != unit && mover instanceof Mob mount) mount.getNavigation().stop();
        Vec3 step = delta.scale(Math.min(1, EXIT_SPEED / distance));
        float yaw = (float)Math.toDegrees(Math.atan2(-step.x, step.z));
        mover.setYRot(yaw);
        mover.setYBodyRot(yaw);
        mover.setYHeadRot(yaw);
        // 保留重力和原版碰撞，由正常移动处理薄地板与门槛，不穿门、不传送。
        mover.setDeltaMovement(step.x, mover.getDeltaMovement().y, step.z);
    }

    private static boolean supportedAhead(LivingEntity mover) {
        double x = mover.getX(), y = mover.getY(), z = mover.getZ() - 0.5;
        AABB floor = new AABB(x - 0.2, y - 1.25, z - 0.2, x + 0.2, y + 0.05, z + 0.2);
        return mover.level().hasChunkAt(BlockPos.containing(x, y, z))
                && mover.level().getBlockCollisions(mover, floor).iterator().hasNext();
    }

    public static void tick(Entity factory) {
        if (factory.level().isClientSide || !factory.isAlive() || WarsawBuilding.isWarsaw(factory)
                || NatoBuildingCollision.kind(factory) != NatoBuildingCollision.Kind.FACTORY) return;
        updateShutter(factory, (Shutter)factory);
        if (factory.tickCount % 20 == 0) service(factory);
    }

    public static void onProduced(Entity building) {
        if (building instanceof Shutter shutter && shutter.cg$lift() == 0
                && NatoBuildingCollision.kind(building) == NatoBuildingCollision.Kind.FACTORY) {
            shutter.cg$setLift(1);
        }
    }

    private static void updateShutter(Entity factory, Shutter shutter) {
        int lift = shutter.cg$lift();
        BlockPos p = factory.blockPosition();
        boolean playerNear = !factory.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                APPROACH.move(p), player -> player.isAlive() && !player.isSpectator()).isEmpty();
        if (lift == 0 && !playerNear) return;
        AABB room = INTERIOR.move(p), door = THRESHOLD.move(p);
        boolean occupied = !factory.level().getEntities(factory, room.minmax(door).inflate(6, 0, 6), e -> {
            if (!e.isAlive() || e.isSpectator() || e instanceof WallEntity
                    || !(e instanceof LivingEntity || e instanceof VehicleEntity)) return false;
            AABB hull = e instanceof VehicleEntity vehicle ? VehicleDeployItem.placementBounds(vehicle) : e.getBoundingBox();
            return room.intersects(hull) || door.intersects(hull);
        }).isEmpty();
        // 降门过程中仍检查门口，遇到单位就从当前高度反向升起。
        int next = playerNear || occupied ? Math.min(FULL, lift + 1) : lift - 1;
        if (next != lift) shutter.cg$setLift(next);
    }

    public static int doorFrame(Entity factory, int frames) {
        if (factory instanceof Shutter shutter) return shutter.cg$lift() * (frames - 1) / FULL;
        return NatoBuildingCollision.doorFrame(factory.level().getGameTime(), frames);
    }

    /** 仅活动门片查询所属工厂；以门片坐标反推锚点范围，避免相邻工厂互相开门。 */
    static int doorFrame(Level level, BlockPos cell, int frames) {
        AABB anchors = new AABB(cell.offset(-12, -6, 5), cell.offset(-1, 1, 9));
        for (StableEntity factory : level.getEntitiesOfClass(StableEntity.class, anchors)) {
            if (anchors.contains(Vec3.atCenterOf(factory.blockPosition())) && !WarsawBuilding.isWarsaw(factory)
                    && NatoBuildingCollision.factoryDoorCell(factory, cell)) {
                return doorFrame(factory, frames);
            }
        }
        return 0;
    }

    private static void service(Entity factory) {
        AABB area = SERVICE.move(factory.blockPosition());
        for (Entity target : factory.level().getEntities(factory, area, e -> e.isAlive() && !e.isSpectator()
                && (e instanceof BaseCombatEntity || e instanceof VehicleEntity))) {
            // 用脚下或车体中心的落点判定，避免只擦到边缘、飞过上空也能修复。
            if (!area.contains(target.position())) continue;
            if (target instanceof BaseCombatEntity unit) {
                if (!unit.isArmyRecallFrozen() && unit.getHealth() < unit.getMaxHealth() && friendly(factory, unit)) {
                    unit.heal(1F);
                }
            } else if (target instanceof VehicleEntity vehicle && !vehicle.isWreck()
                    && vehicle.getHealth() > 0 && vehicle.getHealth() < vehicle.getMaxHealth()) {
                Entity driver = vehicle.getNthEntity(0);
                if (driver == null) driver = vehicle.getLastDriver();
                if (driver instanceof LivingEntity living && friendly(factory, living)) vehicle.heal(1F);
            }
        }
    }

    private static boolean friendly(Entity factory, LivingEntity unit) {
        return FactionTags.isBuffTarget(factory, unit) || FactionTags.isFriendly(factory, unit);
    }
}

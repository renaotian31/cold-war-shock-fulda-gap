package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 固定翼只沿已加载、经检查的平地滑跑；不会把未加载地形当成空地。 */
record WingRunway(Vec3 touchdown, Vec3 track) {
    private static final double FINAL_LENGTH = 46;
    private static final int ROLLOUT = 31;
    static final int DEPARTURE_DECISION = 27;
    static final int DEPARTURE_LENGTH = 36;
    private static final double[] OFFSETS = {0, 0.30, -0.30, 0.65, -0.65, 1.10, -1.10, 1.57, -1.57};

    double remaining(Vec3 origin) { return touchdown.subtract(origin).dot(track); }

    Vec3 entry() { return touchdown.subtract(track.scale(FINAL_LENGTH)).add(0, 20, 0); }

    static double halfWidth(VehicleEntity aircraft) {
        AABB hull = SuperbWarfareCompat.hull(aircraft);
        return Math.max(1.5, Math.max(hull.getXsize(), hull.getZsize()) * 0.5 + 0.5);
    }

    static Vec3 departureTrack(VehicleEntity aircraft, Vec3 origin, Vec3 nose, double width) {
        for (double offset : OFFSETS) {
            Vec3 track = nose.yRot((float) offset);
            if (clearStrip(aircraft, origin, track, 0, DEPARTURE_LENGTH, width, true)) return track;
        }
        return null;
    }

    static WingRunway find(VehicleEntity aircraft, Vec3 origin, Vec3 forward, double width) {
        for (double offset : OFFSETS) {
            Vec3 track = forward.yRot((float) offset);
            for (int distance : new int[]{51, 36, 24}) {
                Vec3 candidate = origin.add(track.scale(distance));
                double floor = PilotAircraftControl.surface(aircraft, candidate);
                if (!Double.isFinite(floor) || floor + 24 > aircraft.level().getMaxBuildHeight()
                        || origin.y - floor > 23 || origin.y - floor < 9) continue;
                WingRunway runway = new WingRunway(new Vec3(candidate.x, floor, candidate.z), track);
                if (runway.open(aircraft, width)) return runway;
            }
        }
        return null;
    }

    static WingRunway atStation(VehicleEntity aircraft, Vec3 station, Vec3 forward, double width) {
        // 接地点固定在标记附近，复飞后也不能沿当前机头方向越找越远。
        for (double offset : OFFSETS) {
            Vec3 track = forward.yRot((float) offset);
            Vec3 side = new Vec3(-track.z, 0, track.x);
            double lane = Math.ceil(width) + 4;
            for (double shift : new double[]{0, lane, -lane}) {
                Vec3 candidate = station.subtract(track.scale(6)).add(side.scale(shift));
                double floor = PilotAircraftControl.surface(aircraft, candidate);
                if (!Double.isFinite(floor) || floor + 24 > aircraft.level().getMaxBuildHeight()
                        || Math.abs(floor - station.y) > 4) continue;
                WingRunway runway = new WingRunway(new Vec3(candidate.x, floor, candidate.z), track);
                if (runway.open(aircraft, width)) return runway;
            }
        }
        return null;
    }

    boolean open(VehicleEntity aircraft, double width) {
        return clearStrip(aircraft, touchdown, track, -9, ROLLOUT, width, true)
                && clearGlide(aircraft, Math.max(0, remaining(aircraft.position())), width);
    }

    boolean clearGlide(VehicleEntity aircraft, double remaining, double width) {
        Vec3 side = new Vec3(-track.z, 0, track.x);
        for (double d = Math.min(FINAL_LENGTH + 6, remaining); d > 9; d -= 2) {
            Vec3 sample = touchdown.subtract(track.scale(d));
            // 留出低于计划下降线的余量；最终接地段另以整条平面检查。
            double ceiling = touchdown.y + Mth.clamp((d - 9) * 0.32, 0, 14);
            for (double w : new double[]{0, width, -width}) {
                Vec3 column = sample.add(side.scale(w));
                double y = PilotAircraftControl.surface(aircraft, column);
                if (!Double.isFinite(y) || y > ceiling) return false;
            }
        }
        return true;
    }

    static boolean clearStrip(VehicleEntity aircraft, Vec3 origin, Vec3 track, int start, int end,
                              double width, boolean checkTraffic) {
        Vec3 side = new Vec3(-track.z, 0, track.x);
        // 先检查中心线以快速排除山坡，再检查整个机翼扫过的地带。
        for (int d = start; d <= end; d++) {
            if (!solidFloor(aircraft, origin.add(track.scale(d)), origin.y)) return false;
        }
        int edge = Mth.ceil(width);
        for (int d = start; d <= end; d++) {
            Vec3 point = origin.add(track.scale(d));
            for (int w = 1; w <= edge; w++) {
                if (!solidFloor(aircraft, point.add(side.scale(w)), origin.y)
                        || !solidFloor(aircraft, point.subtract(side.scale(w)), origin.y)) return false;
            }
        }
        if (!checkTraffic) return true;
        Vec3 a = origin.add(track.scale(start));
        Vec3 b = origin.add(track.scale(end));
        AABB area = new AABB(a, b).inflate(width + 1, 0, width + 1).expandTowards(0, 5, 0);
        for (var obstacle : aircraft.level().getEntities(aircraft, area,
                entity -> entity.isAlive() && entity.getRootVehicle() != aircraft
                        && (entity instanceof LivingEntity || entity instanceof VehicleEntity))) {
            // 跑道入口靠近旧靶场实体中心。机场本身不是停在跑道上的单位；结构和
            // 障碍已由上面的逐格地面检查判定，飞机、车辆和步兵仍然需要避让。
            if (obstacle instanceof cn.blockforge.generated.entity_walls.WallEntity
                    && NatoBuildingCollision.kind(obstacle) == NatoBuildingCollision.Kind.AIRPORT
                    && onAirportDeck(obstacle.blockPosition(), a) && onAirportDeck(obstacle.blockPosition(), b)) continue;
            Vec3 delta = obstacle.position().subtract(origin);
            double size = obstacle.getBbWidth() * 0.5 + 0.75;
            double along = delta.dot(track);
            if (along >= start - size && along <= end + size && Math.abs(delta.dot(side)) <= width + size) return false;
        }
        return true;
    }

    private static boolean onAirportDeck(BlockPos anchor, Vec3 point) {
        int x = Mth.floor(point.x) - anchor.getX(), z = Mth.floor(point.z) - anchor.getZ();
        return point.y == anchor.getY() && x >= NatoBuildingCollision.AIRPORT_MIN_X
                && x < NatoBuildingCollision.AIRPORT_MAX_X && z >= -NatoBuildingCollision.AIRPORT_NORTH
                && NatoBuildingCollision.runwayFloor(x, z);
    }

    private static boolean solidFloor(VehicleEntity aircraft, Vec3 column, double height) {
        if (PilotAircraftControl.surface(aircraft, column) != height) return false;
        BlockPos floor = BlockPos.containing(column.x, height - 1, column.z);
        var level = aircraft.level();
        var block = level.getBlockState(floor);
        return block.getFluidState().isEmpty() && !block.is(BlockTags.LEAVES)
                && block.isFaceSturdy(level, floor, Direction.UP);
    }
}

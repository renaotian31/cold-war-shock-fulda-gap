package cn.blockforge.generated.commandablegunners;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 一条混编命令内共享车尾、实际车身宽度与步兵行军速度。 */
final class MixedMarch {
    final UUID id = UUID.randomUUID();
    final List<GroundWaypoint> vehicles = new ArrayList<>();
    final List<MixedFootGoal> infantry = new ArrayList<>();
    private Vec3 forward;
    private long sampled = Long.MIN_VALUE;
    private Frame frame;
    private double speed;

    record Frame(Vec3 rear, Vec3 forward, Vec3 side, double left, double right) {}

    MixedMarch(float travelYaw) {
        forward = Vec3.directionFromRotation(0, travelYaw);
    }

    boolean waitingForVehicles() { return vehicles.stream().anyMatch(GroundWaypoint::queuedMixedVehicle); }

    Frame frame(long now) {
        if (sampled == now) return frame;
        sampled = now;
        frame = null;
        speed = Double.POSITIVE_INFINITY;
        var moving = vehicles.stream().filter(GroundWaypoint::activeMixedVehicle).toList();
        if (moving.isEmpty()) return null;
        Vec3 heading = Vec3.ZERO;
        for (var leg : moving) heading = heading.add(leg.mixedVehicle().getDeltaMovement().multiply(1, 0, 1));
        if (heading.horizontalDistanceSqr() > .0025) {
            double turn = Math.atan2(forward.z * heading.x - forward.x * heading.z, forward.dot(heading));
            forward = forward.yRot((float) Mth.clamp(turn, -.14, .14));
        }
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        double back = Double.POSITIVE_INFINITY, height = 0, tailSide = 0;
        var hulls = new ArrayList<GroundVehicleRoute.Footprint>();
        for (var leg : moving) {
            var vehicle = leg.mixedVehicle();
            var hull = VehicleClearance.footprint(vehicle);
            hulls.add(hull);
            double edge = hull.x() * forward.x + hull.z() * forward.z - hull.extent(forward.x, forward.z);
            if (edge < back) {
                back = edge;
                height = vehicle.getY();
                tailSide = hull.x() * side.x + hull.z() * side.z;
            }
        }
        double left = tailSide, right = tailSide;
        for (var hull : hulls) {
            double across = hull.x() * side.x + hull.z() * side.z;
            double depth = hull.x() * forward.x + hull.z() * forward.z - hull.extent(forward.x, forward.z);
            if (Math.abs(across - tailSide) > 12 || depth - back > 12) continue;
            double width = hull.extent(side.x, side.z);
            left = Math.min(left, across - width);
            right = Math.max(right, across + width);
        }
        double middle = (left + right) * .5;
        Vec3 rear = forward.scale(back).add(side.scale(middle)).add(0, height, 0);
        frame = new Frame(rear, forward, side, left - middle, right - middle);
        for (var foot : infantry) {
            if (!foot.active() || foot.unit.level().getGameTime() != now) continue;
            var gap = rear.subtract(foot.unit.position());
            double behind = gap.dot(forward) - foot.slot.trail();
            double across = Math.abs(gap.dot(side) + foot.slot.lateral());
            double lag = Math.max(behind, across - 2.5);
            // 绕障时在队伍侧面掉队也要减速。确实卡住的士兵继续找路，但不永久拦住车队。
            if (lag > 1.25 && foot.stuck(now)) continue;
            double walk = walkingSpeed(foot.unit);
            speed = Math.min(speed, Mth.clamp(walk - Math.max(0, lag - 1.25) * .042, 0, walk));
        }
        return frame;
    }

    static double walkingSpeed(net.minecraft.world.entity.LivingEntity unit) {
        return Mth.clamp(unit.getAttributeValue(Attributes.MOVEMENT_SPEED) * .82, .08, .26);
    }

    double limit(long now, double requested) {
        frame(now);
        return Math.min(requested, speed);
    }

    boolean blocks(GroundVehicleRoute.Footprint motion, GroundVehicleRoute.Footprint start, Vec3 delta) {
        var area = motion.bounds().expandTowards(delta).inflate(.15);
        for (var foot : infantry) {
            if (!foot.active() || !area.intersects(foot.unit.getBoundingBox())) continue;
            var body = GroundVehicleRoute.Footprint.box(foot.unit.getBoundingBox());
            if (delta.horizontalDistanceSqr() < 1.0e-8 ? motion.enters(body, start, .08)
                    : motion.hitsAlong(body, delta, true, .08)) return true;
        }
        return false;
    }
}

package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 虚影与实车使用驾驶避障的旋转车身，而不是用只围住实体原点的碰撞框。 */
public final class VehicleClearance {
    private VehicleClearance() {}

    static GroundVehicleRoute.Hull hull(VehicleEntity vehicle) {
        var direction = vehicle.getForwardDirection();
        return GroundVehicleRoute.Hull.of(vehicle, vehicle.position(), new Vec3(direction.x, 0, direction.z).normalize());
    }

    static GroundVehicleRoute.Footprint footprint(VehicleEntity vehicle) {
        return hull(vehicle).pose(vehicle.position(), 0, 0);
    }

    static List<GroundVehicleRoute.Footprint> around(Level level, AABB area, Entity except) {
        var shapes = new ArrayList<GroundVehicleRoute.Footprint>();
        for (var vehicle : level.getEntitiesOfClass(VehicleEntity.class, area.inflate(8), v -> v.isAlive() && v != except)) {
            var body = footprint(vehicle);
            if (body.bounds().intersects(area)) shapes.add(body);
        }
        return shapes;
    }

    static boolean clear(List<GroundVehicleRoute.Footprint> shapes, AABB body, double margin) {
        var foot = GroundVehicleRoute.Footprint.box(body);
        for (var hull : shapes) if (foot.depth(hull, margin) > 1.0e-5) return false;
        return true;
    }

    public static boolean clear(Level level, AABB body) {
        return clear(around(level, body.inflate(.2), null), body, .12);
    }

    static boolean clearStep(Level level, AABB body, Vec3 delta) {
        var start = GroundVehicleRoute.Footprint.box(body);
        for (var hull : around(level, body.expandTowards(delta).inflate(.2), null))
            if (start.hitsAlong(hull, delta, true, .12)) return false;
        return true;
    }
}

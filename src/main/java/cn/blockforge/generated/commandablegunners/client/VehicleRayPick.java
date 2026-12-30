package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.entity_walls.WallEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** 攻击和解除劳务都按转动后的车体取交点，射线止于最近的遮挡物。 */
public final class VehicleRayPick {
    private VehicleRayPick() {}

    // 只在解除劳务的这一次取点中追加车体；不让车内乘客的生物框抢走点击。
    public static final Predicate<Entity> DISMISS = e -> e instanceof LivingEntity && !(e instanceof WallEntity)
            && e.isAlive() && !e.isSpectator() && !(e.getVehicle() instanceof VehicleEntity);

    public static VehicleEntity nearest(Minecraft mc, Vec3 start, Vec3 end, VehicleEntity direct) {
        Vector3d from = new Vector3d(start.x, start.y, start.z);
        Vector3d to = new Vector3d(end.x, end.y, end.z);
        double nearest = start.distanceToSqr(end);
        VehicleEntity target = direct;
        for (VehicleEntity vehicle : mc.level.getEntitiesOfClass(VehicleEntity.class, new AABB(start, end).inflate(8))) {
            if (!vehicle.isAlive() || vehicle.isWreck() || vehicle.getBoundingBox().contains(start)) continue;
            var parts = vehicle.getOBBs();
            if (parts.isEmpty()) {
                var point = vehicle.getBoundingBox().clip(start, end);
                if (point.isPresent() && start.distanceToSqr(point.get()) < nearest) {
                    nearest = start.distanceToSqr(point.get());
                    target = vehicle;
                }
            }
            for (var part : parts) {
                var point = part.clip(from, to);
                if (point.isPresent() && from.distanceSquared(point.get()) < nearest) {
                    nearest = from.distanceSquared(point.get());
                    target = vehicle;
                }
            }
        }
        return target;
    }
}

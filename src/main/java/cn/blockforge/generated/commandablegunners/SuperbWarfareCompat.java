package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/** 两个发行版的公共接口直接调用，变动过的接口只解析一次。 */
final class SuperbWarfareCompat {
    private static final MethodHandle LOCKED = vehicleMethod("getLocked", boolean.class);
    private static final MethodHandle TOWED_BY = vehicleMethod("getTowedByEntity", VehicleEntity.class);
    private static final MethodHandle TOWING_ANY = vehicleMethod("isTowingAny", boolean.class);
    private static final MethodHandle COMBINED_BOX = vehicleMethod("getCombinedAABB", AABB.class);
    private static final MethodHandle HULL_GROUNDED = vehicleMethod("checkObbOnGroundCached", boolean.class);
    private static final MethodHandle AIMED_SHOT = vehicleMethod("vehicleShoot", void.class,
            LivingEntity.class, String.class, UUID.class, Vec3.class);
    private static final MethodHandle LEGACY_SHOT = AIMED_SHOT == null ? vehicleMethod("vehicleShoot", void.class,
            LivingEntity.class, String.class) : null;
    private static final MethodHandle CLEAR_AMMO_CACHE = ammoCacheSetter();

    private SuperbWarfareCompat() {}

    static boolean locked(VehicleEntity vehicle) {
        if (LOCKED == null) return false; // 0.8.9 没有车锁系统。
        try {
            return (boolean) LOCKED.invokeExact(vehicle);
        } catch (Throwable failure) {
            throw invocationFailure(failure);
        }
    }

    static boolean beingTowed(VehicleEntity vehicle) {
        if (TOWED_BY == null) return false; // 0.8.9 没有车辆互相牵引的接口。
        try {
            return (VehicleEntity) TOWED_BY.invokeExact(vehicle) != null;
        } catch (Throwable failure) {
            throw invocationFailure(failure);
        }
    }

    static boolean towingAny(VehicleEntity vehicle) {
        if (TOWING_ANY == null) return false;
        try {
            return (boolean) TOWING_ANY.invokeExact(vehicle);
        } catch (Throwable failure) {
            throw invocationFailure(failure);
        }
    }

    static boolean grounded(VehicleEntity vehicle) {
        if (vehicle.onGround()) return true;
        if (HULL_GROUNDED != null) {
            try {
                return (boolean) HULL_GROUNDED.invokeExact(vehicle);
            } catch (Throwable failure) {
                throw invocationFailure(failure);
            }
        }
        // 旧版只报告原版碰撞盒是否落地；个别机型先由旋转碰撞体接触地面。
        var parts = vehicle.getOBBs();
        if (parts.isEmpty()) return false;
        AABB bounds = hull(vehicle);
        double minY = bounds.minY - 0.12;
        AABB feet = new AABB(bounds.minX, minY, bounds.minZ, bounds.maxX, bounds.minY + 0.13, bounds.maxZ);
        for (var shape : vehicle.level().getBlockCollisions(vehicle, feet)) {
            for (AABB floor : shape.toAabbs()) {
                if (floor.maxY < minY || floor.maxY > bounds.minY + 0.13) continue;
                for (OBB part : parts) {
                    if (OBB.isColliding(part.move(new Vec3(0, -0.12, 0)), floor)) return true;
                }
            }
        }
        return false;
    }

    static AABB hull(VehicleEntity vehicle) {
        if (COMBINED_BOX != null) {
            try {
                return (AABB) COMBINED_BOX.invokeExact(vehicle);
            } catch (Throwable failure) {
                throw invocationFailure(failure);
            }
        }
        // 旧版直接给出各部分的旋转碰撞盒，把世界坐标下的顶点包起来。
        AABB box = vehicle.getBoundingBox();
        double minX = box.minX, minY = box.minY, minZ = box.minZ;
        double maxX = box.maxX, maxY = box.maxY, maxZ = box.maxZ;
        for (var part : vehicle.getOBBs()) {
            for (var vertex : part.getVertices()) {
                minX = Math.min(minX, vertex.x);
                minY = Math.min(minY, vertex.y);
                minZ = Math.min(minZ, vertex.z);
                maxX = Math.max(maxX, vertex.x);
                maxY = Math.max(maxY, vertex.y);
                maxZ = Math.max(maxZ, vertex.z);
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    static void invalidateAmmoCache(GunData gun) {
        if (CLEAR_AMMO_CACHE == null) return; // 0.8.9 每次直接统计备弹。
        try {
            CLEAR_AMMO_CACHE.invokeExact(gun, -1);
        } catch (Throwable failure) {
            throw invocationFailure(failure);
        }
    }

    static int shotDelay(GunData gun) {
        return AIMED_SHOT == null ? 0 : ModernGunProps.shotDelay(gun);
    }

    static void fire(VehicleEntity vehicle, LivingEntity rider, String weapon, UUID target, Vec3 aim) {
        try {
            if (AIMED_SHOT != null) AIMED_SHOT.invokeExact(vehicle, rider, weapon, target, aim);
            // 旧版按指定武器的实际炮管方向立即发射，不支持同时传入武器名和锁定目标。
            else if (LEGACY_SHOT != null) LEGACY_SHOT.invokeExact(vehicle, rider, weapon);
            else throw new IllegalStateException("No supported Superb Warfare vehicleShoot method");
        } catch (Throwable failure) {
            throw invocationFailure(failure);
        }
    }

    // 单独放置 0.8.9.2 字段引用，旧版不会加载它。
    private static final class ModernGunProps {
        private static int shotDelay(GunData gun) {
            return Math.max(1, gun.get(GunProp.SHOOT_DELAY_TIME));
        }
    }

    private static MethodHandle vehicleMethod(String name, Class<?> returnType, Class<?>... parameters) {
        try {
            return MethodHandles.lookup().findVirtual(VehicleEntity.class, name, MethodType.methodType(returnType, parameters));
        } catch (NoSuchMethodException absent) {
            return null;
        } catch (IllegalAccessException inaccessible) {
            throw new IllegalStateException("Cannot access Superb Warfare method: " + name, inaccessible);
        }
    }

    private static MethodHandle ammoCacheSetter() {
        try {
            return MethodHandles.lookup().findSetter(GunData.class, "cachedBackupAmmo", int.class);
        } catch (NoSuchFieldException absent) {
            return null;
        } catch (IllegalAccessException inaccessible) {
            throw new IllegalStateException("Cannot access Superb Warfare cachedBackupAmmo", inaccessible);
        }
    }

    private static RuntimeException invocationFailure(Throwable failure) {
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException runtime) return runtime;
        return new IllegalStateException("Could not call Superb Warfare API", failure);
    }
}

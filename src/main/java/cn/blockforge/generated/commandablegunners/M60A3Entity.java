package cn.blockforge.generated.commandablegunners;

import software.bernie.geckolib.core.animation.AnimatableManager;
import com.atsuishio.superbwarfare.tools.ParticleTool;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** 独立车辆，沿用 M1A2 的驾驶与武器行为。 */
public final class M60A3Entity extends CompatibleTankEntity {
    public static final int TRACK_LENGTH = 158;
    // 与模型导入脚本一致：车身缩短，但天线顶仍离地 4 格。
    public static final float MODEL_SCALE = 4 * 16 / 40.11F;
    public static final float HULL_LENGTH = .92F;

    public M60A3Entity(EntityType<M60A3Entity> type, Level level) {
        super(type, level);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar registrar) {
        addWeaponAnimation(registrar, 0, 0, "animation.cannon.idle", "animation.cannon.fire");
        addWeaponAnimation(registrar, 1, 0, "animation.passenger_machine_gun.idle", "animation.passenger_machine_gun.fire");
    }

    @Override
    public void vehicleShoot(LivingEntity shooter, UUID target, Vec3 aim) {
        if (shooter != null && shooter.level() instanceof ServerLevel level
                && shooter == getFirstPassenger() && getWeaponIndex(0) == 0) {
            ParticleTool.spawnBigCannonMuzzleParticles(getShootVec(shooter, 1), getShootPos(shooter, 1), level, this);
        }
        super.vehicleShoot(shooter, target, aim);
    }

    @Override
    public float getCustomTurretMinPitch() {
        return Mth.clamp((Math.abs(Mth.wrapDegrees(getTurretYRot())) - 135) * 0.4F, 0, 7);
    }

    @Override
    public int getTrackAnimationLength() {
        return TRACK_LENGTH;
    }
}

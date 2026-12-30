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

/** 北约三色迷彩版，保留 M1A2 原车的武器及驾驶行为。 */
public final class NatoM1A2Entity extends CompatibleTankEntity {
    public NatoM1A2Entity(EntityType<NatoM1A2Entity> type, Level level) {
        super(type, level);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar registrar) {
        addWeaponAnimation(registrar, 0, 0, "animation.t_90a.idle", "animation.t_90a.fire");
        addWeaponAnimation(registrar, 0, 1, "animation.t_90a.idle_coax", "animation.t_90a.fire_coax");
        addWeaponAnimation(registrar, 1, 0, "animation.t_90a.idle_weapon_station", "animation.t_90a.fire_weapon_station");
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
        return Mth.clamp((Math.abs(getTurretYRot()) - 135) * 0.4F, 0, 7);
    }

}

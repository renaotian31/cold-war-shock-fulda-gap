package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.tools.ParticleTool;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import software.bernie.geckolib.core.animation.AnimatableManager;

/** 华约的独立车型；部署箱和工厂都注册到本模组名下。 */
public final class WarsawT80bvmEntity extends CompatibleTankEntity {
    public WarsawT80bvmEntity(EntityType<WarsawT80bvmEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar registrar) {
        addWeaponAnimation(registrar, 0, 0, "animation.Cannon.idle", "animation.Cannon.fire");
    }

    @Override
    public void vehicleShoot(LivingEntity shooter, UUID target, Vec3 aim) {
        if (shooter != null && shooter.level() instanceof ServerLevel level
                && shooter == getFirstPassenger() && getWeaponIndex(0) == 0) {
            ParticleTool.spawnBigCannonMuzzleParticles(getShootVec(shooter, 1), getShootPos(shooter, 1), level, this);
        }
        super.vehicleShoot(shooter, target, aim);
    }
}

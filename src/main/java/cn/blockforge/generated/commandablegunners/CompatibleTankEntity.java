package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.GeoVehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;

/** 沿用两个版本都提供的车辆实体，为旧版渲染器启用武器动画。 */
abstract class CompatibleTankEntity extends GeoVehicleEntity {
    CompatibleTankEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    protected final void addWeaponAnimation(AnimatableManager.ControllerRegistrar registrar,
                                            int seat, int weapon, String idle, String fire) {
        RawAnimation idleAnimation = RawAnimation.begin().thenLoop(idle);
        RawAnimation fireAnimation = RawAnimation.begin().thenPlay(fire);
        registrar.add(new AnimationController<>(this, "seat_" + seat + "_weapon_" + weapon, 0,
                state -> state.setAndContinue(getShootAnimationTimer(seat, weapon) > 0 ? fireAnimation : idleAnimation)));
    }
}

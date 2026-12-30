package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.GeoVehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModifier;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import java.util.function.BooleanSupplier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;

/** 飞行、座位和武器由卓越前线按独立机型数据驱动；两种机型都使用原有的骨骼动画。 */
public final class NatoFighterEntity extends GeoVehicleEntity {
    private final NatoJet jet;

    NatoFighterEntity(EntityType<?> type, Level level, NatoJet jet) {
        super(type, level);
        this.jet = jet;
    }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (jet == NatoJet.F14) {
            controllers.add(switchAnimation("gear", this::onGround, "animation.f14.ground_idle", "animation.f14.fly_idle"),
                    switchAnimation("boost", this::sprintInputDown, "animation.f14.sprinting_on", "animation.f14.sprinting_off"),
                    switchAnimation("sweep", () -> getPower() >= 0.6F, "animation.f14.highspeed_on", "animation.f14.highspeed_off"));
        } else {
            controllers.add(switchAnimation("gear", this::onGround, "on", "off"),
                    switchAnimation("boost", this::sprintInputDown, "engine on", "engine off"));
        }
    }

    private AnimationController<NatoFighterEntity> switchAnimation(String name, BooleanSupplier condition,
                                                                    String active, String inactive) {
        var on = RawAnimation.begin().thenPlayAndHold(active);
        var off = RawAnimation.begin().thenPlayAndHold(inactive);
        return new AnimationController<>(this, name, 0, state -> state.setAndContinue(condition.getAsBoolean() ? on : off));
    }

    @Override public double getMouseSensitivity() {
        return level().isClientSide && ClientEventHandler.zoomVehicle ? 0.1 : 0.25;
    }

    private float adjustedDamage(DamageSource source, float amount) {
        return amount * getSourceAngle(source, 0.25F) * (getHealth() > 0.1F ? 0.4F : 0.05F);
    }

    @Override public DamageModifier getDamageModifier() {
        var rules = super.getDamageModifier();
        return TankVersionCompat.legacyRenderer() ? ReplacementVehicles.LegacyArmor.append(this::adjustedDamage, rules)
                : ModernArmor.append(this, rules);
    }

    // 0.8.9 中不存在新版的 CustomDamageModifier，避免在该版本加载对应的函数签名。
    private static final class ModernArmor {
        static DamageModifier append(NatoFighterEntity jet, DamageModifier rules) {
            return rules.custom((entity, source, amount) -> jet.adjustedDamage(source, amount));
        }
    }
}

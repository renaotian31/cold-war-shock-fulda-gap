package cn.blockforge.generated.commandablegunners;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import software.bernie.geckolib.core.animation.AnimatableManager;

/** 独立登记的北约运输车。 */
public final class M113Entity extends CompatibleTankEntity {
    public static final int TRACK_LINKS = 80;
    public static final int DRIVER_SEAT = 0;
    public static final int GUNNER_SEAT = 1;

    public M113Entity(EntityType<M113Entity> type, Level level) {
        super(type, level);
    }

    // 模型中的 M2 初始上仰 3°。让原版炮塔自动瞄准、视角和子弹共用实际枪管方向。
    @Override
    public Vec3 getBarrelVector(float partialTick) {
        double angle = Math.toRadians(3);
        Vector3d forward = getBarrelTransform(partialTick)
                .transformDirection(new Vector3d(0, Math.sin(angle), Math.cos(angle)));
        return new Vec3(forward.x, forward.y, forward.z).normalize();
    }

    // 原版履带车只在动力非零时有声音；有人驾驶时也保留低音量的怠速。
    @Override
    public boolean engineRunning() {
        return !isWreck() && getEnergy() > 0 && (super.engineRunning() || getNthEntity(DRIVER_SEAT) != null);
    }

    @Override
    public float getEngineSoundVolume() {
        float volume = super.getEngineSoundVolume();
        return engineRunning() ? Math.max(0.18F, volume) : 0;
    }

    @Override
    public int getTrackAnimationLength() {
        return TRACK_LINKS * 2;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar registrar) {
        addWeaponAnimation(registrar, GUNNER_SEAT, 0, "animation.MachineGun.idle", "animation.MachineGun.fire");
    }
}

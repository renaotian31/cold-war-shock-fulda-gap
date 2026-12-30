package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.data.gun.value.ReloadState;
import com.atsuishio.superbwarfare.event.GunEventHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 由百年战争选目标，卓越前线处理弹道。只有单位自带的枪可以使用士兵补给。 */
final class InfantryGun {
    private InfantryGun() {}

    static void tick(CommandableGunner unit, ItemStack held) {
        GunData gun = GunData.from(held);
        GunEventHandler.INSTANCE.handleCooldown(unit, gun);
        if (gun.reload.empty() && unit.isIntrinsicEquipmentStack(held)) {
            gun.reload.reduce();
            if (gun.reload.time() <= 0) {
                gun.ammo.set(gun.get(GunProp.MAGAZINE));
                gun.hideBulletChain.set(false);
                gun.holdOpen.set(false);
                gun.resetStatus();
                unit.rememberIssuedGun(held);
            }
        }
        gun.save();
    }

    static boolean fire(CommandableGunner unit, LivingEntity target, boolean scoped) {
        if (!(unit.level() instanceof ServerLevel server) || !SquadCombat.canFight(unit)) return true;
        ItemStack held = unit.getMainHandItem();
        if (!unit.isAssignedGun(held) || target == null || !unit.isTargetWithinAttackRange(target)
                || !unit.canFireAtTarget(target) || !unit.getSensing().hasLineOfSight(target)) {
            unit.setAttackCoolDown(10);
            return true;
        }
        GunData gun = GunData.from(held);
        if (!gun.initialized()) gun.initialize();
        if (!gun.hasEnoughAmmoToShoot(unit) && !gun.reloading() && unit.isIntrinsicEquipmentStack(held)) {
            gun.reload.setTime(Math.max(1, gun.get(GunProp.EMPTY_RELOAD_TIME)));
            gun.reload.setState(ReloadState.EMPTY_RELOADING);
            SoundEvent sound = gun.get(GunProp.SOUND_INFO).getReloadEmpty();
            if (sound != null) unit.playSound(sound, 1.0F, 1.0F);
            gun.save();
        }
        if (!gun.canShoot(unit)) {
            unit.setAttackCoolDown(Math.max(4, gun.reload.time()));
            return true;
        }
        Vec3 origin = unit.firingEye();
        Vec3 aim = unit.firingAim(target);
        double spread = gun.get(GunProp.SPREAD);
        if (scoped) spread *= gun.get(GunProp.ZOOM_SPREAD_RATE);
        gun.shoot(new ShootParameters(unit, unit, server, origin, aim.subtract(origin).normalize(),
                gun, spread, scoped, null, null));
        unit.rememberIssuedGun(held);
        unit.setAttackCoolDown((int) Math.ceil(1200.0 / Math.max(1, gun.get(GunProp.RPM))));
        return true;
    }

}

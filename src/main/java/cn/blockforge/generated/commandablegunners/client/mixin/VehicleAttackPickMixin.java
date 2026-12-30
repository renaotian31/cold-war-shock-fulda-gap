package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import cn.blockforge.generated.commandablegunners.VehicleAttackCommandPacket;
import cn.blockforge.generated.commandablegunners.VehicleDriver;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import cn.blockforge.generated.commandablegunners.client.VehicleRayPick;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.item.CommandStaffHandler;
import ydmsama.hundred_years_war.client.navy.NavyBoardingControlClient;

import java.util.Collection;
import java.util.UUID;

@Mixin(value = NavyBoardingControlClient.class, remap = false)
abstract class VehicleAttackPickMixin {
    // 自由镜头、轮盘、指挥棒在把攻击落点当成地面之前，都会经过这里。
    @Inject(method = "tryMove(Lnet/minecraft/world/phys/HitResult;ZZLjava/util/UUID;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void commandableGunners$pickHull(HitResult hit, boolean queued, boolean attack, UUID staff,
                                                    CallbackInfoReturnable<Boolean> result) {
        if (!attack || hit == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var selection = SelectionHandler.getInstance();
        Collection<? extends Entity> units = staff == null ? selection.getSelectedEntities()
                : CommandStaffHandler.getInstance().getTeamEntities();
        if (units.stream().noneMatch(unit -> unit instanceof VehicleDriver || unit instanceof LauncherGunner)) return;

        // 不延长原点击射线，避免选中墙后或所点生物后面的车。
        Vec3 start = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 end = hit.getLocation();
        VehicleEntity target = VehicleRayPick.nearest(mc, start, end,
                hit instanceof EntityHitResult direct && direct.getEntity() instanceof VehicleEntity hull ? hull : null);
        if (target == null || !target.isAlive() || target.isWreck()) return;
        for (Entity unit : units) if (unit.getVehicle() == target) return;
        // 点中生物本身时，步兵仍走原来的枪械攻击。
        boolean hullHit = !(hit instanceof EntityHitResult direct && direct.getEntity() instanceof LivingEntity);
        VehicleEntity selectedHull = target;
        java.util.function.Predicate<Entity> accepts = unit -> unit instanceof VehicleDriver
                || hullHit && unit instanceof LauncherGunner gunner && gunner.acceptsVehicle(selectedHull);
        if (units.stream().noneMatch(accepts)) return;
        if (staff == null) {
            for (Entity unit : units) if (accepts.test(unit)) {
                if (!queued) selection.removeSourceMarkers(unit);
                selection.updateTarget(unit, target);
            }
        } else CommandStaffHandler.getInstance().setAttackTargetEntity(target);
        new VehicleAttackCommandPacket(target.getUUID(), queued, staff).send();
        mc.player.displayClientMessage(Component.translatable("msg.hyw.attackTarget").append(": ")
                .append(target.getDisplayName()), true);
        result.setReturnValue(true);
    }
}

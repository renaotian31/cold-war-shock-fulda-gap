package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.CommandableGunner;
import cn.blockforge.generated.commandablegunners.DriverVehicleControl;
import cn.blockforge.generated.commandablegunners.GroundVehicleOperator;
import cn.blockforge.generated.commandablegunners.GroundVehicleRoute;
import cn.blockforge.generated.commandablegunners.PilotAircraftControl;
import cn.blockforge.generated.commandablegunners.RearEscort;
import cn.blockforge.generated.commandablegunners.RotorBoarding;
import cn.blockforge.generated.commandablegunners.SeatWeapons;
import net.minecraft.world.entity.Entity;
import cn.blockforge.generated.commandablegunners.VehicleCrew;
import cn.blockforge.generated.commandablegunners.VehicleDriver;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VehicleEntity.class, remap = false)
abstract class VehicleDriverMixin implements GroundVehicleRoute.Access {
    @Unique private DriverVehicleControl commandableGunners$control;
    @Unique private GroundVehicleRoute commandableGunners$groundRoute;
    @Unique private boolean commandableGunners$wasDriven;
    @Unique private PilotAircraftControl commandableGunners$flight;
    @Unique private VehicleDriver commandableGunners$pilot;
    @Unique private SeatWeapons commandableGunners$seatWeapons;
    @Unique private float commandableGunners$syncedGroundYaw;

    @Override public GroundVehicleRoute cg$groundRoute() { return commandableGunners$groundRoute; }

    @Unique private static boolean commandableGunners$usesServerGroundMotion(VehicleEntity vehicle) {
        return vehicle.level().isClientSide && GroundVehicleOperator.isDriverGroundVehicle(vehicle)
                && GroundVehicleOperator.vehicleOf(vehicle.getNthEntity(0)) == vehicle;
    }

    @Inject(method = "travel()V", at = @At("HEAD"))
    private void commandableGunners$beforeFlight(CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle.level().isClientSide) {
            // 位置插值已在 travel 之前执行，记下这次服务器给出的车头方向。
            commandableGunners$syncedGroundYaw = vehicle.getYRot();
            return;
        }
        if (!PilotAircraftControl.isAircraft(vehicle)) return;
        if (!vehicle.isWreck() && vehicle.getNthEntity(0) instanceof VehicleDriver pilot
                && pilot.isAlive() && pilot.canPilot(vehicle)) {
            if (commandableGunners$pilot != pilot) commandableGunners$flight = new PilotAircraftControl();
            commandableGunners$pilot = pilot;
            commandableGunners$flight.prepare(vehicle, pilot);
        } else if (commandableGunners$pilot != null) {
            if (!(vehicle.getNthEntity(0) instanceof Player)) {
                DriverVehicleControl.release(vehicle);
                PilotAircraftControl.release(vehicle);
            }
            commandableGunners$pilot = null;
            commandableGunners$flight = null;
        }
    }

    @Inject(method = "travel()V", at = @At("TAIL"))
    private void commandableGunners$afterFlight(CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle.level().isClientSide) {
            if (commandableGunners$usesServerGroundMotion(vehicle)) {
                vehicle.setYRot(commandableGunners$syncedGroundYaw);
                vehicle.setDeltaRot(0);
            }
            return;
        }
        if (commandableGunners$groundRoute != null) commandableGunners$groundRoute.afterTravel(vehicle);
        RearEscort.pace(vehicle);
        if (commandableGunners$flight != null && vehicle.getNthEntity(0) == commandableGunners$pilot) {
            commandableGunners$flight.afterTravel(vehicle);
            commandableGunners$flight.fire(vehicle, commandableGunners$pilot);
        }
    }

    @Inject(method = "m_6075_()V", at = @At("HEAD"))
    private void commandableGunners$beforeTick(CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle.level().isClientSide || PilotAircraftControl.isAircraft(vehicle)) return;
        if (commandableGunners$groundRoute != null) commandableGunners$groundRoute.resetFrame();
        if (vehicle.getNthEntity(0) instanceof VehicleDriver driver && driver.isAlive() && driver.drivenVehicle() == vehicle) {
            if (commandableGunners$control == null) commandableGunners$control = new DriverVehicleControl();
            if (commandableGunners$groundRoute == null) commandableGunners$groundRoute = new GroundVehicleRoute();
            commandableGunners$control.prepare(vehicle, driver, commandableGunners$groundRoute);
            commandableGunners$wasDriven = true;
        } else if (vehicle.getNthEntity(0) instanceof CommandableGunner gunner && gunner.drivenVehicle() == vehicle) {
            if (commandableGunners$groundRoute == null) commandableGunners$groundRoute = new GroundVehicleRoute();
            DriverVehicleControl.prepareInfantryDrive(vehicle, gunner, commandableGunners$groundRoute);
            commandableGunners$wasDriven = true;
        } else if (commandableGunners$wasDriven) {
            if (!(vehicle.getNthEntity(0) instanceof Player)) DriverVehicleControl.release(vehicle);
            commandableGunners$wasDriven = false;
        }
    }

    @ModifyArg(method = "m_6075_()V", at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;m_6478_(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"), index = 1)
    private Vec3 commandableGunners$guardGroundMove(Vec3 movement) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (commandableGunners$usesServerGroundMotion(vehicle)) {
            // 行军限速与绕障都在服务端；本地再按同步来的油门开一遍会超前后回跳。
            var synced = new Vec3(0, movement.y, 0);
            vehicle.setDeltaMovement(synced);
            return synced;
        }
        Vec3 limited = RearEscort.limitMove(vehicle, movement);
        if (limited != movement) vehicle.setDeltaMovement(limited);
        return commandableGunners$groundRoute == null ? limited : commandableGunners$groundRoute.guardMove(vehicle, limited);
    }

    @Inject(method = "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("RETURN"))
    private void commandableGunners$relayDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (cir.getReturnValueZ() && !vehicle.level().isClientSide
                && vehicle.getNthEntity(0) instanceof VehicleDriver driver) driver.onVehicleAttacked(source);
    }

    @Inject(method = "m_7310_(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"), cancellable = true)
    private void commandableGunners$waitForLanding(Entity passenger, CallbackInfoReturnable<Boolean> cir) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (cir.getReturnValueZ() && !vehicle.level().isClientSide && !RotorBoarding.mayBoard(vehicle, passenger)) {
            cir.setReturnValue(false);
        }
    }

    // 受本模组控制的座位只走一套自动开火；玩家和其他生物仍用原来的逻辑。
    @Redirect(method = "m_6075_()V", at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;canShoot(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean commandableGunners$useDriverFire(VehicleEntity vehicle, LivingEntity rider) {
        return !(rider instanceof VehicleDriver) && !SeatWeapons.handles(vehicle, rider) && vehicle.canShoot(rider);
    }

    // 与 TruckEntity 一样，在基础载具更新结束后处理鸣笛，不替换车型数据。
    @Inject(method = "m_6075_()V", at = @At("RETURN"))
    private void commandableGunners$humveeTruckInput(CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle instanceof cn.blockforge.generated.commandablegunners.ReplacementVehicles.ModelVehicle model
                && model.usesTruckControls() && vehicle.decoyInputDown()) vehicle.horn();
    }

    @Inject(method = "m_6075_()V", at = @At("TAIL"))
    private void commandableGunners$afterTick(CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle.level().isClientSide || vehicle.isWreck()) return;
        RearEscort.afterMove(vehicle);
        if (vehicle.tickCount == 1) VehicleCrew.onFirstTick(vehicle);
        if (!vehicle.getPassengers().isEmpty()) {
            var flight = commandableGunners$flight;
            boolean aiFlies = flight != null && vehicle.getNthEntity(0) == commandableGunners$pilot;
            if (commandableGunners$seatWeapons == null) commandableGunners$seatWeapons = new SeatWeapons();
            commandableGunners$seatWeapons.tick(vehicle, aiFlies ? commandableGunners$pilot : null,
                    aiFlies ? flight.attackTarget() : null, aiFlies && flight.isLanding());
        } else {
            commandableGunners$seatWeapons = null;
        }
        if (commandableGunners$control != null && !PilotAircraftControl.isAircraft(vehicle)
                && vehicle.getNthEntity(0) instanceof VehicleDriver driver && driver.isAlive() && driver.drivenVehicle() == vehicle) {
            commandableGunners$control.fire(vehicle, driver);
        }
    }
}

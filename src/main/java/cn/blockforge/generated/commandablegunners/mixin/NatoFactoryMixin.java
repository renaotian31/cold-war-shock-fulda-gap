package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.commandablegunners.NatoFactoryRoster;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.entity_walls.StableEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = StableEntity.class, remap = false)
abstract class NatoFactoryMixin implements NatoFactory.Shutter {
    @Unique private static final EntityDataAccessor<Byte> cg$doorLift =
            SynchedEntityData.defineId(StableEntity.class, EntityDataSerializers.BYTE);

    @Inject(method = "productionMenu", at = @At("RETURN"), cancellable = true)
    private void cg$vehicleMenu(CallbackInfoReturnable<UnitProduction[]> cir) {
        var factory = (StableEntity)(Object)this;
        if (cn.blockforge.generated.commandablegunners.NatoBuildingCollision.kind(factory)
                == cn.blockforge.generated.commandablegunners.NatoBuildingCollision.Kind.FACTORY) {
            cir.setReturnValue(NatoFactoryRoster.menu(cir.getReturnValue(), factory));
        }
    }

    // 战车工厂覆盖了父类的解锁方法，需要直接接入，界面和服务端下单才都会生效。
    @Inject(method = "productionEntryUnlocked", at = @At("HEAD"), cancellable = true)
    private void cg$lockVehicleRoster(UnitProduction entry, CallbackInfoReturnable<Boolean> cir) {
        var factory = (StableEntity)(Object)this;
        if (NatoFactoryRoster.accepts(factory, entry)) {
            cir.setReturnValue(NatoFactoryRoster.lockHint(factory, entry) == null && !RtsCapacity.vehicleLocked(factory));
        }
    }

    @Inject(method = "m_8097_()V", at = @At("TAIL"))
    private void cg$defineShutter(CallbackInfo ci) {
        ((StableEntity)(Object)this).getEntityData().define(cg$doorLift, (byte)0);
    }

    @Override public int cg$lift() {
        return ((StableEntity)(Object)this).getEntityData().get(cg$doorLift);
    }

    @Override public void cg$setLift(int lift) {
        ((StableEntity)(Object)this).getEntityData().set(cg$doorLift, (byte)lift);
    }

    @Inject(method = "m_7380_", at = @At("TAIL"))
    private void cg$saveShutter(CompoundTag tag, CallbackInfo ci) {
        if (cg$lift() > 0) tag.putByte("CGFactoryLift", (byte)cg$lift());
    }

    @Inject(method = "m_7378_", at = @At("TAIL"))
    private void cg$loadShutter(CompoundTag tag, CallbackInfo ci) {
        cg$setLift(Math.max(0, Math.min(NatoFactory.FULL, tag.getByte("CGFactoryLift"))));
    }

    @Inject(method = "m_8119_()V", at = @At("TAIL"))
    private void cg$factoryTick(CallbackInfo ci) {
        NatoFactory.tick((StableEntity)(Object)this);
    }
}

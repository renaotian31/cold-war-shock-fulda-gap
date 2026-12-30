package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoVehicleCrates;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VehicleEntity.class, remap = false)
abstract class NatoVehiclePaintMixin implements NatoVehicleCrates.Appearance {
    @Unique private static final EntityDataAccessor<Boolean> commandableGunners$BRADLEY_PAINT =
            SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);

    @Inject(method = {"m_8097_()V", "defineSynchedData()V"}, at = @At("RETURN"))
    private void commandableGunners$definePaint(CallbackInfo ci) {
        ((VehicleEntity)(Object)this).getEntityData().define(commandableGunners$BRADLEY_PAINT, false);
    }

    @Inject(method = {"m_7378_(Lnet/minecraft/nbt/CompoundTag;)V", "readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V"}, at = @At("RETURN"))
    private void commandableGunners$loadPaint(CompoundTag data, CallbackInfo ci) {
        commandableGunners$setBradleyPaint(data.getBoolean(NatoVehicleCrates.PAINT));
    }

    @Inject(method = {"m_7380_(Lnet/minecraft/nbt/CompoundTag;)V", "addAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V"}, at = @At("RETURN"))
    private void commandableGunners$savePaint(CompoundTag data, CallbackInfo ci) {
        if (commandableGunners$hasBradleyPaint()) data.putBoolean(NatoVehicleCrates.PAINT, true);
    }

    @Override
    public boolean commandableGunners$hasBradleyPaint() {
        return ((VehicleEntity)(Object)this).getEntityData().get(commandableGunners$BRADLEY_PAINT);
    }

    @Override
    public void commandableGunners$setBradleyPaint(boolean enabled) {
        ((VehicleEntity)(Object)this).getEntityData().set(commandableGunners$BRADLEY_PAINT, enabled);
    }
}

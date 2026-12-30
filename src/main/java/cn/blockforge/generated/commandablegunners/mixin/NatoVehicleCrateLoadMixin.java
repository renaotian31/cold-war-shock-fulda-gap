package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoVehicleCrates;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Entity.class, remap = false)
abstract class NatoVehicleCrateLoadMixin {
    @Inject(method = {"m_20258_(Lnet/minecraft/nbt/CompoundTag;)V", "load(Lnet/minecraft/nbt/CompoundTag;)V"},
            at = @At("HEAD"), cancellable = true)
    private void commandableGunners$readPaintOnly(CompoundTag data, CallbackInfo ci) {
        // 创造栏给出的箱子只指定漆色，不用空数据覆盖新车的默认车况和配置。
        if (data.size() == 1 && data.getBoolean(NatoVehicleCrates.PAINT)
                && (Object)this instanceof NatoVehicleCrates.Appearance vehicle) {
            vehicle.commandableGunners$setBradleyPaint(true);
            ci.cancel();
        }
    }
}

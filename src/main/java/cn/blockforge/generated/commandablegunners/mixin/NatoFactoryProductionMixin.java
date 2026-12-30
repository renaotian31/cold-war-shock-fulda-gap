package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.CommandPostProduction;
import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.HelipadRoster;
import cn.blockforge.generated.commandablegunners.NatoAirport;
import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.commandablegunners.NatoFactoryRoster;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.RtsResearch;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.UnitProductionQueue;
import cn.blockforge.generated.entity_walls.WallEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = UnitProductionQueue.class, remap = false)
abstract class NatoFactoryProductionMixin {
    @Shadow @Final private WallEntity building;

    @Inject(method = "spawn", at = @At("HEAD"), cancellable = true)
    private void cg$produceVehicle(UnitProduction entry, int retries, CallbackInfoReturnable<Boolean> cir) {
        int tech = RtsResearch.levelOf(entry);
        if (tech > 0) {
            cir.setReturnValue(RtsCapacity.finishResearch(building, tech));
        } else if (cn.blockforge.generated.commandablegunners.FacilityUpgrade.isEntry(entry)) {
            cir.setReturnValue(RtsCapacity.finishUpgrade(building, entry));
        } else if (building.productionBuilding() == UnitProduction.Building.ARCHERY_RANGE) {
            // 读档、重试和正常完工均重新核对阵营、科技和跑道占用。
            cir.setReturnValue(NatoAirport.produce(building, entry));
        } else if (NatoCommandSite.matches(building)) {
            // 旧条目即使出现在遗留的重试任务里，也不得绕过现在的阵营名单。
            if (!CommandPostProduction.accepts(building, entry)) cir.setReturnValue(false);
            else if (CommandPostProduction.isVehicle(entry)) {
                cir.setReturnValue(NatoFactory.produceCommandVehicle(building, entry.entityType().orElse(null)));
            }
        } else if (building instanceof cn.blockforge.generated.entity_walls.SiegeWorkshopEntity) {
            cir.setReturnValue(HelipadRoster.accepts(Helipad.side(building), entry)
                    && HelipadRoster.lockHint(building, entry) == null
                    && Helipad.produce(building, entry.entityType().orElse(null)));
        } else if (NatoFactoryRoster.contains(entry)) {
            cir.setReturnValue(NatoFactoryRoster.accepts(building, entry)
                    && NatoFactoryRoster.lockHint(building, entry) == null
                    && NatoFactory.produceVehicle(building, entry.entityType().orElse(null)));
        }
    }

    // 其他阵营沿用旧生产和开门流程；新载具只在厂内成功交付时开门。
    @Inject(method = "spawn", at = @At("RETURN"))
    private void cg$openAfterProduction(UnitProduction entry, int retries, CallbackInfoReturnable<Boolean> cir) {
        if (!NatoFactoryRoster.contains(entry) && cir.getReturnValueZ()) NatoFactory.onProduced(building);
    }
}

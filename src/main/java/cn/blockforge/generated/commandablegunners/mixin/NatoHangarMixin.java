package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoAirport;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.commandablegunners.PilotAircraftControl;
import cn.blockforge.generated.entity_walls.ArcheryRangeEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 空闲时沿用机场原有的开合节奏；飞机进出时，先升到顶，再等尾翼越过门口。 */
@Mixin(value = ArcheryRangeEntity.class, remap = false)
abstract class NatoHangarMixin implements NatoFactory.Shutter {
    @Unique private static final EntityDataAccessor<Byte> cg$hangarLift =
            SynchedEntityData.defineId(ArcheryRangeEntity.class, EntityDataSerializers.BYTE);
    @Unique private boolean cg$aircraftPresent;

    @Inject(method = "m_8097_()V", at = @At("TAIL"))
    private void cg$defineHangar(CallbackInfo ci) {
        ((ArcheryRangeEntity)(Object)this).getEntityData().define(cg$hangarLift, (byte)0);
    }

    @Override public int cg$lift() {
        return ((ArcheryRangeEntity)(Object)this).getEntityData().get(cg$hangarLift);
    }

    @Override public void cg$setLift(int lift) {
        ((ArcheryRangeEntity)(Object)this).getEntityData().set(cg$hangarLift, (byte)lift);
    }

    @Inject(method = "productionMenu", at = @At("HEAD"), cancellable = true)
    private void cg$airportMenu(CallbackInfoReturnable<UnitProduction[]> cir) {
        var site = (ArcheryRangeEntity)(Object)this;
        if (site.productionBuilding() == UnitProduction.Building.ARCHERY_RANGE && !NatoAirport.matches(site)) {
            cir.setReturnValue(new UnitProduction[0]);
        }
    }

    @Inject(method = "productionEntryUnlocked", at = @At("HEAD"), cancellable = true)
    private void cg$airportUnlock(UnitProduction entry, CallbackInfoReturnable<Boolean> cir) {
        var site = (ArcheryRangeEntity)(Object)this;
        if (site.productionBuilding() == UnitProduction.Building.ARCHERY_RANGE) {
            cir.setReturnValue(NatoAirport.unlocked(site, entry));
        }
    }

    @Inject(method = "ownsStructureBlock", at = @At("HEAD"), cancellable = true)
    private void cg$ownsDeck(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        var site = (ArcheryRangeEntity)(Object)this;
        if (pos == null || pos.getY() != site.blockPosition().getY() - 1
                || NatoBuildingCollision.kind(site) != NatoBuildingCollision.Kind.AIRPORT) return;
        var floor = NatoBuildingCollision.Kind.AIRPORT.stateAt(pos.subtract(site.blockPosition()));
        cir.setReturnValue(floor != null && site.level().getBlockState(pos) == floor);
    }

    @Inject(method = "m_8119_()V", at = @At("TAIL"))
    private void cg$hangarTick(CallbackInfo ci) {
        var site = (ArcheryRangeEntity)(Object)this;
        if (site.level().isClientSide || !site.isAlive()
                || NatoBuildingCollision.kind(site) != NatoBuildingCollision.Kind.AIRPORT) return;
        if (site.tickCount <= 1 || site.tickCount % 4 == 0) {
            var approach = new AABB(-23.5, 0, -9, 17.5, 8.25, 34).move(site.blockPosition());
            cg$aircraftPresent = !site.level().getEntitiesOfClass(VehicleEntity.class, approach,
                    v -> v.isAlive() && PilotAircraftControl.isFixedWing(v)).isEmpty();
        }
        int lift = cg$lift();
        int target = cg$aircraftPresent ? NatoFactory.FULL
                : NatoBuildingCollision.doorFrame(site.level().getGameTime(), NatoFactory.FULL + 1);
        if (site.tickCount <= 1) cg$setLift(target);
        else if (target != lift) cg$setLift(lift + Integer.signum(target - lift));
    }
}

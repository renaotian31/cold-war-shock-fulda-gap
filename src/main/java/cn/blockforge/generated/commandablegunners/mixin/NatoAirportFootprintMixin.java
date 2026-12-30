package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.AirportFoundation;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import cn.blockforge.generated.entity_walls.CastleWallEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 北约机场沿原锚点向北扩展，其他建筑保持原状。 */
@Mixin(value = CastleWallEntity.class, remap = false)
abstract class NatoAirportFootprintMixin {
    @Inject(method = "structureRemovalReplacement", at = @At("HEAD"), cancellable = true)
    private void cg$groundAfterRemoval(BlockPos origin, BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        CastleWallEntity site = (CastleWallEntity)(Object)this;
        if (NatoBuildingCollision.kind(site) != NatoBuildingCollision.Kind.AIRPORT) return;
        var original = AirportFoundation.original(site, pos);
        if (original != null) cir.setReturnValue(original);
    }

    @Inject(method = "removeStructureBlocks", at = @At("HEAD"))
    private void cg$restorePaving(CallbackInfo ci) {
        CastleWallEntity site = (CastleWallEntity)(Object)this;
        if (!site.level().isClientSide && NatoBuildingCollision.kind(site) == NatoBuildingCollision.Kind.AIRPORT) {
            AirportFoundation.restore(site);
        }
    }

    @Inject(method = "placementFootprintBox", at = @At("RETURN"), cancellable = true)
    private void cg$airportBounds(CallbackInfoReturnable<AABB> cir) {
        CastleWallEntity site = (CastleWallEntity)(Object)this;
        var kind = NatoBuildingCollision.kind(site);
        if (WarsawBuilding.usesWarsawLayout(site) && !cn.blockforge.generated.commandablegunners.WarsawSite.layoutKey(NatoBuildingCollision.path(site)).isEmpty()) {
            cir.setReturnValue(cn.blockforge.generated.commandablegunners.WarsawSite.footprint(NatoBuildingCollision.path(site), site.blockPosition(), cir.getReturnValue()));
        } else if (kind == NatoBuildingCollision.Kind.AIRPORT) {
            cir.setReturnValue(NatoBuildingCollision.airportClearBox(site.blockPosition()));
        } else if (kind == NatoBuildingCollision.Kind.FACTORY && !WarsawBuilding.isWarsaw(site)
                && NatoBuildingCollision.expandedFactory(site)) {
            cir.setReturnValue(NatoBuildingCollision.factoryFootprint(site.blockPosition()));
        }
    }
}

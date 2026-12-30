package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.AirportFoundation;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = {
        "cn.blockforge.generated.entity_walls.BarracksEntity",
        "cn.blockforge.generated.entity_walls.StableEntity",
        "cn.blockforge.generated.entity_walls.ResearchCenterEntity",
        "cn.blockforge.generated.entity_walls.ArcheryRangeEntity",
        "cn.blockforge.generated.entity_walls.MonasteryEntity"
}, remap = false)
abstract class NatoLayoutMixin implements NatoBuildingCollision.LegacyLayout {
    @Invoker("layoutState") public abstract BlockState cg$invokeLayout(int x, int y, int z);
    @Unique private boolean cg$legacy;
    @Unique private BlockPos cg$anchor;
    @Unique private List<BlockPos> cg$positions;
    @Unique private List<BlockPos> cg$offsets;
    @Unique private Entity cg$building() { return (Entity)(Object)this; }

    @Inject(method = "m_142340_()Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true, require = 0)
    private void cg$pickPowerStation(CallbackInfoReturnable<net.minecraft.world.item.ItemStack> cir) {
        if (WarsawBuilding.powerStation(cg$building())) {
            cir.setReturnValue(cn.blockforge.generated.entity_walls.RtsBuildEntry.valueOf("WARSAW_POWER_STATION")
                    .item().getDefaultInstance());
        }
    }

    // 北约发电厂、华约发电站和华约储油田共用此实体；研究中心不在此范围内。
    @Mixin(targets = "cn.blockforge.generated.entity_walls.MonasteryEntity", remap = false)
    abstract static class UtilityProduction {
        @Inject(method = "productionMenu", at = @At("HEAD"), cancellable = true)
        private void cg$utilityMenu(CallbackInfoReturnable<UnitProduction[]> cir) {
            cir.setReturnValue(cn.blockforge.generated.commandablegunners.FacilityUpgrade.menu((WallEntity)(Object)this));
        }

        @Inject(method = "isProductionBuilding", at = @At("HEAD"), cancellable = true)
        private void cg$utilityProduction(CallbackInfoReturnable<Boolean> cir) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "layoutState", at = @At("HEAD"), cancellable = true)
    private void cg$layout(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
        var kind = NatoBuildingCollision.kind(cg$building());
        if (!cg$legacy && kind != null) cir.setReturnValue(kind.stateAt(new BlockPos(x, y, z), WarsawBuilding.usesWarsawLayout(cg$building())));
    }

    @Inject(method = "structurePositions", at = @At("HEAD"), cancellable = true)
    private void cg$positions(CallbackInfoReturnable<List<BlockPos>> cir) {
        var kind = NatoBuildingCollision.kind(cg$building());
        if (kind == null) return;
        var entity = cg$building();
        BlockPos anchor = entity.blockPosition();
        var offsets = kind == NatoBuildingCollision.Kind.FACTORY ? NatoBuildingCollision.factoryOffsets(entity)
                : kind.offsets(WarsawBuilding.usesWarsawLayout(entity));
        if (!anchor.equals(cg$anchor) || cg$offsets != offsets) {
            cg$anchor = anchor;
            cg$offsets = offsets;
            cg$positions = offsets.stream()
                    .filter(p -> kind != NatoBuildingCollision.Kind.AIRPORT || AirportFoundation.included(entity, p))
                    .map(anchor::offset).toList();
        }
        cir.setReturnValue(cg$positions);
    }

    @Inject(method = "isStructureBlockState", at = @At("HEAD"), cancellable = true)
    private void cg$recognize(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        var kind = NatoBuildingCollision.kind(cg$building());
        if (kind != null && NatoBuildingCollision.isCell(state)) cir.setReturnValue(kind.isCell(state));
    }

    @Inject(method = "placeStructureBlocks(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void cg$validateAirport(Entity builder, CallbackInfoReturnable<Boolean> cir) {
        WallEntity site = (WallEntity)(Object)this;
        if (site.level().isClientSide) return;
        var kind = NatoBuildingCollision.kind(site);
        if (kind != null && kind.hasWarsawLayout() && WarsawBuilding.usesWarsawLayout(site)) {
            boolean placed = cn.blockforge.generated.commandablegunners.WarsawSite.place(site, builder,
                    kind.offsets(true), p -> kind.stateAt(p, true), null);
            if (placed) site.getPersistentData().putBoolean(NatoBuildingCollision.INSTALLED, true);
            cir.setReturnValue(placed);
            return;
        }
        if (kind == NatoBuildingCollision.Kind.FACTORY && !WarsawBuilding.usesWarsawLayout(site)) {
            if (!NatoBuildingCollision.factoryAreaClear(site, false)) cir.setReturnValue(false);
            return;
        }
        if (kind != NatoBuildingCollision.Kind.AIRPORT) return;
        BlockPos origin = site.blockPosition();
        // 工地完工时新实体已经加入世界，此刻同一坐标的旧工地尚未移除。
        var footprint = site.placementFootprintBox();
        if (!NatoBuildingCollision.airportLoaded(site.level(), origin)
                || !site.level().getEntitiesOfClass(WallEntity.class, footprint.inflate(70, 32, 70), other ->
                        other != site && other != builder && other.isAlive()
                        && !(origin.equals(other.blockPosition()) && NatoBuildingCollision.path(other).equals("unfinished_archery_range"))
                        && other.placementFootprintBox().intersects(footprint)).isEmpty()) {
            cir.setReturnValue(false);
            return;
        }
        for (BlockPos offset : NatoBuildingCollision.Kind.AIRPORT.offsets()) {
            var pos = origin.offset(offset);
            // 跑道从原短道内部开始，不能跳过旧机库区内的那几排跑道。
            boolean blockedAbove = offset.getY() == -1
                    && NatoBuildingCollision.runwayFloor(offset.getX(), offset.getZ())
                    && site.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    pos.getX(), pos.getZ()) > origin.getY();
            if (blockedAbove || offset.getY() >= 0 && (!site.level().getBlockState(pos).canBeReplaced()
                    || site.level().getBlockEntity(pos) != null)) {
                cir.setReturnValue(false);
                return;
            }
        }
        // 使用完整占地替代靶场原本 17×17 的地基逻辑，不让它再次铺高或强行清空中心。
        if (!AirportFoundation.pave(site, builder, true)) {
            cir.setReturnValue(false);
            return;
        }
        cg$anchor = null;
        NatoBuildingCollision.extendAirport(site);
        site.getPersistentData().putBoolean(NatoBuildingCollision.INSTALLED, true);
        cir.setReturnValue(true);
    }

    @Inject(method = "placeStructureBlocks(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"))
    private void cg$placed(Entity builder, CallbackInfoReturnable<Boolean> cir) {
        var entity = cg$building();
        if (cir.getReturnValueZ() && !entity.level().isClientSide && NatoBuildingCollision.kind(entity) != null) {
            if (NatoBuildingCollision.kind(entity) == NatoBuildingCollision.Kind.AIRPORT) return;
            if (NatoBuildingCollision.kind(entity) == NatoBuildingCollision.Kind.FACTORY && !WarsawBuilding.usesWarsawLayout(entity)) {
                NatoBuildingCollision.installFactoryExpansion(entity);
            } else entity.getPersistentData().putBoolean(NatoBuildingCollision.INSTALLED, true);
        }
    }

    @Inject(method = "spawnPosition", at = @At("HEAD"), cancellable = true, require = 0)
    private void cg$spawn(CallbackInfoReturnable<Vec3> cir) {
        var kind = NatoBuildingCollision.kind(cg$building());
        if (kind == null) return;
        BlockPos p = cg$building().blockPosition();
        switch (kind) {
            case FACTORY -> cir.setReturnValue(NatoFactory.spawn((WallEntity)cg$building()));
            case BARRACKS -> cir.setReturnValue(cn.blockforge.generated.commandablegunners.NatoBarracks.spawn((WallEntity)cg$building(), 0));
            case AIRPORT -> cir.setReturnValue(WarsawBuilding.isWarsaw(cg$building()) ? Vec3.atBottomCenterOf(p)
                    : cn.blockforge.generated.commandablegunners.NatoAirport.spawn(p));
        }
    }

    @Override public void cg$upgradeBuilding() {
        var entity = cg$building();
        var kind = NatoBuildingCollision.kind(entity);
        if (kind == null) return;
        cg$legacy = true;
        try {
            NatoBuildingCollision.migrate(entity, kind, p -> cg$invokeLayout(p.getX(),p.getY(),p.getZ()));
        } finally {
            cg$legacy = false;
        }
    }
}

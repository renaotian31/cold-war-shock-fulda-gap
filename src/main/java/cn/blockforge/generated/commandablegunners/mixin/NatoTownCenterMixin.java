package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.CommandPostDismissal;
import cn.blockforge.generated.commandablegunners.CommandPostProduction;
import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.ResourceStation;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import cn.blockforge.generated.entity_walls.TownResourceChestBlockEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.server.level.ServerPlayer;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cn.blockforge.generated.entity_walls.TownCenterEntity", remap = false)
abstract class NatoTownCenterMixin implements NatoCommandSite.LegacySite {
    @Shadow @Final private static List<BlockPos> STRUCTURE_OFFSETS;
    @Shadow private BlockState layoutState(int x, int y, int z) { throw new AssertionError(); }
    @Unique private boolean cg$readingLegacy;
    @Unique private BlockPos cg$cachedAnchor;
    @Unique private List<BlockPos> cg$cachedPositions;
    @Unique private boolean cg$cachedWarsaw;

    @Unique private Entity cg$entity() { return (Entity) (Object) this; }

    @Inject(method = "layoutState", at = @At("HEAD"), cancellable = true)
    private void cg$replaceLayout(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
        if (cg$readingLegacy || !NatoCommandSite.matches(cg$entity())) return;
        var p = new BlockPos(x, y, z);
        cir.setReturnValue(NatoCommandSite.stateAt(p, WarsawBuilding.isWarsaw(cg$entity())));
    }

    @Inject(method = "structurePositions", at = @At("HEAD"), cancellable = true)
    private void cg$positions(CallbackInfoReturnable<List<BlockPos>> cir) {
        Entity entity = cg$entity();
        if (!NatoCommandSite.matches(entity)) return;
        BlockPos anchor = entity.blockPosition();
        boolean warsaw = WarsawBuilding.isWarsaw(entity);
        if (!anchor.equals(cg$cachedAnchor) || cg$cachedWarsaw != warsaw) {
            cg$cachedAnchor = anchor;
            cg$cachedWarsaw = warsaw;
            cg$cachedPositions = NatoCommandSite.offsets(warsaw).stream().map(anchor::offset).toList();
        }
        cir.setReturnValue(cg$cachedPositions);
    }

    @Inject(method = "isStructureBlockState", at = @At("HEAD"), cancellable = true)
    private void cg$recognize(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (NatoCommandSite.matches(cg$entity()) && NatoCommandSite.isCell(state)) cir.setReturnValue(true);
    }

    @Inject(method = "placeStructureBlocks(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void cg$placeWarsaw(Entity builder, CallbackInfoReturnable<Boolean> cir) {
        Entity site = cg$entity();
        if (site.level().isClientSide || !NatoCommandSite.matches(site) || !WarsawBuilding.isWarsaw(site)) return;
        boolean placed = cn.blockforge.generated.commandablegunners.WarsawSite.place(site, builder,
                NatoCommandSite.offsets(true), p -> NatoCommandSite.stateAt(p, true), null);
        if (placed) site.getPersistentData().putBoolean(NatoCommandSite.INSTALLED, true);
        cir.setReturnValue(placed);
    }

    @Inject(method = "placeStructureBlocks(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"))
    private void cg$markNewLayout(Entity builder, CallbackInfoReturnable<Boolean> cir) {
        Entity entity = cg$entity();
        if (cir.getReturnValueZ() && !entity.level().isClientSide && NatoCommandSite.matches(entity)) {
            entity.getPersistentData().putBoolean(NatoCommandSite.INSTALLED, true);
        }
    }

    @Inject(method = "ensureStructureChestOwner", at = @At("HEAD"), cancellable = true)
    private void cg$migrateOldChest(CallbackInfoReturnable<Boolean> cir) {
        if (NatoCommandSite.matches(cg$entity())) {
            ResourceStation.migrate((TownCenterEntity) cg$entity());
            cir.setReturnValue(false); // 不让原逻辑在箱子位置重新补铺方块。
        }
    }

    @Inject(method = "resourceChest", at = @At("HEAD"), cancellable = true)
    private void cg$noPhysicalChest(CallbackInfoReturnable<TownResourceChestBlockEntity> cir) {
        if (NatoCommandSite.matches(cg$entity())) cir.setReturnValue(null);
    }

    @Inject(method = "openResourceChestFor", at = @At("HEAD"), cancellable = true)
    private void cg$openStation(net.minecraft.world.entity.player.Player player, CallbackInfoReturnable<Boolean> cir) {
        if (NatoCommandSite.matches(cg$entity())) cir.setReturnValue(ResourceStation.open((TownCenterEntity) cg$entity(), player));
    }

    @Inject(method = "productionMenu", at = @At("HEAD"), cancellable = true)
    private void cg$commandRoster(CallbackInfoReturnable<UnitProduction[]> cir) {
        if (NatoCommandSite.matches(cg$entity())) cir.setReturnValue(CommandPostProduction.menu((WallEntity) cg$entity()));
    }

    @Inject(method = "requestHireMercenaries", at = @At("HEAD"), cancellable = true)
    private void cg$rejectLegacyHire(ServerPlayer player, CallbackInfoReturnable<TownCenterEntity.HireResult> cir) {
        if (NatoCommandSite.matches(cg$entity())) cir.setReturnValue(TownCenterEntity.HireResult.REJECTED);
    }

    // 保留原技能的指挥所归属检查；在旧版只允许生物目标的判断前接管。
    @Inject(method = "requestDismissLabor", at = @At(value = "INVOKE", target =
            "Lcn/blockforge/generated/entity_walls/TownCenterEntity;skillTarget(Lnet/minecraft/server/level/ServerPlayer;IZ)Lnet/minecraft/world/entity/LivingEntity;"), cancellable = true)
    private void cg$dismissUnit(ServerPlayer player, int targetId, CallbackInfoReturnable<TownCenterEntity.SkillResult> cir) {
        if (NatoCommandSite.matches(cg$entity())) {
            cir.setReturnValue(CommandPostDismissal.dismiss((TownCenterEntity) cg$entity(), player, targetId));
        }
    }

    @Inject(method = "spawnPosition", at = @At("HEAD"), cancellable = true)
    private void cg$spawnAtEntrance(CallbackInfoReturnable<Vec3> cir) {
        if (NatoCommandSite.matches(cg$entity())) cir.setReturnValue(CommandPostProduction.spawn((WallEntity) cg$entity()));
    }

    @Inject(method = "completionRallyPoint", at = @At("HEAD"), cancellable = true)
    private void cg$completionRallyAtEntrance(CallbackInfoReturnable<Vec3> cir) {
        if (NatoCommandSite.matches(cg$entity())) {
            cir.setReturnValue(Vec3.atBottomCenterOf(CommandPostProduction.rally((WallEntity) cg$entity())));
        }
    }

    @Inject(method = "garrisonSeatPosition", at = @At("HEAD"), cancellable = true)
    private void cg$seatInside(int index, CallbackInfoReturnable<Vec3> cir) {
        Entity entity = cg$entity();
        if (NatoCommandSite.matches(entity)) {
            BlockPos p = entity.blockPosition();
            int seat = Math.floorMod(index, 15);
            cir.setReturnValue(new Vec3(p.getX()-1.5+seat%5, p.getY()+27D/64, p.getZ()+1.5+seat/5));
        }
    }

    /** 只清理旧模板与现状完全吻合的格子，不碰资源箱或玩家另放的方块。 */
    @Override
    public void cg$upgradeNatoSite() {
        Entity entity = cg$entity();
        Level level = entity.level();
        BlockPos anchor = entity.blockPosition();
        for (int x : new int[] {-10, 0, 10}) for (int z : new int[] {-10, 0, 10}) {
            if (!level.hasChunkAt(anchor.offset(x, 0, z))) return;
        }
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        cg$readingLegacy = true;
        try {
            for (BlockPos offset : STRUCTURE_OFFSETS) {
                if (offset.equals(NatoCommandSite.CHEST)) continue;
                BlockPos pos = anchor.offset(offset);
                BlockState expected = layoutState(offset.getX(), offset.getY(), offset.getZ());
                if (expected != null && level.getBlockState(pos) == expected && level.getBlockEntity(pos) == null) {
                    BlockState replacement = NatoCommandSite.stateAt(offset, WarsawBuilding.isWarsaw(entity));
                    level.setBlock(pos, replacement == null ? Blocks.AIR.defaultBlockState() : replacement, flags);
                }
            }
        } finally {
            cg$readingLegacy = false;
        }
        boolean warsaw = WarsawBuilding.isWarsaw(entity);
        for (BlockPos offset : NatoCommandSite.offsets(warsaw)) {
            BlockPos pos = anchor.offset(offset);
            BlockState current = level.getBlockState(pos);
            if (current.isAir() || NatoCommandSite.isCell(current)) level.setBlock(pos, NatoCommandSite.stateAt(offset, warsaw), flags);
        }
        entity.getPersistentData().putBoolean(NatoCommandSite.INSTALLED, true);
    }
}

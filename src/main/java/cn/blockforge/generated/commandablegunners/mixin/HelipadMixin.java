package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.HelipadBindings;
import cn.blockforge.generated.commandablegunners.HelipadItem;
import cn.blockforge.generated.commandablegunners.HelipadRoster;
import cn.blockforge.generated.commandablegunners.NatoFuelDepot;
import cn.blockforge.generated.commandablegunners.ResourceGenerator;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.VehicleRecovery;
import cn.blockforge.generated.entity_walls.CastleWallEntity;
import cn.blockforge.generated.entity_walls.SiegeWorkshopEntity;
import cn.blockforge.generated.entity_walls.ModEntities;
import cn.blockforge.generated.entity_walls.UnfinishedTowerEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.UnitProductionQueue;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.WallSize;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WallEntity.class, remap = false)
abstract class HelipadMixin implements Helipad.Side {
    @Unique private static final EntityDataAccessor<Integer> cg$padSide = SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Boolean> cg$padInGround = SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<Boolean> cg$aircraftOccupied = SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.BOOLEAN);
    @Shadow protected abstract void refreshProductionMenu();
    @Unique private WallEntity cg$wall() { return (WallEntity)(Object)this; }

    @Inject(method = "m_8097_()V", at = @At("TAIL"))
    private void cg$define(CallbackInfo ci) {
        cg$wall().getEntityData().define(cg$padSide, 0);
        cg$wall().getEntityData().define(cg$padInGround, false);
        cg$wall().getEntityData().define(cg$aircraftOccupied, false);
    }

    @Override public int cg$helipadSide() {
        var data = cg$wall().getEntityData();
        return data == null || !data.hasItem(cg$padSide) ? 0 : data.get(cg$padSide);
    }
    @Override public boolean cg$helipadInGround() {
        var data = cg$wall().getEntityData();
        return data != null && data.hasItem(cg$padInGround) && data.get(cg$padInGround);
    }
    @Override public void cg$setHelipad(int side, boolean inGround) {
        boolean sideChanged = side != cg$helipadSide();
        if (!sideChanged && inGround == cg$helipadInGround()) return;
        cg$wall().getEntityData().set(cg$padSide, side);
        cg$wall().getEntityData().set(cg$padInGround, inGround);
        if (side != 0) cg$wall().setBoundingBox(Helipad.box(cg$wall()));
        if (sideChanged) refreshProductionMenu();
    }

    @Override public boolean cg$aircraftOccupied() {
        return cg$wall().getEntityData().get(cg$aircraftOccupied);
    }

    @Override public void cg$setAircraftOccupied(boolean occupied) {
        cg$wall().getEntityData().set(cg$aircraftOccupied, occupied);
    }

    // 客户端共用原生产界面的变暗、点击限制和多选分配逻辑。
    @Inject(method = "productionEntryUnlocked", at = @At("HEAD"), cancellable = true)
    private void cg$lockPadOrder(UnitProduction entry, CallbackInfoReturnable<Boolean> cir) {
        var site = cg$wall();
        if (Helipad.matches(site) && (HelipadRoster.lockHint(site, entry) != null
                || (site.level().isClientSide && HelipadBindings.occupied(site))
                || (RtsCapacity.controlsVehicle(site, entry) && RtsCapacity.vehicleLocked(site)))) {
            cir.setReturnValue(false);
        }
    }

    // 目录重建会换掉条目对象。下单和取消前让队列按当前阵营菜单校验，而不是拿旧目录比较。
    @Inject(method = {
            "requestProduction(Lnet/minecraft/server/level/ServerPlayer;ILjava/lang/String;)Lcn/blockforge/generated/entity_walls/UnitProductionQueue$Result;",
            "cancelProduction(Lnet/minecraft/server/level/ServerPlayer;ILjava/lang/String;)Lcn/blockforge/generated/entity_walls/UnitProductionQueue$CancelResult;"
    }, at = @At("HEAD"))
    private void cg$refreshPadOrders(ServerPlayer player, int ordinal, String entryId, CallbackInfoReturnable<?> cir) {
        if (cg$wall() instanceof SiegeWorkshopEntity && Helipad.matches(cg$wall())) refreshProductionMenu();
    }

    @Inject(method = "requestProduction(Lnet/minecraft/server/level/ServerPlayer;ILjava/lang/String;)Lcn/blockforge/generated/entity_walls/UnitProductionQueue$Result;",
            at = @At("RETURN"))
    private void cg$reportRejectedPadOrder(ServerPlayer player, int ordinal, String entryId,
                                           CallbackInfoReturnable<UnitProductionQueue.Result> cir) {
        if (player != null && cir.getReturnValue() == UnitProductionQueue.Result.BAD_ENTRY
                && cg$wall() instanceof SiegeWorkshopEntity && Helipad.matches(cg$wall())) {
            player.displayClientMessage(Component.translatable("msg.commandable_gunners.helipad.bad_order")
                    .withStyle(net.minecraft.ChatFormatting.RED), true);
        }
    }

    @Inject(method = "m_7378_", at = @At("HEAD"))
    private void cg$load(CompoundTag tag, CallbackInfo ci) {
        var site = cg$wall();
        int side = Helipad.sideOfType(site.getType());
        if (side == 0) side = tag.getInt(Helipad.SAVE_KEY);
        if (side != Helipad.NATO && side != Helipad.WARSAW) side = Helipad.sideOfName(site.getCustomName());
        // 旧存档不带下沉标记，避免加载旧停机坪时改动原地形。
        cg$setHelipad(side, side != 0 && tag.getBoolean(Helipad.GROUND_KEY));
        if (side != 0 && (site.getCustomName() == null || Helipad.sideOfName(site.getCustomName()) != 0)) {
            site.setCustomName(Helipad.name(side));
        }
    }

    @Inject(method = "m_7380_", at = @At("TAIL"))
    private void cg$save(CompoundTag tag, CallbackInfo ci) {
        int side = Helipad.side(cg$wall());
        if (side != 0) {
            tag.putInt(Helipad.SAVE_KEY, side);
            tag.putBoolean(Helipad.GROUND_KEY, cg$helipadInGround());
        }
    }

    @Inject(method = {"m_142242_", "modelBox"}, at = @At("HEAD"), cancellable = true)
    private void cg$geometry(CallbackInfoReturnable<AABB> cir) {
        if (Helipad.matches(cg$wall())) cir.setReturnValue(Helipad.box(cg$wall()));
        else if (ResourceGenerator.matches(cg$wall())) cir.setReturnValue(ResourceGenerator.box(cg$wall().blockPosition()));
    }

    @Inject(method = "solidBoxes", at = @At("HEAD"), cancellable = true)
    private void cg$solids(CallbackInfoReturnable<List<AABB>> cir) {
        if (Helipad.matches(cg$wall())) cir.setReturnValue(List.of()); // 实际碰撞由坪体方块提供。
    }

    @Mixin(value = UnitProductionQueue.class, remap = false)
    abstract static class Queue {
        @Shadow @Final private WallEntity building;
        @Shadow public abstract int size();

        // 同时限制普通下单和自动生产；必须在扣材料前拦住重复订单。
        @Inject(method = {"requestEnqueue(Lnet/minecraft/server/level/ServerPlayer;ILjava/lang/String;)Lcn/blockforge/generated/entity_walls/UnitProductionQueue$Result;",
                "requestWarEnqueue"}, at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/UnitProductionQueue;size()I"), cancellable = true)
        private void cg$reserveAircraftSlot(CallbackInfoReturnable<UnitProductionQueue.Result> cir) {
            if (!HelipadBindings.supports(building)) return;
            if (HelipadBindings.occupied(building)) cir.setReturnValue(UnitProductionQueue.Result.LOCKED);
            else if (size() >= HelipadBindings.PRODUCTION_CAPACITY) cir.setReturnValue(UnitProductionQueue.Result.QUEUE_FULL);
        }
    }

    @Mixin(value = VehicleEntity.class, remap = false)
    abstract static class Aircraft {
        // 0.8.9 把撬棍回收直接写在交互入口，0.8.9.2 才将它拆成独立方法。
        @Inject(method = "m_6096_(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
                at = @At("HEAD"), cancellable = true)
        private void cg$packFactionVehicle(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
            var result = VehicleRecovery.tryPack((VehicleEntity)(Object)this, player);
            if (result != null) cir.setReturnValue(result);
        }

        @Inject(method = "setWreck", at = @At("TAIL"))
        private void cg$releaseAircraftSlot(boolean wreck, CallbackInfo ci) {
            var aircraft = (VehicleEntity)(Object)this;
            // 读取存档时也会设置残骸状态，那时由加入世界的事件处理。
            if (aircraft.isAddedToWorld()) {
                if (wreck) HelipadBindings.aircraftLost(aircraft);
                RtsCapacity.updateVehicle(aircraft);
            }
        }
    }

    @Mixin(value = UnfinishedTowerEntity.class, remap = false)
    abstract static class Worksite {
        @Inject(method = "resolveKnownTarget", at = @At("HEAD"), cancellable = true)
        private static void cg$readTarget(String id, CallbackInfoReturnable<EntityType<? extends WallEntity>> cir) {
            if (Helipad.WARSAW_TYPE.getId().toString().equals(id)) cir.setReturnValue(Helipad.WARSAW_TYPE.get());
            else if (Helipad.NATO_TYPE.getId().toString().equals(id)) cir.setReturnValue(Helipad.NATO_TYPE.get());
            else if (NatoFuelDepot.TYPE.getId().toString().equals(id)) cir.setReturnValue(NatoFuelDepot.TYPE.get());
            else if (ResourceGenerator.NATO_TYPE.getId().toString().equals(id)) cir.setReturnValue(ResourceGenerator.NATO_TYPE.get());
            else if (ResourceGenerator.WARSAW_TYPE.getId().toString().equals(id)) cir.setReturnValue(ResourceGenerator.WARSAW_TYPE.get());
        }

        @Inject(method = "resolvedTargetType", at = @At("HEAD"), cancellable = true)
        private void cg$target(CallbackInfoReturnable<EntityType<? extends WallEntity>> cir) {
            var site = (UnfinishedTowerEntity)(Object)this;
            if (site.getType() != ModEntities.UNFINISHED_SIEGE_WORKSHOP.get()) return;
            int side = Helipad.side(site);
            if (side == Helipad.WARSAW) cir.setReturnValue(Helipad.WARSAW_TYPE.get());
            else if (side == Helipad.NATO) cir.setReturnValue(Helipad.NATO_TYPE.get());
        }
    }

    @Mixin(value = SiegeWorkshopEntity.class, remap = false)
    abstract static class Workshop {
        @Unique private SiegeWorkshopEntity cg$workshop() { return (SiegeWorkshopEntity)(Object)this; }

        @Inject(method = "productionMenu", at = @At("RETURN"), cancellable = true)
        private void cg$menu(CallbackInfoReturnable<UnitProduction[]> cir) {
            cir.setReturnValue(HelipadRoster.menu(Helipad.side(cg$workshop()), cir.getReturnValue()));
        }

        @Inject(method = "isProductionBuilding", at = @At("HEAD"), cancellable = true)
        private void cg$production(CallbackInfoReturnable<Boolean> cir) { cir.setReturnValue(Helipad.matches(cg$workshop())); }

        @Inject(method = "spawnPosition", at = @At("HEAD"), cancellable = true)
        private void cg$center(CallbackInfoReturnable<Vec3> cir) {
            if (Helipad.matches(cg$workshop())) cir.setReturnValue(Helipad.spawn(cg$workshop()));
        }

        @Inject(method = "placementFootprintBox", at = @At("HEAD"), cancellable = true)
        private void cg$footprint(CallbackInfoReturnable<AABB> cir) {
            if (Helipad.matches(cg$workshop())) cir.setReturnValue(Helipad.box(cg$workshop()));
        }

        @Inject(method = "structurePositions", at = @At("HEAD"), cancellable = true)
        private void cg$positions(CallbackInfoReturnable<List<BlockPos>> cir) {
            if (Helipad.matches(cg$workshop())) cir.setReturnValue(Helipad.positions(cg$workshop()));
        }

        @Inject(method = "ownsStructureBlock", at = @At("HEAD"), cancellable = true)
        private void cg$owns(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
            var site = cg$workshop();
            if (Helipad.matches(site)) cir.setReturnValue(pos != null && Helipad.box(site).contains(Vec3.atCenterOf(pos).subtract(0, 0.25, 0))
                    && Helipad.isCell(site.level().getBlockState(pos)));
        }

        @Inject(method = "placeStructureBlocks(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
        private void cg$install(net.minecraft.world.entity.Entity worksite, CallbackInfoReturnable<Boolean> cir) {
            if (Helipad.matches(cg$workshop())) cir.setReturnValue(Helipad.install(cg$workshop(), Helipad.matches(worksite)));
        }

        @Inject(method = "tierLevelName", at = @At("HEAD"), cancellable = true)
        private void cg$levelName(int tier, CallbackInfoReturnable<Component> cir) {
            var site = cg$workshop();
            int side = Helipad.side(site);
            if (side != 0) cir.setReturnValue(Component.translatable("name.commandable_gunners.helipad_level",
                    Helipad.name(side), tier));
        }
    }

    @Mixin(value = SiegeWorkshopEntity.class, remap = false)
    public interface WorkshopAccess {
        @Invoker("footprintLoaded") static boolean cg$loaded(Level level, BlockPos pos) { throw new AssertionError(); }
    }

    @Mixin(value = CastleWallEntity.class, remap = false)
    abstract static class PadBlocks {
        @Inject(method = "isStructureBlockState", at = @At("HEAD"), cancellable = true)
        private void cg$recognize(BlockState state, CallbackInfoReturnable<Boolean> cir) {
            if (Helipad.matches((CastleWallEntity)(Object)this)) cir.setReturnValue(Helipad.isCell(state));
        }

        @Inject(method = "structureStateFor", at = @At("HEAD"), cancellable = true)
        private void cg$state(BlockPos anchor, boolean alongX, BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
            CastleWallEntity site = (CastleWallEntity)(Object)this;
            if (Helipad.matches(site)) cir.setReturnValue(Helipad.stateAt(Helipad.baseAnchor(site), pos));
        }

        @Inject(method = "restoreStructure", at = @At("HEAD"), cancellable = true)
        private void cg$restore(CallbackInfo ci) {
            CastleWallEntity site = (CastleWallEntity)(Object)this;
            if (!Helipad.matches(site)) return;
            if (site.isAlive() && !site.isRemoved()) Helipad.install(site, false);
            ci.cancel();
        }

        @Inject(method = "restoreFoundationAndSnow", at = @At("HEAD"), cancellable = true)
        private void cg$noOldFoundation(CallbackInfo ci) {
            if (Helipad.matches((CastleWallEntity)(Object)this)) ci.cancel();
        }
    }

    @Mixin(value = WallItem.class, remap = false)
    abstract static class Placement {
        // 同名的短方法没有区块检查；两处拦截都必须指向真正执行施工的重载。
        @Unique private static final String cg$placeInCell = "placeInCell(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/BlockPos;ZIFLcn/blockforge/generated/entity_walls/RtsBuildEntry;Z)Lnet/minecraft/world/InteractionResult;";
        @Unique private boolean cg$isPad() { return (Object)this instanceof HelipadItem; }

        @Redirect(method = {"previewBox(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/AABB;",
                "previewBox(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/phys/AABB;",
                cg$placeInCell, "spawnWall"},
                at = @At(value = "INVOKE", target = "Lcn/blockforge/generated/entity_walls/WallSize;boxAt(DDDF)Lnet/minecraft/world/phys/AABB;"))
        private AABB cg$placementBox(WallSize size, double x, double y, double z, float yaw) {
            if ((Object)this instanceof NatoFuelDepot) return NatoFuelDepot.box(BlockPos.containing(x, y, z));
            if ((Object)this instanceof ResourceGenerator) return ResourceGenerator.box(BlockPos.containing(x, y, z));
            return cg$isPad() && size == WallSize.SIEGE_WORKSHOP
                    ? Helipad.placementBox(x, y, z) : size.boxAt(x, y, z, yaw);
        }

        @Inject(method = "rtsAnchoredCenter", at = @At("HEAD"), cancellable = true)
        private void cg$rtsCenter(BlockPos cell, float yaw, CallbackInfoReturnable<double[]> cir) {
            if (cg$isPad() || (Object)this instanceof NatoFuelDepot || (Object)this instanceof ResourceGenerator) cir.setReturnValue(new double[]{cell.getX() + 0.5, cell.getZ() + 0.5});
        }

        @Inject(method = "faceAnchoredCenter", at = @At("HEAD"), cancellable = true)
        private void cg$handCenter(net.minecraft.world.entity.player.Player player, double x, double z, float yaw,
                                   CallbackInfoReturnable<double[]> cir) {
            if (cg$isPad() || (Object)this instanceof NatoFuelDepot || (Object)this instanceof ResourceGenerator) cir.setReturnValue(new double[]{Math.floor(x) + 0.5, Math.floor(z) + 0.5});
        }

        @Redirect(method = cg$placeInCell, at = @At(value = "INVOKE", target = "Lcn/blockforge/generated/entity_walls/SiegeWorkshopEntity;footprintLoaded(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
        private boolean cg$loaded(Level level, BlockPos pos) {
            if ((Object)this instanceof ResourceGenerator) return ResourceGenerator.loaded(level, pos);
            if ((Object)this instanceof NatoFuelDepot) return NatoFuelDepot.loaded(level, pos);
            if ((Object)this instanceof ResourceGenerator) return ResourceGenerator.loaded(level, pos);
            return cg$isPad() ? level.hasChunkAt(pos.offset(-4, 0, -4)) && level.hasChunkAt(pos.offset(-4, 0, 4))
                    && level.hasChunkAt(pos.offset(4, 0, -4)) && level.hasChunkAt(pos.offset(4, 0, 4))
                    : WorkshopAccess.cg$loaded(level, pos);
        }
    }
}

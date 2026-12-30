package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoBuildingProgress;
import cn.blockforge.generated.commandablegunners.NatoFuelDepot;
import cn.blockforge.generated.commandablegunners.ResourceGenerator;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.commandablegunners.RtsFactionData;
import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.HelipadItem;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.commandablegunners.WarsawBuildingItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.WallSize;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cn.blockforge.generated.entity_walls.WallItem", remap = false)
abstract class NatoBuildingPrerequisiteMixin {
    @Shadow @Final private WallSize size;

    @Shadow
    private InteractionResult placeInCell(Level level, Player player, ItemStack stack, BlockPos cell,
                                          boolean rts, int slot, float yaw, RtsBuildEntry entry) {
        throw new AssertionError();
    }

    // 右键使用华约建筑物品时，保留手中物品及槽位，走原有手持施工和消耗流程。
    @Inject(method = "placeInCell(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void cg$placeWarsaw(Level level, Player player, ItemStack stack, BlockPos cell, int slot,
                               CallbackInfoReturnable<InteractionResult> cir) {
        if (((Object)this instanceof WarsawBuildingItem || (Object)this instanceof HelipadItem
                || (Object)this instanceof NatoFuelDepot || (Object)this instanceof ResourceGenerator)
                && player != null && !player.isSpectator() && !player.getAbilities().instabuild
                && stack.is((net.minecraft.world.item.Item)(Object)this)) {
            cir.setReturnValue(placeInCell(level, player, stack, cell, false, slot, Float.NaN, null));
        }
    }

    // 在实体入场前标记华约；手持和建造栏都经过这里。
    @ModifyArg(method = "spawnWall", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"))
    private Entity cg$nameWarsawBuilding(Entity site) {
        if ((Object) this instanceof WarsawBuildingItem item) {
            ((WarsawBuilding)site).cg$setPowerStation(item.isPowerStation());
            ((WarsawBuilding)site).cg$setWarsaw(true);
            site.setCustomName(Component.translatable(item.getDescriptionId()));
        } else if ((Object)this instanceof HelipadItem item) {
            ((Helipad.Side)site).cg$setHelipad(item.side, true);
            site.setCustomName(Component.translatable(item.getDescriptionId()));
        } else if ((Object)this instanceof NatoFuelDepot item) {
            site.setCustomName(Component.translatable(item.getDescriptionId()));
        } else if ((Object)this instanceof ResourceGenerator item) {
            ((WarsawBuilding)site).cg$setWarsaw(item.side == RtsFaction.WARSAW);
            site.setCustomName(Component.translatable(item.getDescriptionId()));
        }
        return site;
    }

    // 两阵营改用个人资源站点。已建指挥所的玩家不再需要原版城镇资源箱；下方仍检查科技和名额。
    @Redirect(method = "spawnWall", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/RtsBuildEntry;isTownCenter()Z"))
    private boolean cg$freeCreativePlacement(RtsBuildEntry entry, Level level, Player player, ItemStack stack,
                                             double x, double y, double z, float yaw, int slot, RtsBuildEntry selected, boolean mode) {
        if (entry.isTownCenter() || player != null && player.isCreative()) return true;
        if (!(player instanceof ServerPlayer owner)) return false;
        var side = RtsFaction.buildingSide(RtsFaction.entryFor((net.minecraft.world.item.Item)(Object)this, entry));
        return NatoBuildingProgress.hasCommandPost(owner, side);
    }

    // 两阵营的蓝图统一扣资源点，不再从商店库存拿走建筑物品抵账。
    @Redirect(method = "spawnWall", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/ShopInventory;takeBuilding(Lnet/minecraft/server/level/ServerPlayer;Lcn/blockforge/generated/entity_walls/RtsBuildEntry;)Z"))
    private boolean cg$useShopBuilding(ServerPlayer player, RtsBuildEntry entry) {
        return RtsFaction.buildingSide(entry) == RtsFaction.NONE
                && cn.blockforge.generated.entity_walls.ShopInventory.takeBuilding(player, entry);
    }

    @Inject(method = "spawnWall", at = @At("HEAD"), cancellable = true)
    private void cg$check(Level level, Player player, ItemStack stack, double x, double y, double z,
                          float yaw, int slot, RtsBuildEntry entry, boolean mode, CallbackInfoReturnable<InteractionResult> cir) {
        if ((size == WallSize.ARCHERY_RANGE && (Object)this instanceof WarsawBuildingItem)
                || NatoBuildingProgress.airportConstructionLocked(entry)) {
            if (!level.isClientSide && player != null) {
                player.displayClientMessage(NatoBuildingProgress.airportConstructionNotice(), true);
            }
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (size.isResearchCenter() && size != WallSize.RESEARCH_CENTER) {
            if (!level.isClientSide && player != null) {
                player.displayClientMessage(Component.translatable("message.commandable_gunners.research_variant_unavailable"), true);
            }
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (!level.isClientSide && player instanceof ServerPlayer owner && !owner.isCreative()
                && !RtsFactionData.permits(owner, RtsFaction.entryFor((net.minecraft.world.item.Item)(Object)this, entry))) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (!level.isClientSide && player instanceof ServerPlayer owner && RtsCapacity.consumesPower((WallItem)(Object)this)) {
            var capacity = RtsCapacity.status(owner);
            if ((Object)this instanceof ResourceGenerator generator && !capacity.hasPower(generator.side)) {
                owner.displayClientMessage(ResourceGenerator.powerNotice(generator.side), true);
                cir.setReturnValue(InteractionResult.FAIL);
                return;
            }
            if (capacity.full()) {
                owner.displayClientMessage(capacity.notice(), true);
                cir.setReturnValue(InteractionResult.FAIL);
                return;
            }
        }
        boolean warsaw = (Object)this instanceof WarsawBuildingItem;
        if (!level.isClientSide && ((Object)this instanceof HelipadItem
                && !Helipad.canPlace(level, BlockPos.containing(x, y, z))
                || (Object)this instanceof NatoFuelDepot
                && !NatoFuelDepot.canPlace(level, BlockPos.containing(x, y, z), null)
                || (Object)this instanceof ResourceGenerator
                && !ResourceGenerator.canPlace(level, BlockPos.containing(x, y, z), null))) {
            if (player != null) player.displayClientMessage(Component.translatable("msg.entity_walls.place.footprint_blocked"), true);
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (warsaw && !level.isClientSide) {
            String path = switch (size) {
                case TOWN_CENTER -> "town_center";
                case BARRACKS -> "barracks";
                case STABLE -> "stable";
                case MONASTERY -> ((WarsawBuildingItem)(Object)this).isOilField() ? "monastery" : "";
                default -> "";
            };
            if (!cn.blockforge.generated.commandablegunners.WarsawSite.canPlace(level, BlockPos.containing(x, y, z), path, null, null)) {
                if (player != null) player.displayClientMessage(Component.translatable("msg.entity_walls.place.footprint_blocked"), true);
                cir.setReturnValue(InteractionResult.FAIL);
                return;
            }
        }
        var constructionEntry = (Object)this instanceof NatoFuelDepot
                ? RtsFaction.entryFor((net.minecraft.world.item.Item)(Object)this, entry) : entry;
        int required = NatoBuildingProgress.required(constructionEntry, size);
        if (required != 0 && player instanceof ServerPlayer owner && !level.isClientSide && !owner.isCreative()
                && NatoBuildingProgress.locked(NatoBuildingProgress.forSide(required, warsaw),
                        NatoBuildingProgress.completed(owner.getServer(), owner.getGameProfile().getName(), owner.getUUID()))) {
            owner.displayClientMessage(NatoBuildingProgress.notice(required, warsaw), true);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}

package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.EngineerUnit;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.entity_walls.BaseTerritory;
import cn.blockforge.generated.entity_walls.BuilderWorkManager;
import cn.blockforge.generated.entity_walls.HywFreeMode;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.GarrisonManager;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BuilderWorkManager.class, remap = false)
abstract class EngineerWorkMixin {
    @Inject(method = "eligible", at = @At("HEAD"), cancellable = true)
    private static void cg$acceptEngineer(ServerPlayer player, String owner, LivingEntity unit, WallEntity site,
                                           CallbackInfoReturnable<Boolean> result) {
        if (!(unit instanceof EngineerUnit engineer)) return;
        // 外层仍检查玩家当前选中的单位和工地归属。这里补上本模组的单位编号以及队列恢复所需的归属。
        boolean allowed = engineer.canWorkAt(site) && !GarrisonManager.isParked(engineer)
                && !engineer.isArmyRecallFrozen() && player.getUUID().equals(engineer.getOwnerUUID());
        if (allowed && !owner.equals(FactionTags.dataOf(engineer).owner)) FactionTags.bindHywOwner(engineer, owner);
        result.setReturnValue(allowed);
    }

    @Inject(method = "walkTo", at = @At("HEAD"))
    private static void cg$prepareApproach(LivingEntity unit, WallEntity site, BuilderWorkManager.WorkMode mode,
                                            CallbackInfo ci) {
        if (unit instanceof EngineerUnit engineer) engineer.prepareBuildApproach();
    }

    @Inject(method = "canRepath", at = @At("HEAD"), cancellable = true)
    private static void cg$keepBuildDetour(Entity unit, BuilderWorkManager.WorkMode mode,
                                            CallbackInfoReturnable<Boolean> result) {
        // 工兵沿网侧行时，普通导航可能已结束；正在推进的绕行不消耗建筑派工的重试次数。
        if (unit instanceof EngineerUnit engineer && engineer.takingBuildDetour()) result.setReturnValue(false);
    }

    @Inject(method = "clearPersistedJob", at = @At("HEAD"))
    private static void cg$clearApproach(LivingEntity unit, CallbackInfo ci) {
        if (unit instanceof EngineerUnit engineer && engineer.hasBuildingOrder())
            engineer.endBuildApproach();
    }

    @Mixin(value = BaseTerritory.class, remap = false)
    abstract static class Placement {
        @Inject(method = "onStructurePlaced", at = @At("RETURN"))
        private static void cg$dispatchAfterPlacement(ServerPlayer player, WallEntity site, RtsBuildEntry entry, CallbackInfo ci) {
            RtsFaction side = RtsFaction.buildingSide(entry);
            if (side == RtsFaction.NONE || player.isCreative() || HywFreeMode.instantFinish(entry)
                    || BuilderWorkManager.workModeFor(site) == null) return;
            var selection = SelectionSystem.getSelection(player);
            if (selection == null) return;
            var ids = selection.getEntities().stream().filter(EngineerUnit.class::isInstance)
                    .map(EngineerUnit.class::cast).filter(unit -> unit.side() == side && unit.canWorkAt(site))
                    .map(Entity::getUUID).distinct().limit(64).toList();
            if (!ids.isEmpty()) BuilderWorkManager.handleRtsOrder(player, site.getId(), ids, false, false);
        }
    }

    @Mixin(value = GarrisonManager.class, remap = false)
    abstract static class Workers {
        @Inject(method = "canWorkOn", at = @At("HEAD"), cancellable = true)
        private static void cg$workOnEitherFaction(Entity site, Entity unit, CallbackInfoReturnable<Boolean> result) {
            if (unit instanceof EngineerUnit engineer) result.setReturnValue(engineer.canWorkAt(site));
        }

        @Inject(method = "isConstructionUnit", at = @At("HEAD"), cancellable = true)
        private static void cg$includeEngineer(Entity unit, CallbackInfoReturnable<Boolean> result) {
            if (unit instanceof EngineerUnit) result.setReturnValue(true);
        }
    }
}

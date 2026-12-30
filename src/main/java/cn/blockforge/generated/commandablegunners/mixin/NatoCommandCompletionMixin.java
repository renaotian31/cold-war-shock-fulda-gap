package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoCommandReinforcements;
import cn.blockforge.generated.commandablegunners.NatoFuelDepot;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.Redirect;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import cn.blockforge.generated.entity_walls.UnfinishedTowerEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = UnfinishedTowerEntity.class, remap = false)
abstract class NatoCommandCompletionMixin {
    // 这条施工路径先铺建筑方块，再复制名称和所有者；用途和阵营必须一起提前传递。
    @ModifyArg(method = "completeConstruction", index = 1, at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/WarBaseOperations;inherit(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V"))
    private Entity cg$transferBuildingSide(Entity finished) {
        WarsawBuilding.transferToFinished((Entity)(Object)this, finished);
        cn.blockforge.generated.commandablegunners.Helipad.transfer((Entity)(Object)this, finished);
        return finished;
    }

    @Redirect(method = "completeConstruction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean cg$finishCustomStructure(Level level, Entity finished) {
        var worksite = (UnfinishedTowerEntity)(Object)this;
        if (finished instanceof cn.blockforge.generated.commandablegunners.ResourceGenerator.Yard yard) {
            if (!yard.install(worksite)) return false;
            if (level.addFreshEntity(yard)) return true;
            yard.removeStructureBlocks();
            return false;
        }
        if (!(finished instanceof NatoFuelDepot.DepotEntity depot)) return level.addFreshEntity(finished);
        if (!NatoFuelDepot.install(depot, worksite)) return false;
        if (level.addFreshEntity(depot)) return true;
        depot.removeStructureBlocks();
        return false;
    }

    // 完工包含创造模式即时完工，不会在读档或修复建筑时运行。
    @Inject(method = "completeNow", at = @At("RETURN"))
    private void cg$deployReinforcements(CallbackInfoReturnable<WallEntity> cir) {
        if (!(cir.getReturnValue() instanceof TownCenterEntity site) || !site.isAlive()) return;
        var construction = (UnfinishedTowerEntity) (Object) this;
        var data = construction.getPersistentData();
        // 优先使用施工时保存的玩家身份，玩家离线也能正确归属。
        String placer = "ew_capital_placer_uuid";
        var owner = data.hasUUID(placer) ? data.getUUID(placer) : FactionTags.ownerUuidOf(site);
        NatoCommandReinforcements.queue(site, owner);
    }
}

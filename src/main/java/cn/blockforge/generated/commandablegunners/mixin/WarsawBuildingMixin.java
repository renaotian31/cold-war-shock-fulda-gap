package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.BuildingBanner;
import cn.blockforge.generated.commandablegunners.RtsResearch;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.UnfinishedBuildingEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WallEntity.class, remap = false)
abstract class WarsawBuildingMixin implements WarsawBuilding, cn.blockforge.generated.commandablegunners.FacilityUpgrade, BuildingBanner.ColorAccess {
    @Unique private static final EntityDataAccessor<Integer> cg$bannerDye =
            SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.INT);
    @Override public int cg$bannerColor() {
        return ((WallEntity)(Object)this).getEntityData().get(cg$bannerDye);
    }
    @Override public void cg$setBannerColor(int dye) {
        ((WallEntity)(Object)this).getEntityData().set(cg$bannerDye, dye);
    }
    @Unique private static final EntityDataAccessor<Boolean> cg$upgraded =
            SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.BOOLEAN);
    @Override public boolean cg$upgraded() {
        return ((WallEntity)(Object)this).getEntityData().get(cg$upgraded);
    }
    @Override public void cg$setUpgraded(boolean value) {
        ((WallEntity)(Object)this).getEntityData().set(cg$upgraded, value);
    }
    @Unique private static final EntityDataAccessor<Boolean> cg$warsaw =
            SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<Boolean> cg$station =
            SynchedEntityData.defineId(WallEntity.class, EntityDataSerializers.BOOLEAN);
    @Override public boolean cg$isPowerStation() {
        return ((WallEntity)(Object)this).getEntityData().get(cg$station);
    }
    @Override public void cg$setPowerStation(boolean value) {
        ((WallEntity)(Object)this).getEntityData().set(cg$station, value);
    }
    @Shadow protected abstract void refreshProductionMenu();

    @Inject(method = "m_8097_()V", at = @At("TAIL"))
    private void cg$defineSide(CallbackInfo ci) {
        ((WallEntity)(Object)this).getEntityData().define(cg$bannerDye, BuildingBanner.UNSET);
        ((WallEntity)(Object)this).getEntityData().define(cg$warsaw, false);
        ((WallEntity)(Object)this).getEntityData().define(cg$station, false);
        ((WallEntity)(Object)this).getEntityData().define(cg$upgraded, false);
    }

    @Override public boolean cg$isWarsaw() {
        return ((WallEntity)(Object)this).getEntityData().get(cg$warsaw);
    }

    @Override public void cg$setWarsaw(boolean warsaw) {
        if (cg$isWarsaw() == warsaw) return;
        ((WallEntity)(Object)this).getEntityData().set(cg$warsaw, warsaw);
        refreshProductionMenu();
    }

    @Inject(method = "productionMenu", at = @At("HEAD"), cancellable = true)
    private void cg$researchMenu(CallbackInfoReturnable<UnitProduction[]> cir) {
        if (RtsResearch.isCenter((WallEntity)(Object)this)) cir.setReturnValue(RtsResearch.menu());
    }

    @Inject(method = "productionBuilding", at = @At("HEAD"), cancellable = true)
    private void cg$researchQueue(CallbackInfoReturnable<UnitProduction.Building> cir) {
        if (RtsResearch.isCenter((WallEntity)(Object)this)) cir.setReturnValue(RtsResearch.QUEUE);
    }

    @Inject(method = "productionEntryUnlocked", at = @At("HEAD"), cancellable = true)
    private void cg$checkUpgrade(UnitProduction entry, CallbackInfoReturnable<Boolean> cir) {
        int level = RtsResearch.levelOf(entry);
        if (level > 0) {
            cir.setReturnValue(RtsResearch.available((WallEntity)(Object)this, level));
        } else if (cn.blockforge.generated.commandablegunners.FacilityUpgrade.isEntry(entry)) {
            cir.setReturnValue(cn.blockforge.generated.commandablegunners.FacilityUpgrade.available((WallEntity)(Object)this, entry));
        }
    }

    @Inject(method = "placementFootprintBox", at = @At("RETURN"), cancellable = true)
    private void cg$footprint(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.phys.AABB> cir) {
        var site = (WallEntity)(Object)this;
        if (cn.blockforge.generated.commandablegunners.ResourceGenerator.matches(site)) {
            cir.setReturnValue(cn.blockforge.generated.commandablegunners.ResourceGenerator.box(site.blockPosition()));
        } else if (cn.blockforge.generated.commandablegunners.NatoFuelDepot.matches(site)) {
            cir.setReturnValue(cn.blockforge.generated.commandablegunners.NatoFuelDepot.box(site.blockPosition()));
        } else if (WarsawBuilding.usesWarsawLayout(site)) cir.setReturnValue(cn.blockforge.generated.commandablegunners.WarsawSite.footprint(
                cn.blockforge.generated.commandablegunners.NatoBuildingCollision.path(site), site.blockPosition(), cir.getReturnValue()));
    }

    // 父类读档过程中就会按菜单校验生产队列，必须在它之前恢复阵营。
    @Inject(method = "m_7378_", at = @At("HEAD"))
    private void cg$readSide(CompoundTag tag, CallbackInfo ci) {
        // 旧完工流程会丢失阵营标记，但仍保留了华约物品的可翻译名称。
        cg$setUpgraded(tag.getBoolean("CGFacilityUpgraded"));
        cg$setPowerStation(tag.getBoolean("CGWarsawPowerStation"));
        cg$setWarsaw(tag.getBoolean(WarsawBuilding.SAVE_KEY)
                || WarsawBuilding.legacyName(((WallEntity)(Object)this).getCustomName()));
    }

    @Inject(method = "m_7380_", at = @At("TAIL"))
    private void cg$saveSide(CompoundTag tag, CallbackInfo ci) {
        if (cg$upgraded()) tag.putBoolean("CGFacilityUpgraded", true);
        tag.putBoolean("CGWarsawPowerStation", cg$isPowerStation());
        tag.putBoolean(WarsawBuilding.SAVE_KEY, WarsawBuilding.isWarsaw((WallEntity)(Object)this));
    }

    @Mixin(value = UnfinishedBuildingEntity.class, remap = false)
    abstract static class Completion {
        @ModifyArg(method = "tryConvertToFinished", index = 1, at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/FactionTags;copyData(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V"))
        private Entity cg$transferSide(Entity finished) {
            WarsawBuilding.transferToFinished((Entity)(Object)this, finished);
            cn.blockforge.generated.commandablegunners.Helipad.transfer((Entity)(Object)this, finished);
            return finished;
        }
    }
}

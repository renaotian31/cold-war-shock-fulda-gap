package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RtsResearch;
import cn.blockforge.generated.entity_walls.AltarEntity;
import cn.blockforge.generated.entity_walls.BlacksmithBuffs;
import cn.blockforge.generated.entity_walls.BlacksmithUpgrades;
import cn.blockforge.generated.entity_walls.CampTiers;
import cn.blockforge.generated.entity_walls.GraveEntity;
import cn.blockforge.generated.entity_walls.PlayerTechStore;
import cn.blockforge.generated.entity_walls.ShopCatalog;
import cn.blockforge.generated.entity_walls.TechResearchSite;
import cn.blockforge.generated.entity_walls.TechTablePolicy;
import cn.blockforge.generated.entity_walls.TierUpgradeBuilding;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlayerTechStore.class, remap = false)
abstract class RetiredResearchMixin {
    // 保留旧档字段和注册名，但旧队列不再推进，新队列也不能加入。
    @Inject(method = {"onServerTick", "queueAltarResearch", "queueSmithResearch"},
            at = @At("HEAD"), cancellable = true)
    private static void cg$stopResearch(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = {"queueWarResearch", "grantSmithLevel", "grantAltarUpgrade", "hasAltarUpgrade", "hasAnySmithTech"},
            at = @At("HEAD"), cancellable = true)
    private static void cg$noResearch(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = {"storedAltarBits", "smithLevel"}, at = @At("HEAD"), cancellable = true)
    private static void cg$noLevels(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(0);
    }

    @Inject(method = "storedSmithBits", at = @At("HEAD"), cancellable = true)
    private static void cg$noSmithBits(CallbackInfoReturnable<Long> cir) {
        cir.setReturnValue(0L);
    }

    @Mixin(targets = {"cn.blockforge.generated.entity_walls.ResearchCenterEntity",
            "cn.blockforge.generated.entity_walls.BlacksmithEntity", "cn.blockforge.generated.entity_walls.MonasteryEntity",
            "cn.blockforge.generated.entity_walls.StableFranceEntity"}, remap = false)
    abstract static class Sites {
        @Inject(method = "requestUpgrade", at = @At("HEAD"), cancellable = true)
        private void cg$rejectResearch(CallbackInfoReturnable<TechResearchSite.UpgradeResult> cir) {
            cir.setReturnValue(TechResearchSite.UpgradeResult.REJECTED);
        }

        @Inject(method = {"syncTechFromStore", "applyStoredTech"}, at = @At("HEAD"), cancellable = true)
        private void cg$clearInactiveResearch(CallbackInfo ci) {
            ((TechResearchSite)(Object)this).clearTechMirror();
            ci.cancel();
        }
    }

    @Mixin(value = CampTiers.class, remap = false)
    abstract static class Camp {
        // 在扣费前拒绝旧升级请求；旧存档中已付费的升级仍按原进度结算。
        @Inject(method = "requestPaid", at = @At("HEAD"), cancellable = true)
        private static void cg$disableLocalTier(Entity entity, TierUpgradeBuilding tier, BooleanSupplier charge,
                                                CallbackInfoReturnable<GraveEntity.UpgradeResult> cir) {
            if (entity instanceof WallEntity site && RtsResearch.replacesTierUpgrade(site)) {
                cir.setReturnValue(GraveEntity.UpgradeResult.MAX_LEVEL);
            }
        }
    }

    @Mixin(value = AltarEntity.class, remap = false)
    abstract static class Altars {
        @Inject(method = "requestAltarUpgrade", at = @At("HEAD"), cancellable = true)
        private void cg$rejectResearch(CallbackInfoReturnable<AltarEntity.UpgradeResult> cir) {
            cir.setReturnValue(AltarEntity.UpgradeResult.REJECTED);
        }

        @Inject(method = {"syncTechFromStore", "applyStoredTech"}, at = @At("HEAD"), cancellable = true)
        private void cg$clearInactiveResearch(CallbackInfo ci) {
            ((AltarEntity)(Object)this).clearTechMirror();
            ci.cancel();
        }
    }

    @Mixin(value = TechTablePolicy.class, remap = false)
    abstract static class Table {
        @Inject(method = "displayFor", at = @At("HEAD"), cancellable = true)
        private static void cg$emptyResearchMenu(CallbackInfoReturnable<BlacksmithUpgrades[]> cir) {
            cir.setReturnValue(new BlacksmithUpgrades[0]);
        }
    }

    @Mixin(value = BlacksmithBuffs.class, remap = false)
    abstract static class Buffs {
        @Inject(method = "onLivingHurt", at = @At("HEAD"), cancellable = true)
        private static void cg$noResearchDamage(CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(value = ShopCatalog.class, remap = false)
    abstract static class Shop {
        @Inject(method = "entries", at = @At("RETURN"), cancellable = true)
        private static void cg$hideResearchGoods(CallbackInfoReturnable<List<ShopCatalog.Entry>> cir) {
            cir.setReturnValue(cir.getReturnValue().stream()
                    .filter(entry -> entry.kind() != ShopCatalog.Kind.TECH
                            && (entry.buildEntry() == null || !entry.buildEntry().name().startsWith("RESEARCH_CENTER_")))
                    .toList());
        }
    }
}

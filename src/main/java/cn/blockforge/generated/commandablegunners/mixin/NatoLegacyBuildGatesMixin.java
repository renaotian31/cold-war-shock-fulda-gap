package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoBuildingProgress;
import cn.blockforge.generated.commandablegunners.WarsawBuildingItem;
import cn.blockforge.generated.entity_walls.FactionProgress;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FactionProgress.class, remap = false)
abstract class NatoLegacyBuildGatesMixin {
    @Inject(method = "tierOf", at = @At("HEAD"), cancellable = true)
    private static void cg$natoTier(RtsBuildEntry entry, CallbackInfoReturnable<FactionProgress.Tier> cir) {
        if (NatoBuildingProgress.required(entry) != 0) cir.setReturnValue(FactionProgress.Tier.AFTER_CAPITAL);
    }

    // 这些条目使用独立的华约解锁链，在实际建造时由服务器检查，不走旧国家限制。
    @Inject(method = "rejection", at = @At("HEAD"), cancellable = true)
    private static void cg$warsawGate(RtsBuildEntry entry, int mask, long smithBits, CallbackInfoReturnable<String> cir) {
        if (WarsawBuildingItem.isMenuEntry(entry) || cn.blockforge.generated.commandablegunners.ResourceGenerator.entry(entry)
                || entry != null && entry.name().equals("NATO_FUEL_DEPOT")) {
            cir.setReturnValue(null); // 专属设施由新阵营及建造名额规则校验。
        }
    }

    @Mixin(value = ModBalance.class, remap = false)
    abstract static class BalanceGate {
        @Inject(method = "buildingPrereq", at = @At("HEAD"), cancellable = true)
        private static void cg$replace(String id, CallbackInfoReturnable<String> cir) {
            if ("entity_walls:research_center".equals(id)) cir.setReturnValue("");
        }
    }
}

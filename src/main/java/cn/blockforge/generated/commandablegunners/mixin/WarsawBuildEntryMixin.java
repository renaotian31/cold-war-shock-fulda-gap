package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.WarsawBuildingItem;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 菜单和网络使用独立条目，实体模板仍与对应的原建筑共用。 */
@Mixin(value = RtsBuildEntry.class, remap = false)
abstract class WarsawBuildEntryMixin {
    @Inject(method = "entityId", at = @At("HEAD"), cancellable = true)
    private void cg$entityId(CallbackInfoReturnable<String> cir) {
        var entry = (RtsBuildEntry)(Object)this;
        switch (entry.name()) {
            case "NATO_RESOURCE_GENERATOR", "WARSAW_RESOURCE_GENERATOR" -> {
                var type = entry.name().startsWith("WARSAW_")
                        ? cn.blockforge.generated.commandablegunners.ResourceGenerator.WARSAW_TYPE
                        : cn.blockforge.generated.commandablegunners.ResourceGenerator.NATO_TYPE;
                cir.setReturnValue(type.getId().toString());
                return;
            }
            case "NATO_FUEL_DEPOT" -> {
                cir.setReturnValue(cn.blockforge.generated.commandablegunners.NatoFuelDepot.TYPE.getId().toString());
                return;
            }
            case "NATO_HELIPAD" -> {
                cir.setReturnValue(Helipad.NATO_TYPE.getId().toString());
                return;
            }
            case "WARSAW_HELIPAD" -> {
                cir.setReturnValue(Helipad.WARSAW_TYPE.getId().toString());
                return;
            }
        }
        var base = WarsawBuildingItem.baseEntry(entry);
        if (base != entry) cir.setReturnValue(base.entityId());
    }

    @Inject(method = "isTownCenter", at = @At("HEAD"), cancellable = true)
    private void cg$commandPost(CallbackInfoReturnable<Boolean> cir) {
        if (((RtsBuildEntry)(Object)this).name().equals("WARSAW_COMMAND_POST")) cir.setReturnValue(true);
    }
}

package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.NatoBuildOptions;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "cn.blockforge.generated.entity_walls.client.VanillaBuildPlacement", remap = false)
abstract class NatoBuildMenuMixin {
    @Inject(method = "begin", at = @At("HEAD"), cancellable = true)
    private static void cg$requireBuilding(RtsBuildEntry entry, CallbackInfo ci) {
        if (NatoBuildOptions.preventPlacement(entry)) ci.cancel();
    }
}

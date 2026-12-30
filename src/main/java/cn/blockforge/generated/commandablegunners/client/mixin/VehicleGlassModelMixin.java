package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.HumveeGlass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

@Pseudo
@Mixin(targets = {
        "com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener",
        "com.atsuishio.superbwarfare.resource.model.VehicleLODModelReloadListener"
}, remap = false)
abstract class VehicleGlassModelMixin {
    @ModifyArg(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At(value = "INVOKE", target = "Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakerOptions;withPreservedBoneRegexes(Ljava/util/Set;)Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakerOptions;"),
            index = 0)
    private Set<String> commandableGunners$preserveCabinGlass(Set<String> original) {
        // 静态窗面不能合并进机身，否则无法在驾驶员之后单独画玻璃。
        Set<String> preserved = new HashSet<>(original);
        preserved.add("^" + Pattern.quote(HumveeGlass.BONE) + "$");
        return preserved;
    }
}

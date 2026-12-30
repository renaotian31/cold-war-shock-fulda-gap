package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.CommandPostProduction;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WallEntity.class, remap = false)
abstract class NatoBarracksRallyMixin {
    @Inject(method = "rallyPoint", at = @At("RETURN"), cancellable = true)
    private void cg$defaultRally(CallbackInfoReturnable<BlockPos> cir) {
        WallEntity wall = (WallEntity)(Object)this;
        if (NatoCommandSite.matches(wall)) {
            var rally = cir.getReturnValue();
            // 旧版建成时将建筑锚点写成默认值，其他已有集结点照旧保留。
            if (rally == null || rally.equals(wall.blockPosition())) cir.setReturnValue(CommandPostProduction.rally(wall));
            return;
        }
        if (cir.getReturnValue() != null) return;
        var kind = NatoBuildingCollision.kind(wall);
        if (kind == NatoBuildingCollision.Kind.BARRACKS) {
            cir.setReturnValue(cn.blockforge.generated.commandablegunners.NatoBarracks.rally(wall));
        } else if (kind == NatoBuildingCollision.Kind.FACTORY) {
            cir.setReturnValue(NatoFactory.rally(wall));
        }
    }
}

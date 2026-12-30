package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.entity_walls.BarracksEntity;
import cn.blockforge.generated.entity_walls.StableEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 完工实体和升级界面共用等级名称，不改写玩家自定义名称。 */
@Mixin(value = {StableEntity.class, BarracksEntity.class}, remap = false)
abstract class WarsawTierNameMixin {
    @Inject(method = "tierLevelName", at = @At("HEAD"), cancellable = true)
    private void cg$warsawName(int tier, CallbackInfoReturnable<Component> cir) {
        var building = (WallEntity)(Object)this;
        if (!WarsawBuilding.isWarsaw(building)) return;
        String path = building instanceof StableEntity ? "warsaw_vehicle_factory" : "warsaw_barracks";
        var name = Component.translatable("item.commandable_gunners." + path);
        if (tier > 0) name.append(Component.translatable("message.commandable_gunners.building_tier", tier));
        cir.setReturnValue(name);
    }
}

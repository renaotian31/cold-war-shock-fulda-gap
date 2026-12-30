package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.BuildingRoster;
import cn.blockforge.generated.entity_walls.ModNetwork;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ModNetwork.class, remap = false)
abstract class BuildingRosterNetworkMixin {
    // 远处建筑只传编号和坐标，所以发给客户端的必须是阵营分组编号。
    @Redirect(method = "lambda$sendRtsRosterTo$142", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/WallEntity;m_6095_()Lnet/minecraft/world/entity/EntityType;"))
    private static EntityType<?> cg$rosterType(WallEntity site) {
        return BuildingRoster.type(site);
    }
}

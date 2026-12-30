package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.BuildingRoster;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.client.RtsProductionBar;
import java.util.Set;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = RtsProductionBar.class, remap = false)
abstract class BuildingRosterMixin {
    // 图标分组和点击选中的建筑使用同一个编号。
    @Redirect(method = {"scan", "handleClick"}, at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/WallEntity;m_6095_()Lnet/minecraft/world/entity/EntityType;"))
    private static EntityType<?> cg$rosterType(WallEntity site) {
        return BuildingRoster.type(site);
    }

    // 仅修改总览图标查询，不替换建造菜单和施工流程使用的实体编号。
    @Redirect(method = "entryOf", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/RtsBuildEntry;entityId()Ljava/lang/String;"))
    private static String cg$iconEntryId(RtsBuildEntry entry) {
        return BuildingRoster.idForEntry(entry);
    }

    @Redirect(method = "onRoster", at = @At(value = "INVOKE",
            target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z"))
    private static boolean cg$isCapital(Set<?> capitals, Object id) {
        return capitals.contains(id) || BuildingRoster.isWarsawCapital(id);
    }
}

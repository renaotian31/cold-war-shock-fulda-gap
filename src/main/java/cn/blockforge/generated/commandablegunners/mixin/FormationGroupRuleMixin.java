package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.FormationRules;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.network.packets.FormationGroupUpdatePacket;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import ydmsama.hundred_years_war.main.utils.FormationTypes;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

@Mixin(value = FormationGroupUpdatePacket.class, remap = false)
abstract class FormationGroupRuleMixin {
    @Shadow @Final private List<UUID> entityIds;
    @Shadow @Final private UUID formationGroupId;
    @Shadow @Final private String formationType;

    // 在改写队伍编号前检查，解散指令不受限制。
    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static void cg$validate(ServerPlayer player, FormationGroupUpdatePacket packet, CallbackInfo ci) {
        var data = (FormationGroupRuleMixin) (Object) packet;
        if (data.formationGroupId == null || !FormationTypes.isActive(data.formationType)) return;
        var units = new ArrayList<BaseCombatEntity>();
        for (var id : data.entityIds) {
            if (SelectionSystem.getEntityByUUIDWithinRadius(player, id, 200) instanceof BaseCombatEntity unit
                    && ServerRelationHelper.hasControlOver(player, unit)) units.add(unit);
        }
        if (!FormationRules.allows(units)) ci.cancel();
    }
}

package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.GroundFacing;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.network.packets.FormationFacingUpdatePacket;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;

import java.util.List;

@Mixin(value = FormationFacingUpdatePacket.class, remap = false)
abstract class GroundFacingMixin {
    @Shadow @Final private Vec3 targetPosition;
    @Shadow @Final private Float facingYaw;
    @Shadow @Final private boolean queueMode;

    @Redirect(method = "handlePacket", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/selection/SelectionSystem$Selection;getEntities()Ljava/util/List;"))
    private static List<BaseCombatEntity> cg$faceVehicles(SelectionSystem.Selection selection, ServerPlayer player,
                                                          FormationFacingUpdatePacket packet) {
        var data = (GroundFacingMixin) (Object) packet;
        return GroundFacing.split(player, selection.getEntities(), data.targetPosition, data.facingYaw, data.queueMode);
    }
}

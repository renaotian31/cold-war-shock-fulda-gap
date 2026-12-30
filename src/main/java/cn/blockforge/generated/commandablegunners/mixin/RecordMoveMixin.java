package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.RtsOrders;
import cn.blockforge.generated.commandablegunners.EngineerUnit;
import cn.blockforge.generated.entity_walls.BuilderWorkManager;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ydmsama.hundred_years_war.main.network.packets.MoveCommandPacket;
import ydmsama.hundred_years_war.main.utils.BlockTargetingHelper;

@Mixin(value = MoveCommandPacket.class, remap = false)
abstract class RecordMoveMixin {
    @Shadow @Final private HitResult hitResult;
    @Shadow @Final private boolean queueMode;

    @Inject(method = "handlePacket", at = @At(value = "INVOKE", target =
            "Lydmsama/hundred_years_war/main/entity/pathing/MarchFormationManager;moveSelected(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/List;Lnet/minecraft/core/BlockPos;ZZLjava/util/function/Consumer;)Ljava/util/List;"))
    private static void cg$stopBuildingBeforeMove(ServerPlayer player, MoveCommandPacket packet, CallbackInfo ci) {
        if (((RecordMoveMixin)(Object)packet).queueMode) return;
        for (var unit : SelectionSystem.getSelection(player).getEntities()) {
            if (unit instanceof EngineerUnit engineer && player.getUUID().equals(engineer.getOwnerUUID())) {
                BuilderWorkManager.cancelJob(engineer);
            }
        }
    }

    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static void commandableGunners$record(ServerPlayer player, MoveCommandPacket packet, CallbackInfo ci) {
        var move = (RecordMoveMixin) (Object) packet;
        if (player != null && move.hitResult instanceof BlockHitResult hit
                && RtsOrders.interceptMove(player, BlockTargetingHelper.resolveCommandTargetPos(player.serverLevel(), hit),
                hit, move.queueMode, () -> MoveCommandPacket.handlePacket(player, packet))) ci.cancel();
    }
}

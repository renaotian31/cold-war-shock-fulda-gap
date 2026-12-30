package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.AirportClearPacket;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoBuildingProgress;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import cn.blockforge.generated.entity_walls.client.VanillaBuildPlacement;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 两种建造视角分别读取它们实际使用的放置点。不占用未预览机场时的 X 键。 */
@Mixin(value = KeyboardHandler.class, priority = 1600, remap = false)
abstract class AirportClearKeyMixin {
    @Inject(method = {"m_90893_(JIIII)V", "keyPress(JIIII)V"}, at = @At("HEAD"), cancellable = true)
    private void cg$clearAirport(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        if (key != GLFW.GLFW_KEY_X || action != GLFW.GLFW_PRESS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null || mc.getWindow().getWindow() != window) return;
        BlockPos cell;
        int turns;
        if (RtsBuildClientEvents.isPlacementActive()
                && RtsBuildClientEvents.selectedWallItem() == RtsBuildEntry.ARCHERY_RANGE.wallItem()) {
            cell = RtsBuildClientEvents.selectedTargetCell();
            turns = RtsBuildClientEvents.placementQuarterTurns();
        } else if (VanillaBuildPlacement.pending() == RtsBuildEntry.ARCHERY_RANGE
                && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            cell = WallItem.previewCell(mc.level, mc.player, mc.hitResult);
            turns = VanillaBuildPlacement.quarterTurns();
        } else if ((mods & GLFW.GLFW_MOD_SHIFT) != 0 && RtsBuildClientEvents.isRtsActive()
                && !RtsBuildClientEvents.isPlacementActive() && !VanillaBuildPlacement.isActive()) {
            var site = RtsBuildClientEvents.selectedMouseBuilding();
            if (site == null || NatoBuildingCollision.kind(site) != NatoBuildingCollision.Kind.AIRPORT) return;
            new AirportClearPacket(site.blockPosition(), 0, site.getId()).send();
            ci.cancel();
            return;
        } else return;
        if (NatoBuildingProgress.airportConstructionLocked(RtsBuildEntry.ARCHERY_RANGE)) return;
        if (cell != null) new AirportClearPacket(cell, turns, -1).send();
        ci.cancel();
    }
}

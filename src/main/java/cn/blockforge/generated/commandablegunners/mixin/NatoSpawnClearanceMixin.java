package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cn.blockforge.generated.entity_walls.ProductionBirthGuard", remap = false)
abstract class NatoSpawnClearanceMixin {
    @Inject(method = "isFreeAt", at = @At("HEAD"), cancellable = true)
    private static void cg$checkAboveFloor(ServerLevel level, Vec3 feet, int height, CallbackInfoReturnable<Boolean> cir) {
        BlockPos pos = BlockPos.containing(feet);
        if (!level.hasChunkAt(pos) || !NatoBuildingCollision.isCell(level.getBlockState(pos))) return;
        // 原判断要求脚下整格无碰撞。模型使用薄地板，应只检查士兵站立的空间。
        AABB body = new AABB(feet.x - .30, feet.y + 1.0E-5, feet.z - .30,
                feet.x + .30, feet.y + height, feet.z + .30);
        cir.setReturnValue(!level.getBlockCollisions(null, body).iterator().hasNext());
    }
}

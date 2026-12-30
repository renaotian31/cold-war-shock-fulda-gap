package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原队列在放置失败时保留订单，20 刻后重试。只禁止工厂把被占用的中心点改到别处。 */
@Mixin(targets = "cn.blockforge.generated.entity_walls.UnitBirthPipeline", remap = false)
abstract class NatoFactoryPlacementMixin {
    @Inject(method = "placeFieldUnit", at = @At("RETURN"), cancellable = true)
    private static void cg$requireCenter(ServerLevel level, Mob unit, Vec3 requested, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || requested == null) return;
        BlockPos feet = BlockPos.containing(requested);
        boolean nato = NatoBuildingCollision.Kind.FACTORY.isCell(level.getBlockState(feet))
                && requested.distanceToSqr(NatoFactory.spawn(feet.west(7))) < 1.0E-8;
        // 华约车辆由工厂直接交付，不经过步兵落点修正。
        if (!nato) return;
        if (unit.position().distanceToSqr(requested) > 1.0E-8
                || !level.getEntitiesOfClass(VehicleEntity.class, unit.getBoundingBox(), VehicleEntity::isAlive).isEmpty()) {
            cir.setReturnValue(false);
        }
    }
}

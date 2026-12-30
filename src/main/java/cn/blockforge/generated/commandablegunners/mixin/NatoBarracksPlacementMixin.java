package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.NatoBarracks;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import net.minecraft.world.entity.LivingEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "cn.blockforge.generated.entity_walls.UnitBirthPipeline", remap = false)
abstract class NatoBarracksPlacementMixin {
    @Inject(method = "prepare", at = @At("RETURN"), cancellable = true)
    private static void cg$placeRecruit(ServerLevel level, WallEntity site, EntityType<?> type, String owner,
            UUID ownerId, int tier, Vec3 requested, Vec3 direction, boolean retry, CallbackInfoReturnable<Entity> cir) {
        if (!(cir.getReturnValue() instanceof Mob mob) || site == null || requested == null
                || !NatoBuildingCollision.isNatoBarracks(site)) return;
        for (int lane = 0; lane < NatoBarracks.CAPACITY; lane++) {
            if (requested.distanceToSqr(NatoBarracks.spawn(site, lane)) > 1.0E-8) continue;
            // 原安全检查把薄地板也算作整格阻挡；华约用实际站立体积重新检查红框。
            if (WarsawBuilding.isWarsaw(site)) mob.setPos(requested.x, requested.y, requested.z);
            var box = mob.getBoundingBox();
            if (mob.position().distanceToSqr(requested) > 1.0E-8 || !level.hasChunkAt(mob.blockPosition())
                    || level.getBlockCollisions(mob, box).iterator().hasNext()
                    || !level.getEntitiesOfClass(LivingEntity.class, box,
                            other -> !(other instanceof WallEntity) && other.isAlive() && !other.isSpectator()).isEmpty()) {
                mob.discard();
                cir.setReturnValue(null);
            } else {
                NatoBarracks.prepare(mob, site, lane);
            }
            return;
        }
    }
}

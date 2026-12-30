package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.client.NatoBuildingSelection;
import cn.blockforge.generated.commandablegunners.client.VehicleRayPick;
import cn.blockforge.generated.entity_walls.CastleWallEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import cn.blockforge.generated.entity_walls.client.RtsTowerCommandClientEvents;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ydmsama.hundred_years_war.client.navy.NavyShipSelection;

@Mixin(value = CastleWallEntity.class, remap = false)
abstract class NatoSelectionMixin {
    @Inject(method = "selectionBox", at = @At("HEAD"), cancellable = true)
    private void cg$selectionBox(CallbackInfoReturnable<AABB> cir) {
        Entity site = (Entity)(Object)this;
        var model = NatoBuildingSelection.of(site);
        if (model != null) cir.setReturnValue(model.box(site));
    }

    @Mixin(value = WallItem.class, remap = false)
    abstract static class Preview {
        @Inject(method = "previewBox(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/phys/AABB;",
                at = @At("RETURN"), cancellable = true)
        private void cg$preview(Player player, BlockPos target, int turns, CallbackInfoReturnable<AABB> cir) {
            if (player.level().isClientSide && target != null && cir.getReturnValue() != null)
                cir.setReturnValue(NatoBuildingSelection.preview((WallItem)(Object)this, target, cir.getReturnValue()));
        }

        @Inject(method = "previewBox(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/AABB;",
                at = @At("RETURN"), cancellable = true)
        private void cg$heldPreview(Level level, Player player, BlockPos target, CallbackInfoReturnable<AABB> cir) {
            if (level.isClientSide && target != null && cir.getReturnValue() != null)
                cir.setReturnValue(NatoBuildingSelection.preview((WallItem)(Object)this, target, cir.getReturnValue()));
        }
    }

    @Mixin(value = RtsTowerCommandClientEvents.class, remap = false)
    abstract static class Ring {
        @Redirect(method = "drawEntityRing", at = @At(value = "INVOKE",
                target = "Lcn/blockforge/generated/entity_walls/WallEntity;modelBox()Lnet/minecraft/world/phys/AABB;"))
        private static AABB cg$outline(WallEntity site) {
            var model = NatoBuildingSelection.of(site);
            return model == null ? site.modelBox() : model.box(site);
        }
    }

    @Mixin(value = RtsBuildClientEvents.class, remap = false)
    abstract static class Mouse {
        @Shadow private static EntityHitResult pickEntityAlongRay(Minecraft mc, Vec3 start, Vec3 end,
                Predicate<Entity> filter, float padding, boolean building) { throw new AssertionError(); }

        // 旧实体框和蓝图下方的地基不能再替代可见模型。其它建筑仍走原来的补点逻辑。
        @ModifyVariable(method = "pickBuildingOwningBlock", at = @At("HEAD"), argsOnly = true, ordinal = 0)
        private static Predicate<Entity> cg$skipLegacyFoundation(Predicate<Entity> filter) {
            return filter.and(e -> NatoBuildingSelection.of(e) == null);
        }

        @Redirect(method = "mouseEntityHit(Ljava/util/function/Predicate;FDDDZ)Lnet/minecraft/world/phys/EntityHitResult;",
                at = @At(value = "INVOKE", target = "Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents;pickEntityAlongRay(Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ljava/util/function/Predicate;FZ)Lnet/minecraft/world/phys/EntityHitResult;"))
        private static EntityHitResult cg$pick(Minecraft mc, Vec3 start, Vec3 end, Predicate<Entity> filter,
                float padding, boolean building, Predicate<Entity> original, float radius, double minimum,
                double dx, double dy, boolean allowInside) {
            var other = pickEntityAlongRay(mc, start, end, filter.and(e -> NatoBuildingSelection.of(e) == null),
                    padding, building);
            if (filter == VehicleRayPick.DISMISS) {
                var hull = VehicleRayPick.nearest(mc, start, other == null ? end : other.getLocation(), null);
                return hull == null ? other : new EntityHitResult(hull);
            }
            // 不使用偏移鼠标的补点和第二遍放大范围，否则点击屋顶上方仍会被吸附。
            if (dx != 0 || dy != 0 || minimum > 0) return other;
            return NatoBuildingSelection.pick(mc.level, start, end, filter, other);
        }
    }

    // 自由镜头的普通实体也经由这个工具类进行点选和拖框取样。
    @Mixin(value = NavyShipSelection.class, remap = false)
    abstract static class Camera {
        @Inject(method = "bounds(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/world/phys/AABB;",
                at = @At("HEAD"), cancellable = true)
        private static void cg$bounds(Entity site, float partial, CallbackInfoReturnable<AABB> cir) {
            var model = NatoBuildingSelection.of(site);
            if (model != null) cir.setReturnValue(model.box(site));
        }

        @Inject(method = "clip", at = @At("HEAD"), cancellable = true)
        private static void cg$clip(Entity site, Vec3 start, Vec3 end, float partial, double padding,
                                    CallbackInfoReturnable<Optional<Vec3>> cir) {
            var model = NatoBuildingSelection.of(site);
            if (model != null) cir.setReturnValue(model.clip(site, start, end));
        }

        @Inject(method = "candidates", at = @At("RETURN"))
        private static void cg$includeDistantParts(Level level, Entity except, AABB area,
                                                   CallbackInfoReturnable<List<Entity>> cir) {
            if (!(level instanceof ClientLevel client)) return;
            List<Entity> candidates = cir.getReturnValue();
            for (Entity site : client.entitiesForRendering()) {
                var model = NatoBuildingSelection.of(site);
                if (model != null && site != except && model.box(site).intersects(area)
                        && !candidates.contains(site)) candidates.add(site);
            }
        }
    }
}

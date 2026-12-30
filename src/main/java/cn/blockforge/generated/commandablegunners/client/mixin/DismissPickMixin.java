package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.client.VehicleRayPick;
import cn.blockforge.generated.entity_walls.ModNetwork;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import cn.blockforge.generated.entity_walls.client.RtsTowerCommandClientEvents;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RtsTowerCommandClientEvents.class, remap = false)
abstract class DismissPickMixin {
    @Shadow private static int skillAimMode;
    @Shadow private static int skillAimSourceId;

    // 在原左键已经排除面板点击之后取点。右键取消、其他技能和其他建筑都沿用原逻辑。
    @Inject(method = "processMousePress", at = @At(value = "INVOKE", target =
            "Lcn/blockforge/generated/entity_walls/client/RtsBuildClientEvents;selectedMouseLivingUnit()Lnet/minecraft/world/entity/Entity;"), cancellable = true)
    private static void cg$dismissTarget(Minecraft mc, int button, CallbackInfoReturnable<Boolean> cir) {
        if (skillAimMode != 2 || mc.level == null) return;
        Entity source = mc.level.getEntity(skillAimSourceId);
        if (source == null || !NatoCommandSite.matches(source)) return;
        var hit = Mouse.cg$dismissHit(VehicleRayPick.DISMISS, 0.35F, 0);
        if (hit != null) {
            ModNetwork.sendTownCenterSkill(skillAimSourceId, 1, hit.getEntity().getId());
            RtsTowerCommandClientEvents.clearSkillAim();
        }
        cir.setReturnValue(true);
    }

    @Mixin(value = RtsBuildClientEvents.class, remap = false)
    public interface Mouse {
        @Invoker("mouseEntityHit")
        static EntityHitResult cg$dismissHit(Predicate<Entity> filter, float padding, double minimum) {
            throw new AssertionError();
        }
    }
}

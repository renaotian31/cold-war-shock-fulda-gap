package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import cn.blockforge.generated.commandablegunners.MachineGunner;
import cn.blockforge.generated.commandablegunners.SovietSniper;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import ydmsama.hundred_years_war.main.utils.TaczIntegration;

import java.lang.reflect.Method;
import java.util.Optional;

/** 直接采样当前枪包的第三人称持枪动作，使用独立模型和动画层，不碰实际士兵的状态。 */
public final class PreviewGunPose {
    private static ItemStack m16 = ItemStack.EMPTY;
    private static boolean reported;

    private PreviewGunPose() {}

    public static ItemStack animationGun(LivingEntity unit) {
        ItemStack held = unit.getMainHandItem();
        boolean substitute = unit instanceof MachineGunner && MachineGunner.isM60Stack(held)
                || unit instanceof SovietSniper && SovietSniper.hasPso(held)
                || unit instanceof LauncherGunner launcher && launcher.launcherRaised();
        if (!substitute) return held;
        if (m16.isEmpty()) m16 = TaczIntegration.createGunItemStack("tacz:m16a4", 30, true);
        return m16.isEmpty() ? held : m16;
    }

    static void apply(HumanoidModel<?> model, PoseStack pose, LivingEntity unit, boolean crouch) {
        SoldierMotion.previewAim(model, crouch, unit.getMainArm());
        try {
            Assets.apply(model, pose, animationGun(unit), crouch);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            SoldierMotion.previewAim(model, crouch, unit.getMainArm());
            if (!reported) {
                reported = true;
                LogUtils.getLogger().warn("掩体虚影未能读取 TaCZ 第三人称持枪动画，将使用基础持枪姿势", failure);
            }
        }
    }

    private static final class Assets {
    private static void apply(HumanoidModel<?> model, PoseStack pose, ItemStack gun, boolean crouch)
            throws ReflectiveOperationException {
        if (!TaczIntegration.isGunItem(gun)) return;
        var api = Class.forName("com.tacz.guns.api.TimelessAPI");
        Object display = ((Optional<?>) api.getMethod("getGunDisplay", ItemStack.class).invoke(null, gun)).orElse(null);
        if (display == null) return;
        var asset = (ResourceLocation) display.getClass().getMethod("getPlayerAnimator3rd").invoke(display);
        if (asset == null) return;
        var manager = Class.forName("com.tacz.guns.compat.playeranimator.animation.PlayerAnimatorAssetManager");
        Object instance = manager.getMethod("get").invoke(null);
        Method get = manager.getDeclaredMethod("getAnimations", ResourceLocation.class, String.class);
        get.setAccessible(true);
        KeyframeAnimation lower = clip(instance, get, asset, crouch ? "crouch_lower" : "hold_lower");
        KeyframeAnimation upper = clip(instance, get, asset, "aim_upper");
        if (upper == null) upper = clip(instance, get, asset, "hold_upper");
        if (upper == null) return;
        var layers = new AnimationStack();
        if (lower != null) layers.addAnimLayer(93, settled(lower));
        layers.addAnimLayer(94, settled(upper));
        var animator = new AnimationApplier(layers);
        animator.setTickDelta(0);
        animator.updatePart("head", model.head);
        animator.updatePart("torso", model.body);
        animator.updatePart("rightArm", model.rightArm);
        animator.updatePart("leftArm", model.leftArm);
        animator.updatePart("rightLeg", model.rightLeg);
        animator.updatePart("leftLeg", model.leftLeg);
        model.hat.copyFrom(model.head);
        // 与士兵原本的动画绘制一样，body 是整个模型的根变换，torso 才是躯干关节。
        Vec3f offset = animator.get3DTransform("body", TransformType.POSITION, Vec3f.ZERO);
        Vec3f rotation = animator.get3DTransform("body", TransformType.ROTATION, Vec3f.ZERO);
        pose.translate(offset.getX(), offset.getY() + .7F, offset.getZ());
        pose.mulPose(Axis.ZP.rotation(rotation.getZ()));
        pose.mulPose(Axis.YP.rotation(rotation.getY()));
        pose.mulPose(Axis.XP.rotation(rotation.getX()));
        pose.translate(0, -.7, 0);
    }

    private static KeyframeAnimation clip(Object manager, Method get, ResourceLocation asset, String name)
            throws ReflectiveOperationException {
        Object value = ((Optional<?>) get.invoke(manager, asset, name)).orElse(null);
        return value instanceof KeyframeAnimation animation ? animation : null;
    }

    private static KeyframeAnimationPlayer settled(KeyframeAnimation clip) {
        int tick = clip.isInfinite ? Math.max(clip.returnToTick, clip.beginTick) : clip.endTick;
        return new KeyframeAnimationPlayer(clip, tick);
    }
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.LauncherGunner;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix4f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/** Visceral 的物理矩阵只在当前尸体的绘制期间有效，不能在下一帧或另一个兵身上复用。 */
final class CorpsePose {
    private static Access access = connect();
    private static final class Access {
        final Field corpse, applied, entity, rig, info, model, actual;
        final Method write, afterSetup;
        Access() throws ReflectiveOperationException {
            String pkg = "dev.tomer.visceral.client.";
            Class<?> state = Class.forName(pkg + "RenderState");
            corpse = state.getField("corpse");
            applied = state.getField("poseApplied");
            entity = corpse.getType().getField("entity");
            rig = corpse.getType().getField("rig");
            info = rig.getType().getField("info");
            model = info.getType().getField("model");
            actual = Class.forName(pkg + "CorpseRenderer").getDeclaredField("POSE_ACTUAL");
            actual.setAccessible(true);
            write = Class.forName(pkg + "PoseMath").getMethod("writeFields", ModelPart.class, Matrix4f.class);
            afterSetup = Class.forName(pkg + "PoseHooks").getMethod("afterSetupAnim", LivingEntity.class,
                    net.minecraft.client.model.EntityModel.class, PoseStack.class);
        }
    }

    private static Access connect() {
        if (!ModList.get().isLoaded("visceral")) return null;
        try { return new Access(); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LogUtils.getLogger().warn("Visceral pose bridge unavailable; using normal joint poses", e);
            return null;
        }
    }

    static HumanoidModel<?> current(LivingEntity wearer) {
        if (access == null) return null;
        try {
            Object corpse = access.corpse.get(null);
            if (corpse == null || wearer != null && access.entity.get(corpse) != wearer) return null;
            Object rig = access.rig.get(corpse);
            if (rig != null && access.model.get(access.info.get(rig)) instanceof HumanoidModel<?> model
                    && model instanceof SoldierModel) return model;
        } catch (ReflectiveOperationException | RuntimeException e) { disable(e); }
        return null;
    }

    // 在持枪动画之后锁定六个关节。写回原部件，后续枪械层、护甲层与伤口仍使用同一组对象。
    static boolean apply(HumanoidModel<?> model, ModelPart[] parts, PoseStack stack) {
        if (current(null) != model) return false;
        try {
            // 有些动画渲染路径会绕过原版 setupAnim 后的回调。只在该次绘制还未求姿时补一次。
            if (!access.applied.getBoolean(null)) {
                Object unit = access.entity.get(access.corpse.get(null));
                access.afterSetup.invoke(null, unit, model, stack);
                if (!access.applied.getBoolean(null)) return false;
            }
            Map<?, ?> poses = (Map<?, ?>) access.actual.get(null);
            if (!poses.containsKey(model.body)) return false;
            Matrix4f inverse = new Matrix4f(stack.last().pose()).invert();
            Matrix4f local = new Matrix4f();
            for (ModelPart part : parts) {
                if (poses.get(part) instanceof Matrix4f transform && inverse.mul(transform, local).isFinite())
                    access.write.invoke(null, part, local);
            }
            model.hat.copyFrom(model.head);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) { disable(e); }
        return false;
    }

    // 伤口等绘制路径有时不经过普通关节采集。使用本次求姿的实际矩阵，
    // 它已含镜头和父关节变换，不能再乘一次当前护甲层的变换。
    static boolean attach(HumanoidModel<?> model, ModelPart anchor, PoseStack stack) {
        if (current(null) != model) return false;
        try {
            if (!access.applied.getBoolean(null)) return false;
            Map<?, ?> poses = (Map<?, ?>) access.actual.get(null);
            if (!(poses.get(anchor) instanceof Matrix4f matrix) || !matrix.isFinite()
                    || Math.abs(matrix.determinant3x3()) < 1e-8F) return false;
            stack.last().pose().set(matrix);
            matrix.normal(stack.last().normal());
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) { disable(e); }
        return false;
    }

    /** 只处理真正缺失的尸体部位，不把受击倒地和起身动画当成死亡。 */
    static FallenArmor.Drop loose(HumanoidModel<?> model, ModelPart anchor, net.minecraft.world.entity.EquipmentSlot slot) {
        if (current(null) != model) return null;
        try {
            Object corpse = access.corpse.get(null);
            return FallenArmor.resolve(corpse, (LivingEntity) access.entity.get(corpse), anchor, slot);
        } catch (ReflectiveOperationException | RuntimeException e) {
            FallenArmor.disable(e);
            return null;
        }
    }

    static FallenArmor.Drop looseLauncher(LauncherGunner unit, HumanoidModel<?> model) {
        if (current(unit) != model) return null;
        try {
            return FallenArmor.launcher(access.corpse.get(null), unit, model.body, unit.blastKilled());
        } catch (ReflectiveOperationException | RuntimeException e) {
            FallenArmor.disable(e);
            return null;
        }
    }

    private static void disable(Exception e) {
        access = null;
        LogUtils.getLogger().warn("Could not read Visceral soldier poses", e);
    }
}

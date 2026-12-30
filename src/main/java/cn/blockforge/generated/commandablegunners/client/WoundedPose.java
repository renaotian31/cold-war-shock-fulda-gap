package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix4f;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;

/** Visceral 会隐藏原来的关节，稍后用受伤部位自己的世界矩阵另画一遍。 */
final class WoundedPose {
    private static Access access = connect();

    private static final class Access {
        final Field entity, damage, visible, parts, world, seen, frame, view;

        Access() throws ReflectiveOperationException {
            String pkg = "dev.tomer.visceral.client.";
            Class<?> voxels = Class.forName(pkg + "VoxelDamage");
            Class<?> part = Class.forName(pkg + "VoxelDamage$PartState");
            Class<?> state = Class.forName(pkg + "RenderState");
            entity = field(voxels, "voxeledEntity");
            damage = field(voxels, "voxeledDamage");
            visible = field(voxels, "VOXELED");
            parts = field(damage.getType(), "parts");
            world = field(part, "world");
            seen = field(part, "seenFrame");
            frame = state.getField("frame");
            view = state.getField("view");
        }

        private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
            Field result = type.getDeclaredField(name);
            result.setAccessible(true);
            return result;
        }
    }

    private static Access connect() {
        if (!ModList.get().isLoaded("visceral")) return null;
        try { return new Access(); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            LogUtils.getLogger().warn("Visceral wound poses not available; using uniform poses", error);
            return null;
        }
    }

    static int capture(LivingEntity unit, ModelPart[] bones, PoseStack.Pose[] snapshots) {
        if (access == null) return 0;
        int mask = 0;
        try {
            if (access.entity.get(null) != unit) return 0;
            Object damage = access.damage.get(null);
            if (damage == null) return 0;
            Map<?, ?> states = (Map<?, ?>) access.parts.get(damage);
            Set<?> visible = (Set<?>) access.visible.get(null);
            long frame = access.frame.getLong(null);
            Matrix4f view = (Matrix4f) access.view.get(null);
            for (int i = 0; i < bones.length; i++) {
                if (!visible.contains(bones[i])) continue;
                Object state = states.get(bones[i]);
                if (state == null || access.seen.getLong(state) != frame) continue;
                // world 已经相对相机，并且包含受击、倒地和关节旋转。只补视图变换，
                // 不再叠加持枪动作、原身体变换或第二次相机平移。
                Matrix4f world = (Matrix4f) access.world.get(state);
                Matrix4f pose = view.mul(world, new Matrix4f());
                if (!pose.isFinite() || Math.abs(pose.determinant3x3()) < 1e-8F) continue;
                snapshots[i].pose().set(pose);
                pose.normal(snapshots[i].normal());
                mask |= 1 << i;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            access = null;
            LogUtils.getLogger().warn("Could not align soldier armor to Visceral wound", error);
        }
        return mask;
    }
}

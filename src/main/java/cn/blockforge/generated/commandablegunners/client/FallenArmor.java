package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** 沿用尸体自身的装备绘制，不额外生成物品。弱引用保证尸体消失后不再保留落点。 */
final class FallenArmor {
    private static final Map<Object, EnumMap<EquipmentSlot, Drop>> drops = new WeakHashMap<>();
    private static final Map<Object, Drop> launchers = new WeakHashMap<>();
    private static Access access;
    private static boolean disabled;

    private static final class Access {
        final Field view, camera, hidden, down, position, rig, bindings;
        final Method mainBody, boundBody;
        Access(Class<?> type) throws ReflectiveOperationException {
            Class<?> state = Class.forName("dev.tomer.visceral.client.RenderState");
            view = state.getField("view");
            camera = state.getField("cam");
            hidden = type.getField("hiddenParts");
            down = type.getField("knockdown");
            rig = type.getField("rig");
            bindings = rig.getType().getField("bindings");
            boundBody = Class.forName(rig.getType().getName() + "$Binding").getMethod("body");
            mainBody = type.getMethod("mainBody");
            position = mainBody.getReturnType().getField("pos");
        }
    }

    static void disable(Exception e) {
        if (!disabled) LogUtils.getLogger().warn("Could not place loose soldier armor", e);
        disabled = true;
    }

    // 每件装备按实际网格底面贴地，包含腿包等加权面，避免各款盔甲使用同一固定高度。
    record Bounds(float cx, float cy, float bottom) {
        static Bounds measure(byte[][] meshes) {
            Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
            Vector3f v = new Vector3f();
            for (int i = 0; i < meshes.length; i++) {
                byte[] data = meshes[i];
                int stride = i == 0 ? 10 : 11;
                for (int face = 0; face < data.length; face += 3 + stride * 4) {
                    for (int j = 0; j < 4; j++) {
                        int k = face + 3 + j * stride;
                        v.set((short) QuadMesh.word(data, k), (short) QuadMesh.word(data, k + 2),
                                (short) QuadMesh.word(data, k + 4)).div(16384F);
                        min.min(v);
                        max.max(v);
                    }
                }
            }
            return min.isFinite() ? new Bounds((min.x + max.x) * .5F, (min.y + max.y) * .5F, max.z)
                    : new Bounds(0, 0, 0);
        }
    }

    static Drop resolve(Object corpse, LivingEntity unit, ModelPart anchor, EquipmentSlot slot)
            throws ReflectiveOperationException {
        if (disabled) return null;
        if (access == null) access = new Access(corpse.getClass());
        var pieces = drops.get(corpse);
        // 只认 Visceral 对这具尸体、这个部位的明确移除记录。绘制层临时隐藏、
        // 漏采关节或物理暂停都不是部位消失。每次先确认，再复用旧落点。
        if (access.down.getBoolean(corpse) || !((Set<?>) access.hidden.get(corpse)).contains(anchor)) {
            if (pieces != null) {
                pieces.remove(slot);
                if (pieces.isEmpty()) drops.remove(corpse);
            }
            return null;
        }
        if (pieces != null && pieces.containsKey(slot)) return pieces.get(slot);
        Object rig = access.rig.get(corpse);
        Object binding = rig == null ? null : ((Map<?, ?>)access.bindings.get(rig)).get(anchor);
        Object body = binding == null ? null : access.boundBody.invoke(binding);
        Vec3 origin = corpseOrigin(corpse, unit);
        float yaw = (unit.getUUID().hashCode() & 255) * (float)(Math.PI / 128);
        double side = slot == EquipmentSlot.HEAD ? 1.05 : slot == EquipmentSlot.LEGS ? -.98 : 0;
        // 头部和躯干已分开时，从头盔自己的位置往下落，而不是跳回躯干旁边。
        if (slot == EquipmentSlot.HEAD && body != null && access.position.get(body) instanceof Vector3d head && head.isFinite()) {
            double dx = head.x - origin.x, dz = head.z - origin.z;
            if (dx * dx + dz * dz > 1.1) {
                origin = new Vec3(head.x, head.y, head.z);
                side = 0;
            }
        }
        Vec3 start = origin.add(Math.cos(yaw) * side, 0, -Math.sin(yaw) * side);
        Drop drop = new Drop(start, yaw, time(unit), unit.level().getMinBuildHeight() - 2);
        drop.ground(unit);
        drops.computeIfAbsent(corpse, key -> new EnumMap<>(EquipmentSlot.class)).put(slot, drop);
        return drop;
    }

    static Drop launcher(Object corpse, LivingEntity unit, ModelPart torso, boolean blastKilled)
            throws ReflectiveOperationException {
        if (disabled) return null;
        if (access == null) access = new Access(corpse.getClass());
        if (access.down.getBoolean(corpse)) return null;
        // 爆炸死亡主动松脱；躯干消失的旧尸体也不能再把武器挂在原来的动画坐标上。
        if (!blastKilled && !((Set<?>) access.hidden.get(corpse)).contains(torso)) return null;
        Drop existing = launchers.get(corpse);
        if (existing != null) return existing;
        float yaw = (unit.getUUID().hashCode() & 255) * (float)(Math.PI / 128);
        Vec3 root = corpseOrigin(corpse, unit);
        Vec3 start = root.add(Math.cos(yaw) * .6, 0, -Math.sin(yaw) * .6);
        if (unit.level().clip(new ClipContext(root, start, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, unit)).getType() != HitResult.Type.MISS) start = root;
        Drop drop = new Drop(start, yaw, time(unit), unit.level().getMinBuildHeight() - 2);
        drop.ground(unit);
        launchers.put(corpse, drop);
        return drop;
    }

    private static Vec3 corpseOrigin(Object corpse, LivingEntity unit) throws ReflectiveOperationException {
        Object root = access.mainBody.invoke(corpse);
        if (root != null && access.position.get(root) instanceof Vector3d p && p.isFinite()) return new Vec3(p.x, p.y, p.z);
        return unit.position().add(0, .85, 0);
    }

    private static double time(LivingEntity unit) {
        return unit.level().getGameTime() + (double)Minecraft.getInstance().getFrameTime();
    }

    static final class Drop {
        private final Vec3 start;
        private final float yaw;
        private final double born;
        private double floor;
        private long checked;
        Drop(Vec3 start, float yaw, double born, double floor) {
            this.start = start;
            this.yaw = yaw;
            this.born = born;
            this.floor = floor;
        }

        void ground(LivingEntity unit) {
            checked = unit.level().getGameTime();
            var end = new Vec3(start.x, unit.level().getMinBuildHeight() - 2, start.z);
            var hit = unit.level().clip(new ClipContext(start.add(0, .32, 0), end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, unit));
            floor = hit.getType() == HitResult.Type.MISS ? end.y : hit.getLocation().y;
        }

        boolean place(PoseStack stack, Bounds size) {
            var matrix = atLandingSite(stack);
            if (matrix == null) return false;
            matrix.rotateX((float)Math.PI * .5F).translate(-size.cx, -size.cy, -size.bottom);
            matrix.normal(stack.last().normal());
            return matrix.isFinite();
        }

        boolean placeLauncher(PoseStack stack, float size, float centerX, float bottomY, float centerZ) {
            var matrix = atLandingSite(stack);
            if (matrix == null) return false;
            matrix.scale(size).translate(-centerX, -bottomY, -centerZ);
            matrix.normal(stack.last().normal());
            return matrix.isFinite();
        }

        private Matrix4f atLandingSite(PoseStack stack) {
            var mc = Minecraft.getInstance();
            if (mc.level == null || disabled) return null;
            try {
                if (mc.player != null && mc.level.getGameTime() - checked >= 20) ground(mc.player);
                double ticks = Math.max(0, mc.level.getGameTime() + (double)mc.getFrameTime() - born);
                double y = Math.max(floor, start.y - .04 * ticks * ticks);
                if (y < mc.level.getMinBuildHeight() - 1) return null;
                Vector3d cam = (Vector3d)access.camera.get(null);
                Matrix4f view = (Matrix4f)access.view.get(null);
                return stack.last().pose().set(view)
                        .translate((float)(start.x - cam.x), (float)(y - cam.y + .008), (float)(start.z - cam.z))
                        .rotateY(yaw);
            } catch (ReflectiveOperationException | RuntimeException e) {
                disable(e);
                return null;
            }
        }
    }
}

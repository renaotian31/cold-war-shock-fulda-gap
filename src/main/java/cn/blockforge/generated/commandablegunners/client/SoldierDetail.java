package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** 按实际镜头和上一帧的士兵绘制量分档，不扫描世界，不限制单位本身的可见距离。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class SoldierDetail {
    private static int visible, newcomers;
    private static boolean crowded, packed;
    private static int near = 9, far = 32, shadowRange = 48;
    private static int nearLimit = 4, mediumLimit = 16;
    private static Nearest previous = new Nearest(), next = new Nearest();
    private static boolean initialized;
    private static Oculus oculus;

    private SoldierDetail() {}

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        if (Minecraft.getInstance().level == null) {
            visible = previous.size = next.size = 0;
            packed = crowded = false;
            return;
        }
        if (!initialized) {
            oculus = connect();
            initialized = true;
        }
        // 退出阈值低于进入阈值，避免队伍在屏幕边缘时来回切档。
        crowded = visible >= (crowded ? 12 : 18);
        packed = visible >= (packed ? 36 : 48);
        visible = 0;
        boolean shaders = oculus != null && oculus.query(oculus.enabled);
        near = packed ? 4 : crowded ? 6 : shaders ? 7 : 9;
        far = packed ? 12 : crowded ? 18 : shaders ? 24 : 32;
        shadowRange = packed ? 24 : crowded ? 32 : 48;
        nearLimit = packed ? 1 : crowded || shaders ? 2 : 4;
        mediumLimit = packed ? 6 : crowded || shaders ? 10 : 16;
        Nearest scratch = previous;
        previous = next;
        next = scratch;
        next.size = newcomers = 0;
    }

    static boolean skipShadow(LivingEntity unit, double x, double y, double z) {
        return shadowPass() && unit.distanceToSqr(x, y, z) > shadowRange * shadowRange;
    }

    /** 每个士兵只选一次，头盔、背心、腰包共用；投影不计入主画面人数。 */
    static int level(LivingEntity unit) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        if (unit.level() != mc.level || !camera.isInitialized()) return 0;
        var eye = camera.getPosition();
        double distance = unit.distanceToSqr(eye.x, eye.y - unit.getBbHeight() * .5, eye.z);
        if (shadowPass()) return !crowded && distance < 4 * 4 ? 2 : 3;
        var projection = RenderSystem.getProjectionMatrix();
        if (projection.m33() != 0) return 0; // 背包等正交预览
        visible++;
        // 镜头放大时让目标恢复细节；按 70 度常规视野折算。
        double zoom = Math.max(1, Math.abs(projection.m11()) * 0.7002);
        double effective = distance / (zoom * zoom);
        if (effective >= far * far) return 3;
        // 上一帧的距离排名决定本帧的名额，避免一大群人同时贴近就全开近景。
        // 新进入画面的士兵先用空余名额，下一帧按距离排，不依赖实体的绘制顺序。
        int id = unit.getId();
        int rank = previous.index(id);
        boolean known = rank < previous.size;
        if (!known) rank += newcomers++;
        // 给已入选的士兵少量距离余量，减少并肩移动时的细节闪动。
        double priority = known && rank < nearLimit ? .90 : known && rank < mediumLimit ? .96 : 1;
        next.offer(id, effective * priority);
        if (rank >= mediumLimit) return 3;
        return rank < nearLimit && effective < near * near ? 1 : 2;
    }

    /** 固定容量，仅收集本来就要画的士兵；不保存实体引用，不额外查询场景。 */
    private static final class Nearest {
        private final int[] ids = new int[16];
        private final double[] scores = new double[ids.length];
        private int size;

        int index(int id) {
            for (int i = 0; i < size; i++) if (ids[i] == id) return i;
            return size;
        }

        void offer(int id, double score) {
            if (size == ids.length && score > scores[size - 1]) return;
            if (index(id) < size) return;
            int at = size;
            while (at > 0 && (score < scores[at - 1] || score == scores[at - 1] && id < ids[at - 1])) {
                if (at < ids.length) {
                    ids[at] = ids[at - 1];
                    scores[at] = scores[at - 1];
                }
                at--;
            }
            if (at == ids.length) return;
            ids[at] = id;
            scores[at] = score;
            if (size < ids.length) size++;
        }
    }

    private static boolean shadowPass() {
        return oculus != null && oculus.query(oculus.shadow);
    }

    // 只绑定 Oculus 的公开接口。开关光影包不需重启，也不把 Oculus 变成必装依赖。
    private static Oculus connect() {
        if (!ModList.get().isLoaded("oculus")) return null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            var lookup = MethodHandles.lookup();
            var type = MethodType.methodType(boolean.class);
            return new Oculus(lookup.findVirtual(api, "isShaderPackInUse", type).bindTo(instance),
                    lookup.findVirtual(api, "isRenderingShadowPass", type).bindTo(instance));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LogUtils.getLogger().warn("Oculus API unavailable; using regular soldier detail", e);
            return null;
        }
    }

    private record Oculus(MethodHandle enabled, MethodHandle shadow) {
        boolean query(MethodHandle method) {
            try {
                return (boolean) method.invokeExact();
            } catch (Throwable e) {
                if (e instanceof Error error && !(e instanceof LinkageError)) throw error;
                oculus = null;
                LogUtils.getLogger().warn("Oculus query failed; using regular soldier detail", e);
                return false;
            }
        }
    }
}

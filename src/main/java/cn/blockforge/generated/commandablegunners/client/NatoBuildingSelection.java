package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.Helipad;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoCommandSite;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.commandablegunners.WarsawBuildingItem;
import cn.blockforge.generated.entity_walls.CastleWallEntity;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Intersectiond;
import org.joml.Vector3d;
import ydmsama.hundred_years_war.client.navy.NavyShipSelection;

/** 只用于客户端选择；不改建筑的实体碰撞、建造占地或寻路。 */
public final class NatoBuildingSelection {
    private static final Map<String, NatoBuildingSelection> MODELS = new HashMap<>();
    private final Vector3d[] body;
    private final Vector3d[][] doors;
    private final AABB localBox;

    static NatoBuildingSelection register(String path, float scale, byte[] mesh, byte[][] animation) {
        var selection = new NatoBuildingSelection(scale, mesh, animation);
        MODELS.put(path, selection);
        return selection;
    }

    public static NatoBuildingSelection of(Entity entity) {
        if (!entity.level().isClientSide) return null;
        if (Helipad.matches(entity)) return HelipadVisual.SELECTION;
        return entity instanceof CastleWallEntity ? MODELS.get(WarsawBuilding.modelPath(entity)) : null;
    }

    public static AABB preview(net.minecraft.world.item.Item item, BlockPos target, AABB oldBox) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        String path;
        if (item instanceof WarsawBuildingItem warsaw) path = warsaw.modelPath();
        else if (id.getNamespace().equals("entity_walls")) path = id.getPath();
        else return oldBox;
        var model = MODELS.get(path);
        if (model == null) return oldBox;
        Vec3 center = oldBox.getCenter();
        return model.localBox.move(BlockPos.containing(center.x, target.getY(), center.z));
    }

    private NatoBuildingSelection(float scale, byte[] mesh, byte[][] animation) {
        Vector3d low = new Vector3d(Double.POSITIVE_INFINITY);
        Vector3d high = new Vector3d(Double.NEGATIVE_INFINITY);
        body = vertices(mesh, scale, low, high);
        doors = new Vector3d[animation == null ? 0 : animation.length][];
        for (int i = 0; i < doors.length; i++) doors[i] = vertices(animation[i], scale, low, high);
        localBox = new AABB(low.x, low.y, low.z, high.x, high.y, high.z);
    }

    // 与绘制共用网格、缩放和方块底面中心；模型固定朝向，不跟随旧实体的朝向旋转。
    private static Vector3d[] vertices(byte[] mesh, float scale, Vector3d low, Vector3d high) {
        double unit = QuadMesh.COORD * scale;
        var points = new Vector3d[mesh.length / QuadMesh.QUAD_BYTES * 4];
        int index = 0;
        for (int face = 0; face < mesh.length; face += QuadMesh.QUAD_BYTES) {
            for (int i = face + 3; i < face + QuadMesh.QUAD_BYTES; i += 10) {
                var p = new Vector3d(0.5 + (short) QuadMesh.word(mesh, i) * unit,
                        (short) QuadMesh.word(mesh, i + 2) * unit,
                        0.5 + (short) QuadMesh.word(mesh, i + 4) * unit);
                low.min(p);
                high.max(p);
                points[index++] = p;
            }
        }
        return points;
    }

    private static BlockPos modelAnchor(Entity site) {
        return Helipad.matches(site) ? Helipad.baseAnchor(site) : site.blockPosition();
    }

    public AABB box(Entity site) {
        return localBox.move(modelAnchor(site));
    }

    // 外框仅用于快速排除；逐面检测，否则跑道上方会有一整片塔台高度的透明墙。
    public Optional<Vec3> clip(Entity site, Vec3 start, Vec3 end) {
        BlockPos anchor = modelAnchor(site);
        Vec3 from = start.subtract(anchor.getX(), anchor.getY(), anchor.getZ());
        Vec3 delta = end.subtract(start);
        AABB bounds = localBox.inflate(1.0E-6);
        if (!bounds.contains(from) && bounds.clip(from, from.add(delta)).isEmpty()) return Optional.empty();
        Vector3d origin = new Vector3d(from.x, from.y, from.z);
        Vector3d direction = new Vector3d(delta.x, delta.y, delta.z);
        double t = nearest(body, origin, direction, Double.POSITIVE_INFINITY);
        if (doors.length > 0) t = nearest(doors[NatoFactory.doorFrame(site, doors.length)], origin, direction, t);
        return t <= 1.00000001 ? Optional.of(start.lerp(end, Math.min(1, t))) : Optional.empty();
    }

    private static double nearest(Vector3d[] points, Vector3d origin, Vector3d direction, double best) {
        for (int i = 0; i < points.length; i += 4) {
            for (int j = 1; j <= 2; j++) {
                double t = Intersectiond.intersectRayTriangle(origin, direction,
                        points[i], points[i + j], points[i + j + 1], 1.0E-10);
                if (t >= 0 && t < best) best = t;
            }
        }
        return best;
    }

    public static Optional<Vec3> clipAttackTarget(Entity entity, Vec3 start, Vec3 end, float partial, double padding) {
        if (!(entity instanceof WallEntity wall)) return NavyShipSelection.clip(entity, start, end, partial, padding);
        var player = Minecraft.getInstance().player;
        if (player == null || !wall.isAlive()) return Optional.empty();
        // 百年战争的实体阵营筛选不认识建筑的归属；这里用建筑模组同步给客户端的数据。
        var faction = FactionTags.dataOfAt(wall.level(), wall);
        if (faction.isSameFaction(player.getGameProfile().getName()) || player.isAlliedTo(wall)) return Optional.empty();

        // 不给建筑放大点选范围，也不把镜头位于旧碰撞框内当作命中。
        var hit = NavyShipSelection.clip(wall, start, end, partial, 0);
        if (hit.isEmpty() || hit.get().distanceToSqr(start) <= 1.0E-8) return Optional.empty();
        // 自由镜头先找实体、后找地面，必须排除被地面或其他建筑挡住的目标。
        var cover = wall.level().clip(new ClipContext(start, hit.get(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (cover.getType() == HitResult.Type.MISS || cover.getLocation().distanceToSqr(hit.get()) <= 1.0E-8) return hit;
        if (wall instanceof CastleWallEntity castle && castle.ownsStructureBlock(cover.getBlockPos())) {
            return Optional.of(cover.getLocation());
        }
        return Optional.empty();
    }

    public static EntityHitResult pick(ClientLevel level, Vec3 start, Vec3 end, Predicate<Entity> filter,
                                       EntityHitResult previous) {
        // 原有空间查询只查旧实体附近，点跑道北端时根本找不到南侧的机场实体。
        double best = previous == null ? Double.POSITIVE_INFINITY : start.distanceToSqr(previous.getLocation());
        for (Entity entity : level.entitiesForRendering()) {
            var model = of(entity);
            if (model == null || !filter.test(entity)) continue;
            Vec3 hit = model.clip(entity, start, end).orElse(null);
            // 方块碰撞按 1/64 格取整，可能比可见面略早截断射线。只接受本建筑真实的结构块。
            if (hit == null && model.box(entity).inflate(1.0 / 64).contains(end)) {
                BlockPos pos = BlockPos.containing(end.add(end.subtract(start).normalize().scale(1.0E-5)));
                var state = level.getBlockState(pos);
                if (entity instanceof CastleWallEntity castle && (NatoBuildingCollision.isCell(state)
                        || NatoCommandSite.isCell(state) || Helipad.isCell(state))
                        && castle.ownsStructureBlock(pos)) hit = end;
            }
            if (hit != null && start.distanceToSqr(hit) < best) {
                best = start.distanceToSqr(hit);
                previous = new EntityHitResult(entity, hit);
            }
        }
        return previous;
    }
}

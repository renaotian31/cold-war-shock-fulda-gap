package cn.blockforge.generated.commandablegunners.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Vector3f;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 将制服原有的顶点和纹理坐标装进原版关节，让 Visceral 能读取它实际看到的表面。 */
final class UnitModelParts {
    private static final String[] JOINTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
    private static Access access;

    private UnitModelParts() {}

    static ModelPart withUniform(ModelPart original, byte[][] batches) throws ReflectiveOperationException {
        if (access == null) access = new Access();
        Map<String, ModelPart> children = new HashMap<>();
        for (int i = 0; i < JOINTS.length; i++) {
            String name = JOINTS[i];
            children.put(name, withPose(original.getChild(name), bake(batches[i]), Map.of()));
        }
        // HumanoidModel 要求有帽层；制服网格已经包含完整的头部外观。
        children.put("hat", withPose(original.getChild("hat"), List.of(), Map.of()));
        return withPose(original, List.of(), children);
    }

    private static ModelPart withPose(ModelPart original, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
        ModelPart part = new ModelPart(cubes, children);
        part.setInitialPose(original.getInitialPose());
        part.copyFrom(original);
        part.visible = original.visible;
        part.skipDraw = original.skipDraw;
        return part;
    }

    private static List<ModelPart.Cube> bake(byte[] batch) throws ReflectiveOperationException {
        List<ModelPart.Cube> result = new ArrayList<>();
        for (int start = 0; start < batch.length;) {
            // 完整六面的部分保持在同一个方块里；开放面或三角网格保持原来的面。
            int count = isClosedBox(batch, start) ? 6 : 1;
            Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
            Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
            for (int face = 0; face < count; face++) {
                for (int corner = 0; corner < 4; corner++) {
                    Vector3f point = position(batch, vertexOffset(start, face, corner));
                    min.min(point);
                    max.max(point);
                }
            }
            var cube = new ModelPart.Cube(0, 0, min.x, min.y, min.z, max.x - min.x, max.y - min.y,
                    max.z - min.z, 0, 0, 0, false, 1, 1,
                    count == 6 ? EnumSet.allOf(Direction.class) : Set.of(Direction.NORTH));
            Object polygons = access.polygons.get(cube);
            for (int face = 0; face < count; face++) {
                Object polygon = Array.get(polygons, face);
                Object vertices = access.vertices.get(polygon);
                int offset = start + face * QuadMesh.QUAD_BYTES;
                ((Vector3f) access.normal.get(polygon)).set(batch[offset] / 127F,
                        batch[offset + 1] / 127F, batch[offset + 2] / 127F);
                for (int corner = 0; corner < 4; corner++) {
                    int index = vertexOffset(start, face, corner);
                    Vector3f point = position(batch, index);
                    Array.set(vertices, corner, access.vertex.newInstance(point.x, point.y, point.z,
                            QuadMesh.word(batch, index + 6) / 65535F, QuadMesh.word(batch, index + 8) / 65535F));
                }
            }
            result.add(cube);
            start += count * QuadMesh.QUAD_BYTES;
        }
        return result;
    }

    private static boolean isClosedBox(byte[] batch, int start) {
        if (batch.length - start < 6 * QuadMesh.QUAD_BYTES) return false;
        Map<Long, Integer> corners = new HashMap<>(8);
        for (int face = 0; face < 6; face++) {
            long[] keys = new long[4];
            for (int corner = 0; corner < 4; corner++) {
                int index = vertexOffset(start, face, corner);
                long key = ((long) QuadMesh.word(batch, index) << 32)
                        | ((long) QuadMesh.word(batch, index + 2) << 16) | QuadMesh.word(batch, index + 4);
                for (int before = 0; before < corner; before++) if (keys[before] == key) return false;
                keys[corner] = key;
                if (corners.merge(key, 1, Integer::sum) > 3 || corners.size() > 8) return false;
            }
        }
        return corners.size() == 8;
    }

    private static int vertexOffset(int start, int face, int corner) {
        return start + face * QuadMesh.QUAD_BYTES + 3 + corner * 10;
    }

    private static Vector3f position(byte[] batch, int at) {
        // 原版 Cube 使用像素坐标，QuadMesh.draw 则直接用格为单位。
        return new Vector3f((short) QuadMesh.word(batch, at) / 1024F,
                (short) QuadMesh.word(batch, at + 2) / 1024F, (short) QuadMesh.word(batch, at + 4) / 1024F);
    }

    private static final class Access {
        final Field polygons = ObfuscationReflectionHelper.findField(ModelPart.Cube.class, "f_104341_");
        final Field vertices;
        final Field normal;
        final Constructor<?> vertex;

        Access() throws NoSuchMethodException {
            Class<?> polygon = polygons.getType().getComponentType();
            vertices = ObfuscationReflectionHelper.findField(polygon, "f_104359_");
            normal = ObfuscationReflectionHelper.findField(polygon, "f_104360_");
            vertex = vertices.getType().getComponentType().getDeclaredConstructor(
                    float.class, float.class, float.class, float.class, float.class);
            vertex.setAccessible(true);
        }
    }
}

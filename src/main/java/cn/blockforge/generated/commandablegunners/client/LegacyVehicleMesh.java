package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 旧版 GeckoLib 只读取兼容骨骼，面片由这里转换成它能绘制的四顶点结构。 */
final class LegacyVehicleMesh {
    // 不使用零尺寸，否则 GeckoLib 会按平面方块修正法线。
    private static final Vec3 MESH_SIZE = new Vec3(1, 1, 1);
    private final ResourceLocation skeletonId;
    private final ResourceLocation meshId;
    private BakedGeoModel attached;

    LegacyVehicleMesh(String vehicle) {
        skeletonId = new ResourceLocation(GeneratedMod.MOD_ID, "geo/" + vehicle + ".geo.json");
        meshId = new ResourceLocation(GeneratedMod.MOD_ID, "models/bedrock/vehicle/" + vehicle + ".geo.json");
    }

    BakedGeoModel attach(ResourceLocation id, BakedGeoModel skeleton) {
        // 资源重载会换一份骨骼；每份只挂载一次，不在每帧重复读文件。
        if (!skeletonId.equals(id) || attached == skeleton) return skeleton;
        Map<String, GeoCube> meshes = readMeshes();
        for (GeoBone root : skeleton.topLevelBones()) attach(root, meshes);
        attached = skeleton;
        return skeleton;
    }

    private static void attach(GeoBone bone, Map<String, GeoCube> meshes) {
        GeoCube mesh = meshes.get(bone.getName());
        if (mesh != null) bone.getCubes().add(mesh);
        for (GeoBone child : bone.getChildBones()) attach(child, meshes);
    }

    private Map<String, GeoCube> readMeshes() {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(meshId)) {
            JsonObject geometry = JsonParser.parseReader(reader).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            JsonObject description = geometry.getAsJsonObject("description");
            float width = description.get("texture_width").getAsFloat();
            float height = description.get("texture_height").getAsFloat();
            Map<String, GeoCube> meshes = new HashMap<>();
            for (var entry : geometry.getAsJsonArray("bones")) {
                JsonObject bone = entry.getAsJsonObject();
                JsonObject mesh = bone.getAsJsonObject("poly_mesh");
                if (mesh != null) meshes.put(bone.get("name").getAsString(), bake(mesh, width, height));
            }
            return meshes;
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取载具网格 " + meshId, ex);
        }
    }

    private static GeoCube bake(JsonObject mesh, float width, float height) {
        JsonArray positions = mesh.getAsJsonArray("positions");
        JsonArray uvs = mesh.getAsJsonArray("uvs");
        boolean normalized = mesh.has("normalized_uvs") && mesh.get("normalized_uvs").getAsBoolean();
        List<GeoQuad> quads = new ArrayList<>();
        for (var entry : mesh.getAsJsonArray("polys")) {
            JsonArray poly = entry.getAsJsonArray();
            GeoVertex[] vertices = new GeoVertex[poly.size()];
            for (int i = 0; i < vertices.length; i++) {
                JsonArray index = poly.get(i).getAsJsonArray();
                JsonArray pos = positions.get(index.get(0).getAsInt()).getAsJsonArray();
                JsonArray uv = uvs.get(index.get(2).getAsInt()).getAsJsonArray();
                float u = uv.get(0).getAsFloat() / (normalized ? 1 : width);
                float v = 1 - uv.get(1).getAsFloat() / (normalized ? 1 : height);
                var point = new Vector3f(-pos.get(0).getAsFloat() / 16, pos.get(1).getAsFloat() / 16,
                        pos.get(2).getAsFloat() / 16);
                vertices[i] = new GeoVertex(point, u, v);
            }
            // 与新版用同一条对角线拆面，保留斜面形状与贴图插值。
            for (int i = 1; i + 1 < vertices.length; i++) {
                GeoVertex a = vertices[0], b = vertices[i], c = vertices[i + 1];
                Vector3f normal = new Vector3f(b.position()).sub(a.position())
                        .cross(new Vector3f(c.position()).sub(a.position()));
                if (normal.lengthSquared() == 0) continue;
                // 最后一个顶点重复，使以四边形提交的第二个三角形自然退化。
                quads.add(new GeoQuad(new GeoVertex[]{a, b, c, c}, normal.normalize(), Direction.UP));
            }
        }
        return new GeoCube(quads.toArray(GeoQuad[]::new), Vec3.ZERO, Vec3.ZERO, MESH_SIZE, 0, false);
    }
}

package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.M113Entity;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.IOException;

/** 按上传模型的 80 个节片轴心闭合插值，两版渲染器共用。 */
final class M113Track {
    static final float DISTANCE = 2;
    private static final ResourceLocation PATH = new ResourceLocation(GeneratedMod.MOD_ID,
            "models/bedrock/vehicle/m113.track.json");
    private final float[][] links = new float[M113Entity.TRACK_LINKS][3];

    M113Track() {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(PATH)) {
            var path = JsonParser.parseReader(reader).getAsJsonArray();
            if (path.size() != links.length) throw new IllegalStateException("M113 履带节片数量不符");
            for (int i = 0; i < links.length; i++) {
                var link = path.get(i).getAsJsonArray();
                for (int j = 0; j < 3; j++) links[i][j] = link.get(j).getAsFloat();
            }
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取 M113 履带路径", ex);
        }
    }

    float moveY(float phase) { return sample(phase, 0); }
    float moveZ(float phase) { return sample(phase, 1); }
    float rotateX(float phase) { return sample(phase, 2); }

    private float sample(float phase, int axis) {
        float link = phase / DISTANCE;
        int whole = Mth.floor(link);
        int index = Math.floorMod(whole, links.length);
        float a = links[index][axis], b = links[(index + 1) % links.length][axis];
        return a + (link - whole) * (axis == 2 ? Mth.wrapDegrees(b - a) : b - a);
    }
}

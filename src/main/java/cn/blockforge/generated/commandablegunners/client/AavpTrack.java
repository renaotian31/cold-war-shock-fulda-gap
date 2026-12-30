package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.ReplacementVehicles;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.IOException;

/** 沿原车两端的弧线循环，供新版渲染器和旧版 GeckoLib 共用。 */
final class AavpTrack {
    static final float DISTANCE = 1;
    private static final int SAMPLES_PER_LINK = 4;
    private static final ResourceLocation PATH = new ResourceLocation(GeneratedMod.MOD_ID,
            "models/bedrock/vehicle/nato_aavp.track.json");
    private final float[][] samples = new float[ReplacementVehicles.AAVP_TRACK_LINKS * SAMPLES_PER_LINK][3];

    AavpTrack() {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(PATH)) {
            var path = JsonParser.parseReader(reader).getAsJsonArray();
            if (path.size() != samples.length) throw new IllegalStateException("AAVP 履带路径长度不符");
            for (int i = 0; i < samples.length; i++) {
                var sample = path.get(i).getAsJsonArray();
                for (int j = 0; j < 3; j++) samples[i][j] = sample.get(j).getAsFloat();
            }
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取 AAVP 履带路径", ex);
        }
    }

    float moveY(float phase) { return sample(phase, 0); }
    float moveZ(float phase) { return sample(phase, 1); }
    float rotateX(float phase) { return sample(phase, 2); }

    private float sample(float phase, int axis) {
        float entry = phase * (SAMPLES_PER_LINK / DISTANCE);
        int whole = Mth.floor(entry);
        int index = Math.floorMod(whole, samples.length);
        float a = samples[index][axis], b = samples[(index + 1) % samples.length][axis];
        return a + (entry - whole) * (axis == 2 ? Mth.wrapDegrees(b - a) : b - a);
    }
}

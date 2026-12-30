package cn.blockforge.generated.commandablegunners;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** 由本模组头盔外形生成的遮挡表，不依赖客户端上传。 */
public final class HelmetCoverage {
    private static final int GRID = 16;
    private static final int FACES = 6;
    private static final Map<String, short[]> HELMETS = load();

    private HelmetCoverage() {}

    public static boolean knows(ResourceLocation item, EquipmentSlot slot, Object region) {
        return item != null && slot == EquipmentSlot.HEAD && region instanceof Enum<?> part
                && part.name().equals("HEAD") && item.getNamespace().equals(GeneratedMod.MOD_ID)
                && HELMETS.containsKey(item.getPath());
    }

    public static boolean covers(ResourceLocation item, int face, float u, float v) {
        if (face < 0 || face >= FACES) return true;
        short[] rows = HELMETS.get(item.getPath());
        return (rows[face * GRID + cell(v)] & (1 << cell(u))) != 0;
    }

    private static int cell(float n) {
        return Math.max(0, Math.min(GRID - 1, (int) ((n + 1) * GRID / 2)));
    }

    private static Map<String, short[]> load() {
        String path = "/assets/commandable_gunners/compat/visceral_helmets.txt";
        try (var stream = HelmetCoverage.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing " + path);
            var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            var helmets = new HashMap<String, short[]>();
            for (String line; (line = reader.readLine()) != null;) {
                String[] fields = line.split(" ");
                if (fields.length != FACES + 1) throw new IOException("Invalid helmet entry: " + line);
                short[] rows = new short[GRID * FACES];
                for (int face = 0; face < FACES; face++) {
                    String hex = fields[face + 1];
                    if (hex.length() != 4 * GRID) throw new IOException("Invalid helmet face: " + fields[0]);
                    for (int y = 0; y < GRID; y++) {
                        rows[face * GRID + y] = (short) Integer.parseInt(hex, 4 * y, 4 * y + 4, 16);
                    }
                }
                helmets.put(fields[0], rows);
            }
            return Map.copyOf(helmets);
        } catch (IOException | NumberFormatException exception) {
            LogUtils.getLogger().warn("Could not load Commandable Gunners helmet coverage", exception);
            return Map.of();
        }
    }
}

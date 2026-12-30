package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.api.event.LoadingJsonEvent;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** 仅在 0.8.9 载入坦克配置时剔除该版本无法识别的新语法。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class TankVersionCompat {
    private TankVersionCompat() {}

    public static boolean legacyRenderer() {
        return ModList.get().getModContainerById("superbwarfare")
                .map(mod -> "0.8.9".equals(mod.getModInfo().getVersion().toString()))
                .orElse(false);
    }

    @SubscribeEvent
    public static void adaptLegacyTankData(LoadingJsonEvent event) {
        String id = event.getId();
        boolean m113 = "commandable_gunners:m113".equals(id);
        String prefix = GeneratedMod.MOD_ID + ":";
        boolean customVehicle = id.startsWith(prefix) && (WarsawGroundVehicles.forPath(id.substring(prefix.length())) != null
                || ReplacementVehicles.forPath(id.substring(prefix.length())) != null);
        if (!m113 && !customVehicle && !"commandable_gunners:m60a3".equals(id)
                && !"commandable_gunners:nato_m1a2".equals(id)
                && !WarsawT80bvmIds.ID.equals(id)) return;
        boolean legacy = legacyRenderer();
        if (!legacy) return;
        JsonObject data = JsonParser.parseString(event.getJsonStr()).getAsJsonObject();
        JsonArray boxes = data.getAsJsonArray("OBB");
        boolean changed = legacy && boxes != null && boxes.asList().removeIf(box -> box.isJsonObject()
                && box.getAsJsonObject().has("Part")
                && "Collision".equals(box.getAsJsonObject().get("Part").getAsString()));
        JsonArray modifiers = data.getAsJsonArray("DamageModifiers");
        if (modifiers != null) {
            // 0.8.9 会把无法解析的公式当成“免疫所有伤害”。只在旧版移除新版表达式。
            changed |= modifiers.asList().removeIf(rule -> rule.isJsonPrimitive()
                    && rule.getAsJsonPrimitive().isString() && rule.getAsString().stripLeading().startsWith("$"));
        }
        // 同一个编号也可能用于客户端模型配置，无需改动不含这些字段的文件。
        if (changed) event.setJsonStr(data.toString());
    }
}

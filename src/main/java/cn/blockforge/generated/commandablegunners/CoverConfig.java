package cn.blockforge.generated.commandablegunners;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class CoverConfig {
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();
    static { B.push("cover"); }
    private static final ForgeConfigSpec.IntValue INTERVAL = B.defineInRange("checkIntervalTicks", 10, 2, 40);
    private static final ForgeConfigSpec.IntValue LENGTH = B.defineInRange("maxLineLength", 16, 2, 32);
    private static final ForgeConfigSpec.IntValue RETRIES = B.defineInRange("reselectionAttempts", 3, 0, 8);
    private static final ForgeConfigSpec.DoubleValue RANGE = B.defineInRange("maxDistance", 64D, 8D, 64D);
    private static final ForgeConfigSpec.DoubleValue SPACING = B.defineInRange("slotSpacing", 1, .8, 2);
    private static final ForgeConfigSpec.DoubleValue LOW = B.defineInRange("crouchHeightThreshold", 1.2, .6, 2.5);
    private static final ForgeConfigSpec.DoubleValue SPEED = B.defineInRange("runSpeed", 1.3, 1, 2);
    private static final ForgeConfigSpec.DoubleValue FIRST = B.defineInRange("firstRowDistance", .7, .5, 1.5);
    private static final ForgeConfigSpec.DoubleValue SECOND = B.defineInRange("secondRowDistance", 1.45, 1.2, 3);
    private static final ForgeConfigSpec.DoubleValue ALPHA = B.defineInRange("ghostOpacity", .42, .1, .85);
    private static final ForgeConfigSpec SPEC = B.pop().build();

    private CoverConfig() {}

    static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SPEC, "commandable-gunners-cover.toml");
    }

    public record Settings(int interval, int length, int retries, double range, double spacing, double low,
                           double speed, double first, double second, float opacity) {}

    public static Settings get() {
        if (!SPEC.isLoaded()) return new Settings(10, 16, 3, 64, 1, 1.2, 1.3, .7, 1.45, .42F);
        return new Settings(INTERVAL.get(), LENGTH.get(), RETRIES.get(), RANGE.get(), SPACING.get(), LOW.get(),
                SPEED.get(), FIRST.get(), Math.max(FIRST.get() + .7, SECOND.get()), ALPHA.get().floatValue());
    }
}

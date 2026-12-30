package cn.blockforge.generated.commandablegunners;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

import java.util.List;

/** 沿用战壕的 Forge 服务端配置，联机时由 Forge 同步给预览端。 */
public final class TrenchConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    private static final ForgeConfigSpec SPEC;
    private static final Decimal MIN_LINEAR = decimal("length.minLinear", 2, 1, 64), MAX_LINEAR = decimal("length.maxLinear", 32, 2, 64);
    private static final Decimal RING_MIN = decimal("length.ringMinRadius", 3, 1, 32), RING_MAX = decimal("length.ringMaxRadius", 16, 3, 32);
    private static final Decimal REACH = decimal("length.maxDistanceFromSquad", 64, 4, 128);
    private static final Decimal THRESHOLD = decimal("drag.thresholdBlocks", 2, .25, 16), SAMPLE = decimal("drag.sampleSpacingBlocks", .5, .125, .5);
    private static final IntegerSetting CLICK = integer("drag.clickTimeoutMs", 250, 0, 3000);
    private static final Decimal ZIG_SEG = decimal("shapes.zigzag.segmentLength", 4, 1, 32), ZIG_ANGLE = decimal("shapes.zigzag.angleDeg", 45, 5, 150);
    private static final Decimal SAW_SEG = decimal("shapes.saw.segmentLength", 3, 1, 32), SAW_ANGLE = decimal("shapes.saw.angleDeg", 90, 5, 150);
    private static final Decimal SQUARE_SEG = decimal("shapes.squares.segmentLength", 6, 1, 32), SQUARE_ANGLE = decimal("shapes.squares.angleDeg", 90, 5, 90);
    private static final Decimal SNAKE_AMP = decimal("shapes.snake.amplitude", 2, 0, 8), SNAKE_WAVE = decimal("shapes.snake.wavelength", 8, 2, 32);
    private static final Decimal TRAVERSE_SPACE = decimal("shapes.traverse.spacing", 6, 2, 32), TRAVERSE_LEN = decimal("shapes.traverse.branchLength", 4, 1, 16);
    private static final Decimal RING_SAMPLE = decimal("shapes.ring.sampleSpacing", 1, .25, 2);
    private static final Color VALID_FILL = color("preview.validFill", 46, 155, 255, 46), VALID_EDGE = color("preview.validEdge", 46, 155, 255, 235);
    private static final Color INVALID_FILL = color("preview.invalidFill", 255, 68, 68, 46), INVALID_EDGE = color("preview.invalidEdge", 255, 68, 68, 235);
    private static final Color TICK = color("preview.tickColor", 255, 255, 255, 200);
    static { SPEC = BUILDER.build(); }

    private TrenchConfig() {}

    static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SPEC, "commandable-gunners-trenches.toml");
    }

    public record Settings(double minLinear, double maxLinear, double ringMinRadius, double ringMaxRadius, double maxDistanceFromSquad,
                           double thresholdBlocks, int clickTimeoutMs, double sampleSpacingBlocks,
                           double zigSegment, double zigAngle, double sawSegment, double sawAngle, double squareSegment, double squareAngle,
                           double snakeAmplitude, double snakeWavelength, double traverseSpacing, double traverseLength, double ringSpacing,
                           int validFill, int validEdge, int invalidFill, int invalidEdge, int tickColor) {}

    public static Settings settings() {
        return new Settings(Math.min(MIN_LINEAR.get(), MAX_LINEAR.get()), MAX_LINEAR.get(), Math.min(RING_MIN.get(), RING_MAX.get()), RING_MAX.get(), REACH.get(),
                THRESHOLD.get(), CLICK.get(), SAMPLE.get(), ZIG_SEG.get(), ZIG_ANGLE.get(), SAW_SEG.get(), SAW_ANGLE.get(),
                SQUARE_SEG.get(), SQUARE_ANGLE.get(), SNAKE_AMP.get(), SNAKE_WAVE.get(), TRAVERSE_SPACE.get(), TRAVERSE_LEN.get(), RING_SAMPLE.get(),
                VALID_FILL.get(), VALID_EDGE.get(), INVALID_FILL.get(), INVALID_EDGE.get(), TICK.get());
    }

    private record Decimal(ForgeConfigSpec.DoubleValue value, double fallback) {
        double get() { return SPEC.isLoaded() ? value.get() : fallback; }
    }
    private record IntegerSetting(ForgeConfigSpec.IntValue value, int fallback) {
        int get() { return SPEC.isLoaded() ? value.get() : fallback; }
    }
    private record Color(ForgeConfigSpec.ConfigValue<List<?>> value, List<Integer> fallback) {
        int get() {
            var list = SPEC.isLoaded() ? value.get() : fallback;
            if (list.size() != 4) list = fallback;
            return (int)list.get(3) << 24 | (int)list.get(0) << 16 | (int)list.get(1) << 8 | (int)list.get(2);
        }
    }
    private static Decimal decimal(String path, double fallback, double min, double max) {
        return new Decimal(BUILDER.defineInRange(path, fallback, min, max), fallback);
    }
    private static IntegerSetting integer(String path, int fallback, int min, int max) {
        return new IntegerSetting(BUILDER.defineInRange(path, fallback, min, max), fallback);
    }
    private static Color color(String path, int r, int g, int b, int a) {
        var fallback = List.of(r, g, b, a);
        return new Color(BUILDER.define(path, fallback, obj -> obj instanceof List<?> list && list.size() == 4
                && list.stream().allMatch(v -> v instanceof Integer i && i >= 0 && i <= 255)), fallback);
    }
}

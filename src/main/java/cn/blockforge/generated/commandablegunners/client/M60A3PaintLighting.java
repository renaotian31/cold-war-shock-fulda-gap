package cn.blockforge.generated.commandablegunners.client;

/** 让 M60A3 大块装甲的明度接近布雷德利，不改变环境光和贴图本身。 */
final class M60A3PaintLighting {
    static final int BODY_COLOR = 210;

    private M60A3PaintLighting() {}

    static int shade(int channel) {
        return (channel * BODY_COLOR + 127) / 255;
    }
}

package cn.blockforge.generated.commandablegunners.client;

import com.mojang.logging.LogUtils;
import net.minecraft.util.Mth;
import net.minecraftforge.fml.loading.FMLPaths;
import ydmsama.hundred_years_war.client.freecam.ui.TextRtsHud;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** 本机的卡片布局。位置按卡片可移动范围的比例保存，换分辨率后也不会出屏。 */
record RtsCardLayout(double x, double y, float scale) {
    static final int WIDTH = 108, HEIGHT = 80;
    static final float MIN_SCALE = .5F, MAX_SCALE = 2.5F;
    private static final int MARGIN = 5;
    private static RtsCardLayout saved;
    private static boolean loaded;

    record Bounds(int x, int y, float scale) {
        int width() { return Mth.ceil(WIDTH * scale); }
        int height() { return Mth.ceil(HEIGHT * scale); }
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width() && my >= y && my < y + height();
        }
    }

    static Bounds bounds(RtsCardLayout layout, int w, int h, boolean avoidOrders) {
        if (layout != null) {
            float s = fittedScale(w, h, layout.scale);
            return new Bounds(MARGIN + (int)Math.round(layout.x * travel(w, WIDTH, s)),
                    MARGIN + (int)Math.round(layout.y * travel(h, HEIGHT, s)), s);
        }
        int bottom = h - MARGIN;
        float s = fittedScale(w, h, 1F);
        if (avoidOrders) {
            int selectionHeight = TextRtsHud.selectionHeight(h);
            int actionHeight = Mth.clamp(h - selectionHeight - 16, 0, 88);
            // 保持左对齐，贴在原指令栏上方；小窗口优先缩小卡片而不是挡住指令。
            bottom = h - actionHeight - 7;
            float gapScale = (bottom - selectionHeight - 8) / (float)HEIGHT;
            s = Math.min(s, Math.max(MIN_SCALE, gapScale));
            s = Math.min(s, Math.max(1, bottom - MARGIN) / (float)HEIGHT);
        }
        return new Bounds(MARGIN, Math.max(MARGIN, bottom - Mth.ceil(HEIGHT * s)), s);
    }

    static RtsCardLayout at(int w, int h, double left, double top, float scale) {
        float s = fittedScale(w, h, scale);
        return new RtsCardLayout(fraction(left, travel(w, WIDTH, s)), fraction(top, travel(h, HEIGHT, s)), scale);
    }

    static float fittedScale(int w, int h, float scale) {
        return Math.min(scale, Math.min(Math.max(1, w - MARGIN * 2) / (float)WIDTH,
                Math.max(1, h - MARGIN * 2) / (float)HEIGHT));
    }

    private static int travel(int size, int panelSize, float scale) {
        return Math.max(0, size - MARGIN * 2 - Mth.ceil(panelSize * scale));
    }

    private static double fraction(double pixel, int travel) {
        return travel == 0 ? 0 : Mth.clamp((pixel - MARGIN) / travel, 0, 1);
    }

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("commandable_gunners-rts-card.properties");
    }

    static RtsCardLayout saved() {
        if (!loaded) {
            loaded = true;
            Path path = configPath();
            if (Files.isRegularFile(path)) {
                try (var reader = Files.newBufferedReader(path)) {
                    var p = new Properties();
                    p.load(reader);
                    if (Boolean.parseBoolean(p.getProperty("custom"))) {
                        double x = Double.parseDouble(p.getProperty("x", "0"));
                        double y = Double.parseDouble(p.getProperty("y", "1"));
                        float scale = Float.parseFloat(p.getProperty("scale", "1"));
                        if (Double.isFinite(x) && Double.isFinite(y) && Float.isFinite(scale))
                            saved = new RtsCardLayout(Mth.clamp(x, 0, 1), Mth.clamp(y, 0, 1), Mth.clamp(scale, MIN_SCALE, MAX_SCALE));
                    }
                } catch (IOException | IllegalArgumentException e) {
                    LogUtils.getLogger().warn("无法读取 RTS 单位卡片布局，使用默认位置", e);
                }
            }
        }
        return saved;
    }

    static boolean save(RtsCardLayout layout) {
        var p = new Properties();
        p.setProperty("custom", Boolean.toString(layout != null));
        if (layout != null) {
            p.setProperty("x", Double.toString(layout.x));
            p.setProperty("y", Double.toString(layout.y));
            p.setProperty("scale", Float.toString(layout.scale));
        }
        try (var writer = Files.newBufferedWriter(configPath())) {
            p.store(writer, "Commandable Gunners RTS unit card");
        } catch (IOException e) {
            LogUtils.getLogger().warn("无法保存 RTS 单位卡片布局", e);
            return false;
        }
        saved = layout;
        loaded = true;
        return true;
    }
}

package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.client.army.ArmyMapAtlasRenderer;
import ydmsama.hundred_years_war.client.army.ArmyMapCache;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** 以百年战争已探索的地形为底，近景每个方块一个像素。只在主线程取已加载的区块。 */
final class TacticalTerrain implements AutoCloseable {
    private static final int SIZE = 128;
    private final ClientLevel world;
    private final ArmyMapAtlasRenderer atlas = new ArmyMapAtlasRenderer();
    private final Map<Long, Page> pages = new HashMap<>();
    private final ArrayDeque<ChunkPos> pending = new ArrayDeque<>();
    private int age, lastX, lastZ;
    private double lastZoom;
    double cx, cz, zoom = 3;
    int width, height;

    TacticalTerrain(ClientLevel world) { this.world = world; }
    int x(double wx) { return (int)Math.round(width * .5 + (wx - cx) * zoom); }
    int y(double wz) { return (int)Math.round(height * .5 + (wz - cz) * zoom); }
    double worldX(double px) { return cx + (px - width * .5) / zoom; }
    double worldZ(double py) { return cz + (py - height * .5) / zoom; }

    void scale(double px, double py, double factor) {
        double wx = worldX(px), wz = worldZ(py);
        zoom = Mth.clamp(zoom * factor, Math.max(.5, Math.max(width, height) / 1536.0), 16);
        cx += wx - worldX(px);
        cz += wz - worldZ(py);
    }

    private static final class Page {
        final int x, z;
        final DynamicTexture image = new DynamicTexture(SIZE, SIZE, true);
        final ResourceLocation id = Minecraft.getInstance().getTextureManager().register("commandable_gunners/terrain", image);
        final boolean[] ready = new boolean[64];
        boolean dirty = true;
        Page(int x, int z) { this.x = x; this.z = z; }
        void release() { Minecraft.getInstance().getTextureManager().release(id); }
    }

    private static long pageKey(ChunkPos c) { return ChunkPos.asLong(c.x >> 3, c.z >> 3); }
    private static int slot(ChunkPos c) { return (c.z & 7) * 8 + (c.x & 7); }

    private void schedule(int centerX, int centerZ) {
        int rx = Math.min(36, Mth.ceil(width / (32 * zoom)) + 1);
        int rz = Math.min(36, Mth.ceil(height / (32 * zoom)) + 1);
        pages.values().removeIf(page -> {
            if (Math.abs((page.x >> 4) + 4 - centerX) <= rx + 5 && Math.abs((page.z >> 4) + 4 - centerZ) <= rz + 5) return false;
            page.release();
            return true;
        });
        var jobs = new ArrayList<ChunkPos>();
        for (int i = -rx; i <= rx; i++) for (int j = -rz; j <= rz; j++) {
            int a = centerX + i, b = centerZ + j;
            if (world.getChunkSource().getChunkNow(a, b) != null) jobs.add(new ChunkPos(a, b));
        }
        jobs.sort(Comparator.comparingInt(c -> {
            Page page = pages.get(pageKey(c));
            int dx = c.x - centerX, dz = c.z - centerZ;
            return dx * dx + dz * dz + (page != null && page.ready[slot(c)] ? 10000 : 0);
        }));
        pending.clear();
        pending.addAll(jobs);
        lastX = centerX;
        lastZ = centerZ;
        lastZoom = zoom;
        age = 0;
    }

    void tick() {
        int a = Mth.floor(cx) >> 4, b = Mth.floor(cz) >> 4;
        if (lastZoom != zoom || Math.abs(a - lastX) > 1 || Math.abs(b - lastZ) > 1 || (++age >= 30 && pending.isEmpty())) schedule(a, b);
        long until = System.nanoTime() + 2_500_000L;
        for (int n = 0; n < 48 && !pending.isEmpty(); n++) {
            ChunkPos c = pending.removeFirst();
            LevelChunk chunk = world.getChunkSource().getChunkNow(c.x, c.z);
            if (chunk != null) sample(chunk, c);
            if (System.nanoTime() >= until) break;
        }
    }

    private void sample(LevelChunk chunk, ChunkPos c) {
        Page page = pages.computeIfAbsent(pageKey(c), ignored -> new Page((c.x >> 3) * SIZE, (c.z >> 3) * SIZE));
        var pixels = page.image.getPixels();
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            int prev = Integer.MIN_VALUE;
            for (int dz = 0; dz < 16; dz++) {
                int x = c.getMinBlockX() + dx, z = c.getMinBlockZ() + dz;
                int h = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, dx, dz);
                int pixel = 0;
                if (h >= world.getMinBuildHeight()) {
                    pos.set(x, h, z);
                    var state = chunk.getBlockState(pos);
                    MapColor map = state.getMapColor(world, pos);
                    int rgb = map == MapColor.WATER ? 0x397AA4 : map == MapColor.GRASS ? 0x86A862
                            : state.is(BlockTags.LEAVES) ? 0x426D4A : map == MapColor.NONE ? 0x77878A : map.col;
                    int light = prev == Integer.MIN_VALUE ? 214 : 214 + Mth.clamp(h - prev, -3, 2) * 19;
                    int r = (rgb >> 16) * light / 255, g = ((rgb >> 8) & 255) * light / 255, b = (rgb & 255) * light / 255;
                    pixel = 0xff000000 | b << 16 | g << 8 | r;
                    prev = h;
                }
                int u = x - page.x, v = z - page.z;
                if (pixels.getPixelRGBA(u, v) != pixel) {
                    pixels.setPixelRGBA(u, v, pixel);
                    page.dirty = true;
                }
            }
        }
        page.ready[slot(c)] = true;
    }

    BlockHitResult ground(int x, int z) {
        var chunk = world.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return null;
        int h = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
        for (int y = h; y >= world.getMinBuildHeight() && y >= h - 40; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            var block = chunk.getBlockState(pos);
            if (block.is(BlockTags.LEAVES) || block.isAir()) continue;
            var shape = block.getCollisionShape(world, pos);
            if (shape.isEmpty() && block.getFluidState().isEmpty()) continue;
            double top = shape.isEmpty() ? 1 : shape.max(Direction.Axis.Y);
            return new BlockHitResult(Vec3.atBottomCenterOf(pos).add(0, top, 0), Direction.UP, pos, false);
        }
        return null;
    }

    void draw(GuiGraphics g) {
        g.fill(0, 0, width, height, 0xff14252d);
        var cache = ArmyMapCache.active();
        if (cache != null) {
            String dim = world.dimension().location().toString();
            double w = width / zoom, h = height / zoom;
            int lod = zoom >= 1 ? 2 : 4;
            atlas.render(g, cache, cache.view(dim, lod, cx, cz, w, h), lod, dim, cx, cz, w, h, this::x, this::y);
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (Page page : pages.values()) {
            int left = x(page.x), top = y(page.z), right = x(page.x + SIZE), bottom = y(page.z + SIZE);
            if (left >= width || right <= 0 || top >= height || bottom <= 0) continue;
            if (page.dirty) { page.image.upload(); page.dirty = false; }
            g.blit(page.id, left, top, right - left, bottom - top, 0f, 0f, SIZE, SIZE, SIZE, SIZE);
        }
        RenderSystem.disableBlend();
        g.fill(0, 0, width, height, 0x28051c2c);
        int grid = grid();
        for (int i = Math.floorDiv(Mth.floor(worldX(0)), grid) * grid; i < worldX(width); i += grid)
            g.fill(x(i), 0, x(i) + 1, height, 0x2396cde2);
        for (int i = Math.floorDiv(Mth.floor(worldZ(0)), grid) * grid; i < worldZ(height); i += grid)
            g.fill(0, y(i), width, y(i) + 1, 0x2396cde2);
    }

    int grid() { return zoom < 1 ? 128 : zoom < 2 ? 64 : zoom < 4 ? 32 : zoom < 8 ? 16 : 8; }

    @Override public void close() {
        atlas.close();
        pages.values().forEach(Page::release);
        pages.clear();
    }
}

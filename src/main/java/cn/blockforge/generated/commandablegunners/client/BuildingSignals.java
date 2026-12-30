package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.BuildingBanner;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;

/** 单独绘制旗布与饰条，不染建筑主体，也不改变行走碰撞。 */
final class BuildingSignals {
    private static final String MODELS = "/assets/commandable_gunners/models/building/";
    private static final ResourceLocation TEXTURE = new ResourceLocation(GeneratedMod.MOD_ID, "textures/building/building_flag.png");
    private static final RenderType SOLID = RenderType.entityCutoutNoCull(TEXTURE);
    private static final RenderType GHOST = RenderType.entityTranslucent(TEXTURE);
    private static final byte[][] FLAG = loadFlag();
    private static final Map<String, Mount> MOUNTS = loadMounts();
    private static final float[] NATO = {0.92F, 0.68F, 0.32F};
    private static final float[] WARSAW = {0.76F, 0.29F, 0.26F};

    private final byte[] original;
    private final byte[] neutral;
    private final byte[] painted;
    final Mount mount;

    BuildingSignals(String asset, byte[] original) {
        this.original = original;
        mount = MOUNTS.get(asset);
        try (var raw = local(asset + ".signals")) {
            if (raw == null) {
                neutral = original;
                painted = null;
                return;
            }
            var in = new DataInputStream(raw);
            int count = in.readUnsignedShort();
            boolean[] replace = new boolean[original.length / QuadMesh.QUAD_BYTES];
            if (count > replace.length) throw new IOException("Too many colored faces");
            for (int i = 0; i < count; i++) {
                int index = in.readUnsignedShort();
                if (index >= replace.length || replace[index]) throw new IOException("Invalid colored face index " + index);
                replace[index] = true;
            }
            neutral = count == 0 ? original : new byte[original.length - count * QuadMesh.QUAD_BYTES];
            if (count != 0) {
                int offset = 0;
                for (int i = 0; i < replace.length; i++) {
                    if (replace[i]) continue;
                    System.arraycopy(original, i * QuadMesh.QUAD_BYTES, neutral, offset, QuadMesh.QUAD_BYTES);
                    offset += QuadMesh.QUAD_BYTES;
                }
            }
            painted = QuadMesh.read(in);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read building signals: " + asset, ex);
        }
    }

    void draw(Entity site, PoseStack pose, MultiBufferSource buffers, RenderType base, int light,
              float scale, boolean warsaw, boolean unfinished) {
        int dye = BuildingBanner.color(site);
        float[] color = dye == BuildingBanner.UNSET ? null : DyeColor.byId(dye).getTextureDiffuseColors();
        float alpha = unfinished ? 0.45F : 1F;
        QuadMesh.draw(color == null ? original : neutral, pose, buffers.getBuffer(base), light,
                OverlayTexture.NO_OVERLAY, 1, 1, 1, alpha);
        RenderType layer = unfinished ? GHOST : SOLID;
        if (color != null && painted != null) drawTinted(painted, pose, buffers, layer, light, color, alpha);
        if (mount == null) return;

        pose.pushPose();
        float unit = 1F / (16F * scale);
        pose.translate(mount.x * unit, mount.y * unit, mount.z * unit);
        if (mount.yaw != 0F) pose.mulPose(Axis.YP.rotationDegrees(mount.yaw));
        float flagScale = mount.size * 2F / scale;
        pose.scale(flagScale, flagScale, flagScale);
        QuadMesh.draw(FLAG[0], pose, buffers.getBuffer(layer), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, alpha);
        drawTinted(FLAG[1], pose, buffers, layer, light, color != null ? color : (warsaw ? WARSAW : NATO), alpha);
        pose.popPose();
    }

    private static void drawTinted(byte[] mesh, PoseStack pose, MultiBufferSource buffers, RenderType layer,
                                   int light, float[] color, float alpha) {
        QuadMesh.draw(mesh, pose, buffers.getBuffer(layer), light, OverlayTexture.NO_OVERLAY,
                color[0], color[1], color[2], alpha);
    }

    record Mount(float x, float y, float z, float size, float yaw) {
        AABB bounds(double originX, double originY, double originZ) {
            double px = originX + x / 16F, py = originY + y / 16F, pz = originZ + z / 16F;
            double overhang = 1.55 * size;
            return new AABB(px - overhang, py - 0.05, pz - overhang, px + overhang, py + 3.05 * size, pz + overhang);
        }
    }

    private static InputStream local(String name) { return BuildingSignals.class.getResourceAsStream(MODELS + name); }

    private static byte[][] loadFlag() {
        try (var in = new DataInputStream(Objects.requireNonNull(local("building_flag.flag")))) {
            return new byte[][] {QuadMesh.read(in), QuadMesh.read(in)};
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read building flag", ex);
        }
    }

    private static Map<String, Mount> loadMounts() {
        Map<String, Mount> mounts = new HashMap<>();
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(local("flag_mounts.tsv")), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] c = line.split("\t");
                if (c.length != 6) throw new IOException("Invalid flag mount entry: " + line);
                mounts.put(c[0], new Mount(Float.parseFloat(c[1]), Float.parseFloat(c[2]), Float.parseFloat(c[3]),
                        Float.parseFloat(c[4]), Float.parseFloat(c[5])));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read flag mounts", ex);
        }
        return Map.copyOf(mounts);
    }
}

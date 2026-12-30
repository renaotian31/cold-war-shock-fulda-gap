package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.AntiTankLauncher;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.io.DataInputStream;
import java.io.IOException;

public final class LauncherRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation MESH = new ResourceLocation(GeneratedMod.MOD_ID, "models/launcher/anti_tank_launcher.pmesh");
    private static final ResourceLocation[] TEXTURES = {
            new ResourceLocation(GeneratedMod.MOD_ID, "textures/item/anti_tank_launcher_0.png"),
            new ResourceLocation(GeneratedMod.MOD_ID, "textures/item/anti_tank_launcher_1.png")
    };
    private static final class Mesh {
        static final byte[][] FACES = loadFaces();
    }

    private static byte[][] loadFaces() {
        try (var in = new DataInputStream(Minecraft.getInstance().getResourceManager().open(MESH))) {
            return new byte[][]{QuadMesh.read(in), QuadMesh.read(in)};
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + MESH, e);
        }
    }

    private LauncherRenderer(Minecraft mc) {
        super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
    }

    public static IClientItemExtensions extensions() {
        return new IClientItemExtensions() {
            private LauncherRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new LauncherRenderer(Minecraft.getInstance());
                return renderer;
            }
        };
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                       MultiBufferSource buffers, int light, int overlay) {
        float progress = 1;
        if (context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            GunData gun = GunData.from(stack);
            if (gun != null && gun.reloading()) {
                progress = Mth.clamp(1 - (gun.reload.time() - Minecraft.getInstance().getFrameTime())
                        / AntiTankLauncher.RELOAD_TICKS, 0, 1);
            }
        }
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        draw(pose, buffers, light, overlay, progress);
        pose.popPose();
    }

    // 一条时间线供第一人称、第三人称和士兵共用。旧筒下落时，新筒从下方升起。
    static void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float progress) {
        if (progress < 0.48F) {
            float drop = Mth.clamp((progress - 0.10F) / 0.38F, 0, 1);
            pose.pushPose();
            pose.translate(-0.85F * drop, -0.25F * progress - 3.0F * drop * drop, 0.5F * drop);
            pose.mulPose(Axis.XP.rotationDegrees(12 * progress + 65 * drop));
            pose.mulPose(Axis.ZP.rotationDegrees(42 * drop));
            tube(pose, buffers, light, overlay);
            pose.popPose();
        }
        if (progress >= 0.36F) {
            float lift = Mth.clamp((progress - 0.36F) / 0.56F, 0, 1);
            float offset = 1 - lift * lift * (3 - 2 * lift);
            pose.pushPose();
            pose.translate(0.45F * offset, -1.6F * offset, 0.4F * offset);
            pose.mulPose(Axis.XP.rotationDegrees(-32 * offset));
            pose.mulPose(Axis.ZP.rotationDegrees(-18 * offset));
            tube(pose, buffers, light, overlay);
            pose.popPose();
        }
    }

    private static void tube(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        // 模型缓存使用每单位 512 个刻度，士兵装甲网格使用 1024 个刻度。
        pose.scale(2, 2, 2);
        for (int i = 0; i < Mesh.FACES.length; i++) {
            QuadMesh.draw(Mesh.FACES[i], pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURES[i])),
                    light, overlay, 1, 1, 1, 1);
        }
    }
}

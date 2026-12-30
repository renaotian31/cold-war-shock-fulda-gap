package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraftforge.fml.ModList;

import java.io.DataInputStream;
import java.io.IOException;

/** 将模型外观挂到原有的人形关节上，不替换动作。 */
final class UnitGeometry {
    final ResourceLocation texture;
    final ModelPart root;
    private final byte[][] batches;
    private HumanoidModel<?> owner;
    private ModelPart[] bones;
    ArmorPose armor;
    private final boolean nativeParts;
    private final boolean useVanillaVertices;

    UnitGeometry(ModelPart root, String name) {
        texture = new ResourceLocation(GeneratedMod.MOD_ID, "textures/entity/" + name + ".png");
        batches = load(new ResourceLocation(GeneratedMod.MOD_ID, "models/entity/" + name + ".gmesh"));
        ModelPart selected = root;
        if (available() && ModList.get().isLoaded("visceral")) {
            try {
                selected = UnitModelParts.withUniform(root, batches);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                LogUtils.getLogger().warn("Could not adapt soldier mesh {} for Visceral; keeping the original renderer", name, exception);
            }
        }
        this.root = selected;
        nativeParts = selected != root;
        useVanillaVertices = nativeParts && ModList.get().isLoaded("embeddium");
    }

    VertexConsumer uniformConsumer(VertexConsumer consumer) {
        // Embeddium 的快速绘制可能沿用 Cube 构造时的模型数据，忽略后写入的制服坐标。
        // 普通顶点转发让 ModelPart 读取真实的面，同时保留 Visceral 在 ModelPart 上的钩子。
        if (!useVanillaVertices) return consumer;
        return new VertexConsumerWrapper(consumer) {
            @Override
            public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                               float u, float v, int overlay, int light, float nx, float ny, float nz) {
                parent.vertex(x, y, z, red, green, blue, alpha, u, v, overlay, light, nx, ny, nz);
            }
        };
    }

    void bind(HumanoidModel<?> model) {
        owner = model;
        bones = new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        armor = new ArmorPose(model, bones);
    }

    boolean available() { return batches != null; }

    private byte[][] load(ResourceLocation mesh) {
        try (var input = new DataInputStream(Minecraft.getInstance().getResourceManager().open(mesh))) {
            if (input.readInt() != 0x43475731) throw new IOException("Invalid soldier mesh magic");
            var parts = new byte[6][];
            for (int i = 0; i < parts.length; i++) parts[i] = QuadMesh.read(input);
            return parts;
        } catch (IOException exception) {
            LogUtils.getLogger().error("Could not load soldier mesh {}", mesh, exception);
            return null;
        }
    }

    boolean draw(boolean young, PoseStack pose, VertexConsumer consumer, int light, int overlay,
                 float red, float green, float blue, float alpha) {
        if (!available()) return false;
        if (nativeParts) {
            if (!CorpsePose.apply(owner, bones, pose)) return false;
            // 避免动画库按站姿把上半身再旋转一次。仍用 ModelPart 绘制以保留伤口、缺失部位。
            VertexConsumer uniform = uniformConsumer(consumer);
            for (ModelPart bone : bones) bone.render(pose, uniform, light, overlay, red, green, blue, alpha);
            return true;
        }
        return drawMesh(young, bones, pose, consumer, light, overlay, red, green, blue, alpha);
    }

    boolean preview(HumanoidModel<?> model, PoseStack pose, VertexConsumer consumer) {
        if (!available()) return false;
        return drawMesh(false, new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm,
                model.rightLeg, model.leftLeg}, pose, consumer, 0, 0, 1, 1, 1, 1);
    }

    private boolean drawMesh(boolean young, ModelPart[] bones, PoseStack pose, VertexConsumer consumer,
                             int light, int overlay, float red, float green, float blue, float alpha) {
        for (int i = 0; i < bones.length; i++) {
            ModelPart bone = bones[i];
            if (!bone.visible) continue;
            pose.pushPose();
            try {
                if (young) {
                    if (i == 0) pose.translate(0, 1, 0);
                    else {
                        pose.scale(0.5F, 0.5F, 0.5F);
                        pose.translate(0, 1.5F, 0);
                    }
                }
                bone.translateAndRotate(pose);
                QuadMesh.draw(batches[i], pose, consumer, light, overlay, red, green, blue, alpha);
            } finally {
                pose.popPose();
            }
        }
        return true;
    }
}

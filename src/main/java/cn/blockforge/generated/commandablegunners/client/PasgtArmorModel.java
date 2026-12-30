package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.function.Supplier;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;

public final class PasgtArmorModel extends Model {
    private final byte[][][] levels;
    private byte[][] meshes;
    private HumanoidModel<?> original;
    private ArmorPose joints;
    private boolean helmet;
    private EquipmentSlot slot;
    private final FallenArmor.Bounds bounds;
    private final PoseStack.Pose bodyPose;

    private PasgtArmorModel(byte[][][] levels) {
        super(RenderType::armorCutoutNoCull);
        this.levels = levels;
        bodyPose = levels != null && levels[0].length > 1 ? new PoseStack().last() : null;
        // 脱落装备的落地位置始终按原模型计算，不随观察距离漂移。
        bounds = levels == null ? null : FallenArmor.Bounds.measure(levels[0]);
    }

    public static IClientItemExtensions extension(Supplier<String> modelId) {
        return new IClientItemExtensions() {
            private ResourceManager loadedFrom;
            private PasgtArmorModel model;

            @Override
            public Model getGenericArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                ResourceManager manager = Minecraft.getInstance().getResourceManager();
                if (model == null || loadedFrom != manager) {
                    model = new PasgtArmorModel(load(manager, modelId.get()));
                    loadedFrom = manager;
                }
                if (model.levels == null) return original;
                model.meshes = model.levels[ArmorPose.detailFor(entity)];
                model.slot = slot;
                model.helmet = slot == EquipmentSlot.HEAD;
                model.joints = ArmorPose.forUnit(entity);
                HumanoidModel<?> soldier = model.joints != null ? model.joints.model() : CorpsePose.current(entity);
                model.original = soldier != null ? soldier : original;
                return model;
            }
        };
    }

    private static byte[][] readMesh(DataInputStream input) throws IOException {
        return switch (input.readInt()) {
            case 0x43475031 -> new byte[][] {QuadMesh.read(input)};
            case 0x43475032 -> new byte[][] {QuadMesh.read(input), QuadMesh.readWeighted(input),
                    QuadMesh.readWeighted(input), QuadMesh.readWeighted(input)};
            default -> throw new IOException("Invalid PASGT mesh magic");
        };
    }

    private static byte[][][] load(ResourceManager manager, String id) {
        var path = new ResourceLocation(GeneratedMod.MOD_ID, "models/pasgt/" + id + ".pmesh");
        var checksum = new CRC32();
        byte[][] full;
        try (var input = new DataInputStream(new CheckedInputStream(manager.open(path), checksum))) {
            full = readMesh(input);
        } catch (IOException exception) {
            LogUtils.getLogger().error("Could not load armor mesh {}", path, exception);
            return null;
        }
        // 资源包换过原模型，或者没有对应的缓存时，保留原始外观。
        var cache = new ResourceLocation(GeneratedMod.MOD_ID, "models/pasgt/" + id + ".lod");
        try (var input = new DataInputStream(manager.open(cache))) {
            int version = input.readInt();
            if ((version == 0x4c4f4431 || version == 0x4c4f4432) && input.readInt() == (int) checksum.getValue()) {
                // 小件和旧缓存只有中、远两档；原件仍用于玩家穿戴、界面预览和落地定位。
                byte[][] near = version == 0x4c4f4432 ? readMesh(input) : full;
                byte[][] medium = readMesh(input), far = readMesh(input);
                if (near.length == full.length && medium.length == full.length && far.length == full.length)
                    return new byte[][][] {full, near, medium, far};
            }
        } catch (IOException exception) {
            LogUtils.getLogger().warn("Using original armor mesh; could not read {}", cache, exception);
        }
        return new byte[][][] {full, full, full, full};
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        ModelPart anchor = helmet ? original.head : original.body;
        if (original instanceof SoldierModel) {
            var drop = CorpsePose.loose(original, anchor, slot);
            if (drop != null) {
                pose.pushPose();
                try {
                    if (!drop.place(pose, bounds)) return;
                    QuadMesh.draw(meshes[0], pose, consumer, light, overlay, red, green, blue, alpha);
                    // 脱落后整件共用一个落地姿势，腰带与腿包不再被原来的腿关节拉开。
                    for (int i = 1; i < meshes.length; i++)
                        QuadMesh.drawWeighted(meshes[i], pose.last(), pose.last(), consumer, light, overlay,
                                red, green, blue, alpha);
                } finally { pose.popPose(); }
                return;
            }
        }
        pose.pushPose();
        try {
            if (original.young) {
                if (helmet) pose.translate(0, 1, 0);
                else {
                    pose.scale(0.5F, 0.5F, 0.5F);
                    pose.translate(0, 1.5F, 0);
                }
            }
            var body = bodyPose;
            pose.pushPose();
            try {
                if (!bind(anchor, pose)) return;
                // 受伤网格的外沿会按小方块取整。只在该部位被替换时，向两侧和前后
                // 各多留约 0.15 个模型像素；高度和转轴不动，避免头盔悬空、腰带上移。
                if (joints != null && joints.wounded(anchor) && slot != EquipmentSlot.LEGS) {
                    pose.scale(1.038F, 1F, helmet ? 1.038F : 1.075F);
                }
                QuadMesh.draw(meshes[0], pose, consumer, light, overlay, red, green, blue, alpha);
                if (body != null) {
                    body.pose().set(pose.last().pose());
                    body.normal().set(pose.last().normal());
                }
            } finally { pose.popPose(); }
            if (body != null) {
                drawLimb(meshes[1], original.leftArm, 5, 2, body, pose, consumer, light, overlay, red, green, blue, alpha);
                drawLimb(meshes[2], original.rightArm, -5, 2, body, pose, consumer, light, overlay, red, green, blue, alpha);
                drawLimb(meshes[3], original.rightLeg, -1.9F, 12, body, pose, consumer, light, overlay, red, green, blue, alpha);
            }
        } finally { pose.popPose(); }
    }

    private boolean bind(ModelPart part, PoseStack pose) {
        if (original instanceof SoldierModel) {
            // 先跟随本帧制服，再尝试尸体物理姿势，最后回退到模型自身的关节。
            if (joints != null && joints.apply(part, pose)) return true;
            if (CorpsePose.attach(original, part, pose)) return true;
            if (!part.visible || part.skipDraw) return false;
        }
        part.translateAndRotate(pose);
        return true;
    }

    private void drawLimb(byte[] quads, ModelPart part, float x, float y, PoseStack.Pose body,
                                 PoseStack pose, VertexConsumer consumer, int light, int overlay,
                                 float red, float green, float blue, float alpha) {
        if (quads.length == 0) return;
        pose.pushPose();
        try {
            boolean attached = bind(part, pose);
            // 比较关节本身而不是绕轴旋转后的原点，爬行或大幅摆腿不会被误判为离体。
            // 若腿已离体，带子和包改为整体挂在腰带上，绝不混合两处相隔很远的坐标。
            var pivot = body.pose().transformPosition(new org.joml.Vector3f(x / 16F, y / 16F, 0));
            var limb = pose.last();
            boolean hidden = (!part.visible || part.skipDraw) && (joints == null || !joints.wounded(part));
            if (original instanceof SoldierModel && (!attached || hidden
                    || pivot.distanceSquared(limb.pose().m30(), limb.pose().m31(), limb.pose().m32()) > 0.1225F)) {
                limb = body;
            } else pose.translate(-x / 16F, -y / 16F, 0);
            QuadMesh.drawWeighted(quads, body, limb, consumer, light, overlay, red, green, blue, alpha);
        } finally { pose.popPose(); }
    }
}

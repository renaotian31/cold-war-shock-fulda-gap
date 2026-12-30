package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;

/** 静态模型面按关节分组，运行时只需要应用当前关节姿势。 */
final class QuadMesh {
    static final float COORD = 1F / (1024 * 16);
    private static final float TEX = 1F / 65535;
    private static final float NORM = 1F / 127;
    static final int QUAD_BYTES = 43;

    private QuadMesh() {}

    static byte[] read(DataInputStream input) throws IOException {
        return read(input, QUAD_BYTES);
    }

    static byte[] readWeighted(DataInputStream input) throws IOException {
        return read(input, QUAD_BYTES + 4);
    }

    private static byte[] read(DataInputStream input, int stride) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > 100_000) throw new IOException("Invalid mesh face count: " + count);
        byte[] data = new byte[count * stride];
        input.readFully(data);
        return data;
    }

    static void draw(byte[] quads, PoseStack pose, VertexConsumer consumer, int light, int overlay,
                     float red, float green, float blue, float alpha) {
        var matrix = pose.last().pose();
        var normal = pose.last().normal();
        var p = new Vector3f();
        var n = new Vector3f();
        for (int i = 0; i < quads.length;) {
            // 刚性网格每个面的四个顶点共用一条法线，按面变换一次即可。
            normal.transform(n.set(quads[i++] * NORM, quads[i++] * NORM, quads[i++] * NORM));
            for (int corner = 0; corner < 4; corner++, i += 10) {
                matrix.transformPosition(p.set((short) word(quads, i) * COORD, (short) word(quads, i + 2) * COORD,
                        (short) word(quads, i + 4) * COORD));
                // 一次提交完整顶点，让原版缓冲区和光影包装器走各自的批量写入路径。
                consumer.vertex(p.x, p.y, p.z, red, green, blue, alpha,
                        word(quads, i + 6) * TEX, word(quads, i + 8) * TEX,
                        overlay, light, n.x, n.y, n.z);
            }
        }
    }

    /** 在两组关节间混合肩甲或腿包，靠近固定点的边缘仍贴在背心上。 */
    static void drawWeighted(byte[] quads, PoseStack.Pose body, PoseStack.Pose limb,
                             VertexConsumer consumer, int light, int overlay,
                             float red, float green, float blue, float alpha) {
        var p = new Vector3f();
        var q = new Vector3f();
        var normal = new Vector3f();
        var bodyNormal = new Vector3f();
        var limbNormal = new Vector3f();
        for (int i = 0; i < quads.length;) {
            float nx = quads[i++] * NORM, ny = quads[i++] * NORM, nz = quads[i++] * NORM;
            body.normal().transform(bodyNormal.set(nx, ny, nz));
            limb.normal().transform(limbNormal.set(nx, ny, nz));
            int lastBlend = -1;
            for (int corner = 0; corner < 4; corner++, i += 11) {
                float x = (short) word(quads, i) * COORD;
                float y = (short) word(quads, i + 2) * COORD;
                float z = (short) word(quads, i + 4) * COORD;
                int blend = limb == body ? 0 : quads[i + 10] & 255;
                if (blend == 0) {
                    body.pose().transformPosition(p.set(x, y, z));
                } else if (blend == 255) {
                    limb.pose().transformPosition(p.set(x, y, z));
                } else {
                    body.pose().transformPosition(p.set(x, y, z));
                    limb.pose().transformPosition(q.set(x, y, z));
                    p.lerp(q, blend / 255F);
                }
                // 腿包的大部分面整片随腿或腰带移动，同权重的顶点共享光照方向。
                if (blend != lastBlend) {
                    if (blend == 0) normal.set(bodyNormal);
                    else if (blend == 255) normal.set(limbNormal);
                    else bodyNormal.lerp(limbNormal, blend / 255F, normal);
                    if (normal.lengthSquared() > 1e-8F) normal.normalize();
                    else normal.set(bodyNormal);
                    lastBlend = blend;
                }
                consumer.vertex(p.x, p.y, p.z, red, green, blue, alpha,
                        word(quads, i + 6) * TEX, word(quads, i + 8) * TEX,
                        overlay, light, normal.x, normal.y, normal.z);
            }
        }
    }

    static int word(byte[] data, int offset) {
        return (data[offset] & 0xFF) << 8 | (data[offset + 1] & 0xFF);
    }
}

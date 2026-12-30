package cn.blockforge.generated.commandablegunners.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/** 单位卡牌上的侧面线稿。每行是一条连续折线，坐标单位为半个界面像素。 */
final class UnitWirePortrait {
    enum Stance { STAND, CROUCH, CRAWL }

    private static final int FRONT = 0xEDEDF9FF, EDGE = 0xDB78C8D7;

    // 站姿和蹲姿共用抵肩瞄准的上身：头盔、面部、枪托、提把、准星和托枪手。
    private static final int[][] AIM = {
            {13,13, 14,6, 18,2, 24,0, 31,0, 36,3, 38,9, 30,10, 23,13, 13,13},
            {17,14, 17,18, 12,21}, {35,10, 35,20},
            {23,24, 23,20, 68,20, 68,25, 45,25},
            {39,20, 41,16, 49,16, 51,20}, {64,20, 68,15, 68,20},
            {68,23, 82,23}, {80,22, 82,22, 82,24, 80,24},
            {42,26, 44,34, 49,33, 47,26},
            {12,21, 5,21, 4,30, 10,32},
            {13,24, 21,24, 28,29, 40,27, 41,35, 23,38, 11,32, 13,24},
            {50,30, 55,30, 56,25}
    };
    private static final int[][] AIM_DETAILS = {
            {15,8, 25,6, 36,6}, {21,14, 25,20},
            {53,21, 53,24}, {33,29, 34,35}, {20,25, 17,34}
    };
    private static final int[][] STANDING = {
            {11,33, 10,49, 8,58, 1,90, 1,94, 14,94, 14,90, 11,88, 22,61},
            {22,61, 26,89, 40,89, 40,85, 35,83, 32,57, 32,38},
            {10,49, 32,49}, {9,58, 19,58, 20,49}
    };
    private static final int[][] STAND_DETAILS = {
            {15,39, 14,44, 29,44}, {26,50, 26,57, 32,57},
            {6,69, 15,71, 13,78, 4,76}, {2,85, 11,88}, {26,83, 35,83}
    };
    private static final int[][] CROUCHING = {
            {10,33, 6,48, 13,57, 21,59, 32,55, 30,69, 46,69, 46,65, 41,63, 45,49, 41,45, 31,43, 32,38},
            {7,50, 1,66, 1,70, 19,70, 19,66, 12,64, 17,59},
            {7,44, 17,46, 15,54, 10,53}
    };
    private static final int[][] CROUCH_DETAILS = {
            {16,39, 26,41}, {36,45, 34,52, 43,55}, {31,62, 41,63}, {3,62, 12,64}
    };

    // 卧姿单独横向构图，枪口仍向右，头盔抬起、肘部着地。
    private static final int[][] PRONE = {
            {34,13, 35,6, 39,2, 45,1, 51,2, 54,5, 55,10, 49,10, 43,13, 34,13},
            {52,11, 52,16}, {37,16, 73,16, 73,20, 56,20},
            {56,16, 58,13, 63,13, 65,16}, {70,16, 73,12, 73,16}, {73,18, 83,18},
            {56,21, 58,28, 62,27, 60,21},
            {36,19, 42,19, 45,23, 53,21, 54,29, 38,29, 34,25, 36,19},
            {36,14, 26,17, 20,15, 15,16, 14,21, 1,23, 1,31, 23,31, 34,26}
    };
    private static final int[][] PRONE_DETAILS = {
            {36,8, 44,6, 53,6}, {46,24, 47,29}, {25,18, 28,28},
            {14,22, 20,21, 22,30}, {6,23, 7,30}
    };

    private UnitWirePortrait() {}

    static void draw(GuiGraphics g, Stance stance, int x, int y, int width, int height) {
        float scale = Math.min((width - 4) / 84F, (height - 4) / 94F);
        int h = switch (stance) {
            case STAND -> 94;
            case CROUCH -> 70;
            case CRAWL -> 32;
        };
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(x + (width - 84 * scale) * .5F, y + (height - h * scale) * .5F, 0);
            pose.scale(scale, scale, 1);
            Matrix4f matrix = pose.last().pose();
            VertexConsumer v = g.bufferSource().getBuffer(RenderType.gui());
            if (stance == Stance.CRAWL) {
                drawPaths(v, matrix, PRONE_DETAILS, EDGE, 1F);
                drawPaths(v, matrix, PRONE, FRONT, 1.2F);
            } else {
                boolean stand = stance == Stance.STAND;
                drawPaths(v, matrix, AIM_DETAILS, EDGE, 1F);
                drawPaths(v, matrix, stand ? STAND_DETAILS : CROUCH_DETAILS, EDGE, 1F);
                drawPaths(v, matrix, AIM, FRONT, 1.2F);
                drawPaths(v, matrix, stand ? STANDING : CROUCHING, FRONT, 1.2F);
            }
            g.flush();
        } finally {
            pose.popPose();
        }
    }

    private static void drawPaths(VertexConsumer v, Matrix4f matrix, int[][] paths, int color, float radius) {
        for (int[] points : paths) {
            for (int i = 2; i < points.length; i += 2) {
                float ax = points[i - 2], ay = points[i - 1], bx = points[i], by = points[i + 1];
                float factor = radius / (float)Math.hypot(bx - ax, by - ay);
                float nx = (ay - by) * factor, ny = (bx - ax) * factor;
                // 折角轻微交叠，既不留缝也不让端点凸出轮廓。
                ax -= ny * .45F; ay += nx * .45F;
                bx += ny * .45F; by -= nx * .45F;
                vertex(v, matrix, ax - nx, ay - ny, color);
                vertex(v, matrix, ax + nx, ay + ny, color);
                vertex(v, matrix, bx + nx, by + ny, color);
                vertex(v, matrix, bx - nx, by - ny, color);
            }
        }
    }

    private static void vertex(VertexConsumer v, Matrix4f matrix, float x, float y, int color) {
        v.vertex(matrix, x, y, 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }
}

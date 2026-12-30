package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.M60A3Entity;

/** 两版渲染器共用同一条履带路径；每行依次为节片编号、高度、前后位置、旋转角。 */
final class M60A3Track {
    static final float DISTANCE = 2;
    private static final float[][] TRACK = {
            {0, .475F, 22.2F, 0}, {24, .475F, -22.2F, 0}, {25, .85F, -23.87F, 25},
            {30, 4.78F, -32.295F, 25}, {31, 6.21F, -33.87F, 59}, {32, 8.03F, -34.4F, 88},
            {33, 9.92F, -33.93F, 119}, {34, 11.26F, -32.54F, 150}, {35, 11.81F, -30.525F, 180},
            {68, 11.81F, 30.525F, 180}, {69, 11.26F, 32.54F, 210}, {70, 9.92F, 33.93F, 241},
            {71, 8.03F, 34.4F, 272}, {72, 6.21F, 33.87F, 301}, {73, 4.78F, 32.295F, 335},
            {78, .85F, 23.87F, 335}, {79, .475F, 22.2F, 360}
    };

    private M60A3Track() {}

    static float moveY(float phase) { return M60A3Entity.MODEL_SCALE * (sample(phase, 1) - .475F); }
    static float moveZ(float phase) {
        return M60A3Entity.MODEL_SCALE * M60A3Entity.HULL_LENGTH * (sample(phase, 2) - 22.2F);
    }
    static float rotateX(float phase) {
        float original = sample(phase, 3);
        double angle = Math.toRadians(original);
        double corrected = Math.toDegrees(Math.atan2(Math.sin(angle), M60A3Entity.HULL_LENGTH * Math.cos(angle)));
        return (float) -(original > 180 ? corrected + 360 : corrected);
    }

    private static float sample(float phase, int axis) {
        float link = phase / DISTANCE;
        for (int i = 1; i < TRACK.length; ++i) {
            float[] b = TRACK[i];
            if (link <= b[0]) {
                float[] a = TRACK[i - 1];
                return a[axis] + (b[axis] - a[axis]) * (link - a[0]) / (b[0] - a[0]);
            }
        }
        return TRACK[0][axis];
    }
}

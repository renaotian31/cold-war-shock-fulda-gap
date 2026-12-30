package cn.blockforge.generated.commandablegunners;

/** 每条飞行命令独立采样。只看水平距离，不能用飞机到地面方块的三维距离。 */
final class FlightApproach {
    private long lastTick = Long.MIN_VALUE;
    private double lastX, lastZ;
    private double bestDistance;
    private long lastProgress;
    private long extendUntil;

    boolean reached(long tick, double x, double z, boolean wing, boolean flyThrough, double speed) {
        double distance = Math.hypot(x, z);
        double dx = x - lastX, dz = z - lastZ;
        double travelSq = dx * dx + dz * dz;
        boolean continuous = tick == lastTick + 1 && travelSq <= 32 * 32;
        double startDot = lastX * dx + lastZ * dz;
        lastX = x;
        lastZ = z;
        lastTick = tick;
        if (!continuous) {
            bestDistance = distance;
            lastProgress = tick;
            extendUntil = 0;
        }
        // 直升机在最后一点（或下一步不是移动时）仍须减速悬停。
        if (!wing && !flyThrough) return distance < 2.5 && speed < 0.16;
        double radius = wing ? 13 : 4;
        if (distance <= radius) return true;
        // 两次采样之间从靠近变为远离：检查线段最近点，不能把远处掉头当作经过。
        if (continuous && startDot < 0 && startDot + travelSq >= 0) {
            double closest = Math.abs(x * dz - z * dx) / Math.sqrt(travelSq);
            double tolerance = wing ? Math.min(26, radius + speed * 6) : radius;
            if (closest <= tolerance) return true;
        }
        // 急转弯时航点可能落在最小转弯圈内。先拉开距离再对准，不按超时跳点。
        if (wing && tick >= extendUntil) {
            if (distance < bestDistance - 1 || distance > 100) {
                bestDistance = distance;
                lastProgress = tick;
            } else if (tick - lastProgress >= 55 && speed > 0.5) {
                extendUntil = tick + 85;
                bestDistance = Double.POSITIVE_INFINITY;
            }
        }
        return false;
    }

    boolean extending(long tick) {
        return tick < extendUntil;
    }
}

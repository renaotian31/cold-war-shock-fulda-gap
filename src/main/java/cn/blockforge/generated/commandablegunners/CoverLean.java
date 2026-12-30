package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 左右按士兵自己的视角。模型正 X 是左手，腰在离地 12 像素处。 */
public final class CoverLean {
    public static final byte LEFT = 3, RIGHT = 4, CROUCH_LEFT = 5, CROUCH_RIGHT = 6;
    public static final float WAIST = .75F, CROUCH_DROP = 4.2F;
    private static final float STAND_ANGLE = (float)Math.toRadians(27);
    private static final float CROUCH_ANGLE = (float)Math.toRadians(32);
    private static final double INSET = .25;

    private CoverLean() {}

    public static int sign(byte stance) {
        return switch (stance) {
            case LEFT, CROUCH_LEFT -> 1;
            case RIGHT, CROUCH_RIGHT -> -1;
            default -> 0;
        };
    }

    public static boolean crouched(byte stance) {
        return stance == CROUCH_LEFT || stance == CROUCH_RIGHT;
    }

    // 蹲下后眼睛离腰更近，稍微加大侧倾角度，仍能越过四分之一格的墙边。
    public static float angle(float amount, float crouch) {
        return amount * (STAND_ANGLE + (CROUCH_ANGLE - STAND_ANGLE) * crouch);
    }

    public static Vec3 offset(float yaw, byte stance) {
        boolean low = crouched(stance);
        double radius = low ? 1 - CROUCH_DROP / 16D : 1;
        double tilt = angle(sign(stance), low ? 1 : 0), facing = Math.toRadians(yaw);
        double shift = radius * Math.sin(tilt);
        return new Vec3(shift * Math.cos(facing), WAIST + radius * Math.cos(tilt), shift * Math.sin(facing));
    }

    // 枪可以向探头侧再伸出约三像素，仍在预留的肩宽内。只沿墙横移，
    // 先验从身体到枪口的空间；绝不把出弹点推到墙的另一面。
    static Vec3 muzzle(Level level, CommandableGunner unit, Vec3 feet, float yaw, byte stance) {
        Vec3 offset = offset(yaw, stance);
        Vec3 head = feet.add(offset);
        if (unit instanceof LauncherGunner) return head;
        Vec3 reach = new Vec3(offset.x, 0, offset.z).normalize().scale(.20);
        Vec3 muzzle = head.add(reach);
        Vec3 shoulder = new Vec3(feet.x, head.y, feet.z);
        if (!blocked(level, new AABB(shoulder, muzzle).inflate(.035))) return muzzle;
        return CoverLayout.clear(level, unit, shoulder, head) ? head : shoulder;
    }

    // 朝墙射击时，沿采样轴正方向的缺口在士兵哪一侧。
    private static int leftAlong(CoverLayout.Line line) {
        return line.alongX() ? -line.side() : line.side();
    }

    static byte stance(CoverLayout.Line line, int direction, boolean crouch) {
        boolean left = direction == leftAlong(line);
        if (crouch) return left ? CROUCH_LEFT : CROUCH_RIGHT;
        return left ? LEFT : RIGHT;
    }

    static boolean supports(double height, byte stance) {
        return height >= 2 - 1e-4 || crouched(stance) && Math.abs(height - 1.5) < 1e-4;
    }

    private static boolean wallAt(Level level, CoverLayout.Line line, double peek, double y) {
        return blocked(level, new AABB(line.point(peek - .01, y, line.mid() - .01),
                line.point(peek + .01, y + .01, line.mid() + .01)));
    }

    // 以脚底为基准，在实际探头的那一侧找一格高的窗台和上半砖。
    static boolean slit(Level level, CoverLayout.Line line, double peek, double floor) {
        return wallAt(level, line, peek, floor + 1.5) && wallAt(level, line, peek, floor + .99);
    }

    // 从实际落脚高度量窗台和上半砖，再检查从枪手到墙外的整条半格通道。
    static boolean frontSlit(Level level, CoverLayout.Line line, Vec3 feet, double height) {
        double at = line.along(feet);
        if (Math.abs(height - 1) > 1e-4 || !slit(level, line, at, feet.y)) return false;
        double far = line.mid() - line.side() * .501;
        var lane = new AABB(line.point(at - .10, feet.y + 1.001, line.across(feet)),
                line.point(at + .10, feet.y + 1.499, far));
        return level.hasChunkAt(BlockPos.containing(line.point(at, feet.y, far))) && !blocked(level, lane);
    }

    static CoverLayout.MarkerState opening(Level level, CoverLayout.Line line, CoverLayout.Slot slot) {
        boolean low = crouched(slot.stance());
        int dir = sign(slot.stance()) * leftAlong(line);
        double edge = slot.along() + dir * INSET;
        Vec3 feet = slot.at();
        double across = line.across(feet);
        Vec3 head = feet.add(offset(slot.yaw(), slot.stance()));
        double peek = line.along(head);
        double far = line.mid() - line.side() * .501;
        Vec3 end = line.point(peek, head.y, far);
        if (!level.hasChunkAt(BlockPos.containing(head)) || !level.hasChunkAt(BlockPos.containing(end)))
            return CoverLayout.MarkerState.UNLOADED;
        // 一格半墙只在接一格矮墙的那一侧生成蹲探，不把普通墙端也当作高低交界。
        if (slot.height() < 2 - 1e-4 && !wallAt(level, line, peek, feet.y + .99))
            return CoverLayout.MarkerState.OPENING_BLOCKED;
        // 射孔只需容纳枪口和视线。头肩留在墙后，不能把墙内的上半砖当成肩部障碍。
        double top = feet.y + (low ? 1.74 : 1.99);
        Vec3 corner = line.point(edge + dir * .015, feet.y + (low ? 1.001 : 1.501), line.mid() + line.side() * .49);
        Vec3 outer = line.point(peek + dir * .10, top, far);
        AABB lane = new AABB(corner, outer);
        if (blocked(level, lane)) {
            if (!low || !slit(level, line, peek, feet.y) || blocked(level, lane.setMaxY(feet.y + 1.499)))
                return CoverLayout.MarkerState.OPENING_BLOCKED;
        }
        AABB shoulder = new AABB(line.point(slot.along(), feet.y + (low ? .86 : 1.12), across - .23),
                line.point(peek + dir * .25, top - .01, across + .23));
        AABB sight = new AABB(head, end).inflate(.045);
        if (blocked(level, shoulder) || blocked(level, sight))
            return CoverLayout.MarkerState.OPENING_BLOCKED;
        return CoverLayout.MarkerState.VALID;
    }

    private static boolean blocked(Level level, AABB bounds) {
        return level.getBlockCollisions(null, bounds).iterator().hasNext();
    }
}

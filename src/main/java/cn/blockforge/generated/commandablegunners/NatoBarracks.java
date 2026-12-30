package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.UnitRallyGoal;
import cn.blockforge.generated.entity_walls.WallEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 图的下方是北，左侧是东。相对建筑锚点方块中心，按三座营房实际门洞的中心线出营。 */
public final class NatoBarracks {
    private static final String ROUTE = "commandable_gunners:training_exit";
    private static final Vec3[] ROOMS = {
            new Vec3(3.25, 0.3125, 3.125),
            new Vec3(-3.25, 0.3125, 3.125),
            new Vec3(-3.625, 0.3125, -3.0625)
    };
    private static final double WARSAW_SCALE = 4.5 / 17.34;
    private static final Vec3[] WARSAW_ROOMS = {
            new Vec3(-13 * WARSAW_SCALE, 0.22, 19 * WARSAW_SCALE),
            new Vec3(8 * WARSAW_SCALE, 0.22, 19 * WARSAW_SCALE),
            new Vec3(28 * WARSAW_SCALE, 0.22, -7 * WARSAW_SCALE)
    };
    private static final double WARSAW_CROSSING = 5 * WARSAW_SCALE;
    public static final int CAPACITY = ROOMS.length;
    private static final double STEP = 0.28;

    private NatoBarracks() {}

    private static Vec3 room(int lane, boolean warsaw) { return (warsaw ? WARSAW_ROOMS : ROOMS)[lane]; }

    public static Vec3 spawn(WallEntity building, int lane) {
        return Vec3.atBottomCenterOf(building.blockPosition()).add(room(lane, WarsawBuilding.isWarsaw(building)));
    }

    public static BlockPos rally(WallEntity building) { return rally(building.blockPosition(), WarsawBuilding.isWarsaw(building)); }
    private static BlockPos rally(BlockPos anchor, boolean warsaw) { return anchor.north(warsaw ? 15 : 6); }

    public static boolean free(WallEntity building, int lane) {
        var level = building.level();
        Vec3 feet = spawn(building, lane);
        AABB body = new AABB(feet.x - 0.30, feet.y + 1.0E-5, feet.z - 0.30,
                feet.x + 0.30, feet.y + 2.0, feet.z + 0.30);
        return level.hasChunkAt(BlockPos.containing(feet))
                && !level.getBlockCollisions(null, body).iterator().hasNext()
                && level.getEntitiesOfClass(LivingEntity.class, body, other -> !(other instanceof WallEntity)
                        && other.isAlive() && !other.isSpectator()).isEmpty();
    }

    public static void prepare(Mob mob, WallEntity building, int lane) {
        if (!(mob.getMoveControl() instanceof FootMoveControl)) return;
        CompoundTag route = new CompoundTag();
        route.putLong("Origin", building.blockPosition().asLong());
        boolean warsaw = WarsawBuilding.isWarsaw(building);
        route.putBoolean("Warsaw", warsaw);
        route.putInt("Lane", lane);
        // 出生在同一刻，起跑各隔六刻，给两个汇合处留出一人的空间。
        route.putInt("Wait", lane * 6);
        mob.getPersistentData().put(ROUTE, route);
        face(mob, room(lane, warsaw).z > 0 ? 180F : 0F);
    }

    /** 先记下玩家设定的集结点，过大门后再下达普通行军令，以免自动寻路提前抄近路。 */
    public static boolean depart(Mob mob, BlockPos target) {
        if (!mob.getPersistentData().contains(ROUTE)) return false;
        mob.getPersistentData().getCompound(ROUTE).putLong("Rally", target.asLong());
        return true;
    }

    private static void face(Mob unit, float yaw) {
        unit.setYRot(yaw);
        unit.setYBodyRot(yaw);
        unit.setYHeadRot(yaw);
    }

    /** 每段必须到达端点才切换轴。只控制水平步长，地板、门槛、障碍物仍由原版碰撞处理。 */
    static Vec3 next(BaseCombatEntity unit, MarchPace pace) {
        var data = unit.getPersistentData();
        if (!data.contains(ROUTE)) return null;
        CompoundTag route = data.getCompound(ROUTE);
        BlockPos anchor = BlockPos.of(route.getLong("Origin"));
        int lane = route.getInt("Lane");
        boolean warsaw = route.getBoolean("Warsaw");
        double cross = warsaw ? WARSAW_CROSSING : 0;
        Vec3 center = Vec3.atBottomCenterOf(anchor);
        Vec3 feet = unit.position();
        if (unit.isPassenger() || lane < 0 || lane >= CAPACITY || feet.distanceToSqr(center) > (warsaw ? 324 : 81)
                || !NatoBuildingCollision.Kind.BARRACKS.isCell(unit.level().getBlockState(anchor))) {
            data.remove(ROUTE);
            unit.setSprinting(false);
            return null;
        }
        unit.getNavigation().stop();
        unit.setDeltaMovement(0, unit.getDeltaMovement().y, 0);
        int wait = route.getInt("Wait");
        if (wait > 0 || unit.isArmyRecallFrozen()) {
            if (wait > 0) route.putInt("Wait", wait - 1);
            unit.setSprinting(false);
            return Vec3.ZERO;
        }
        int leg = route.getInt("Leg");
        while (leg < 3) {
            Vec3 target = switch (leg) {
                case 0 -> center.add(room(lane, warsaw).x, 0, cross); // 直穿营房门到横路
                case 1 -> center.add(0, 0, cross);                         // 沿横路到十字路口
                default -> Vec3.atBottomCenterOf(rally(anchor, warsaw)); // 沿中线出大门
            };
            double dx = target.x - feet.x, dz = target.z - feet.z;
            if (Math.abs(dx) < 1.0E-5 && Math.abs(dz) < 1.0E-5) {
                route.putInt("Leg", ++leg);
                continue;
            }
            // 受到外力推挤时先回到本段的中心线，不斜穿下一个转角。
            boolean alongX = leg == 1 ? Math.abs(dz) < 1.0E-5 : Math.abs(dx) >= 1.0E-5;
            double distance = alongX ? dx : dz;
            double step = Math.copySign(Math.min(STEP, Math.abs(distance)), distance);
            face(unit, alongX ? (step > 0 ? -90F : 90F) : (step > 0 ? 0F : 180F));
            if (!unit.isSprinting()) unit.setSprinting(true);
            return alongX ? new Vec3(step, 0, 0) : new Vec3(0, 0, step);
        }
        data.remove(ROUTE);
        unit.setSprinting(false);
        if (route.contains("Rally")) {
            BlockPos target = BlockPos.of(route.getLong("Rally"));
            UnitRallyGoal.setTargetAndAttach(unit, target, true);
            if (!target.equals(rally(anchor, warsaw))) pace.runRally(unit);
        }
        return Vec3.ZERO;
    }
}

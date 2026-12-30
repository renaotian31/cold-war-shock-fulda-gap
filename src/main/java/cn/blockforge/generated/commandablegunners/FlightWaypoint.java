package cn.blockforge.generated.commandablegunners;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import ydmsama.hundred_years_war.main.entity.goals.MoveToBlockGoal;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;

import java.util.UUID;

/** 保留百年战争的命令、取消与标记机制，但在驾驶位上只由飞控结束这段移动。 */
final class FlightWaypoint extends MoveToBlockGoal {
    final boolean flyThrough;
    final FlightApproach approach = new FlightApproach();
    private final int number;
    final PassengerStop stop;
    final boolean directUnload;
    private long unloadDeadline;

    FlightWaypoint(VehicleDriver pilot, BlockPos point, int number, boolean flyThrough, PassengerStop stop) {
        this(pilot, point, number, flyThrough, stop, false);
    }

    FlightWaypoint(VehicleDriver pilot, BlockPos point, int number, boolean flyThrough, PassengerStop stop, boolean directUnload) {
        super(pilot, 1.0D, UUID.randomUUID());
        this.number = number;
        this.stop = stop;
        this.directUnload = directUnload;
        this.flyThrough = stop == null && flyThrough;
        setTargetPos(point); // 意外离开驾驶位后可恢复普通移动。
        setRequestedCommandPosition(point);
    }

    boolean unloadTimedOut(long tick) {
        if (stop == null || !stop.unloading()) return false;
        if (unloadDeadline == 0) unloadDeadline = tick + 90 * 20;
        return tick >= unloadDeadline;
    }

    void issue(ServerPlayer player, VehicleDriver pilot) {
        issue(player, pilot, false);
    }

    void issue(ServerPlayer player, VehicleDriver pilot, boolean queue) {
        if (!queue || pilot.getCurrentCommandedGoal() == null && pilot.getGoalQueue().isEmpty()) {
            pilot.clearCommandedGoals();
            pilot.stopActiveMovementIntent();
            pilot.setCommandHold(false);
            pilot.setShouldExecuteNext(false);
        }
        pilot.addCustomGoal(1, this);
        Headquarters.acceptedGoal(player, pilot, this);
        if (!directUnload) LogUtils.getLogger().info("飞行员 {} 开始路径点 {}，后续连续移动：{}", pilot.getId(), number, flyThrough);
    }

    void arrived(VehicleDriver pilot) {
        LogUtils.getLogger().info("飞行员 {} 已到达路径点 {}", pilot.getId(), number);
    }
}

package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 由世界而非乘员续期：即使飞行员暂时跨进尚未开始模拟的区块，也能继续加载。 */
final class PilotChunkLoading {
    private static final Map<ServerLevel, Set<VehicleDriver>> PILOTS = new IdentityHashMap<>();
    // 临时票不写入存档。停止续期后，旧航迹、旧目标和已移除单位的票都会自动过期。
    private static final TicketType<UUID> FLIGHT = TicketType.create("commandable_gunners:flight", UUID::compareTo, 16);

    private PilotChunkLoading() {}

    static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof VehicleDriver pilot
                && GeneratedMod.Pilot.of(pilot.getType()) != null) {
            PILOTS.computeIfAbsent(level, ignored -> new HashSet<>()).add(pilot);
        }
    }

    static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof VehicleDriver pilot) {
            Set<VehicleDriver> pilots = PILOTS.get(level);
            if (pilots != null) pilots.remove(pilot);
        }
    }

    static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) PILOTS.remove(level);
    }

    static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.level instanceof ServerLevel level)
                || level.players().isEmpty() || level.getGameTime() % 3 != 0) return;
        Set<VehicleDriver> pilots = PILOTS.get(level);
        if (pilots == null) return;
        for (VehicleDriver pilot : Set.copyOf(pilots)) {
            if (!pilot.isAlive() || pilot.level() != level || !pilot.isAddedToWorld() || pilot.isArmyRecallFrozen()) continue;
            UUID owner = pilot.getOwnerUUID();
            if (owner != null && level.getPlayerByUUID(owner) == null) continue;
            Entity root = pilot.getRootVehicle();
            // 等级 30：中心及相邻一圈可更新实体，外面再留两圈供地形采样。
            keep(level, pilot, root.position(), 3);
            if (!(root instanceof VehicleEntity aircraft) || !pilot.canPilot(aircraft)
                    || aircraft.isWreck() || aircraft.getNthEntity(0) != pilot) continue;

            // 固定翼最远探测前方 55 格。沿实际速度预取，转弯时不会因机头方向变化丢掉前方地形。
            Vec3 drift = aircraft.getDeltaMovement().multiply(1, 0, 1);
            if (drift.horizontalDistanceSqr() > 0.25) {
                keep(level, pilot, aircraft.position().add(drift.normalize().scale(48)), 2);
            }
            if (!pilot.canAcceptFlightOrders()) continue;
            var current = pilot.getCurrentCommandedGoal();
            if (current != null && current.goal instanceof FlightWaypoint leg && leg.stop != null) {
                // 进场和复飞时同时保持站点附近的跑道和候车士兵已加载，不远程加载整条航线。
                Vec3 station = pilot.commandedFlightPoint();
                if (station != null && aircraft.position().subtract(station).horizontalDistanceSqr() <= 112 * 112)
                    keep(level, pilot, station, 4);
            }
            Entity target = pilot.aircraftAttackTarget();
            if (target == null) target = pilot.commandedFlightEntity();
            if (target != null && !(target instanceof Player) && target.level() == level && target.isAlive()) {
                keep(level, pilot, target.getRootVehicle().position(), 3);
            }
        }
    }

    private static void keep(ServerLevel level, VehicleDriver pilot, Vec3 point, int radius) {
        BlockPos pos = BlockPos.containing(point);
        if (level.getWorldBorder().isWithinBounds(pos)) {
            level.getChunkSource().addRegionTicket(FLIGHT, new ChunkPos(pos), radius, pilot.getUUID());
        }
    }
}

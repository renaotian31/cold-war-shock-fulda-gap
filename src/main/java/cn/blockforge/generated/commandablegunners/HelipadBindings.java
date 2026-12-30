package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.ArcheryRangeEntity;
import cn.blockforge.generated.entity_walls.SiegeWorkshopEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;

/** 两端都按实体 UUID 记录；飞机飞远、切换维度或卸载区块时不释放生产位。 */
public final class HelipadBindings extends SavedData {
    // 机场和停机坪共用原有存档，保留旧版停机坪的绑定记录。
    private final BiMap<UUID, UUID> aircraftBySite = HashBiMap.create();
    public static final int PRODUCTION_CAPACITY = 1;

    public static boolean supports(WallEntity site) {
        return (site instanceof SiegeWorkshopEntity && Helipad.matches(site))
                || (site instanceof ArcheryRangeEntity && NatoAirport.matches(site));
    }

    private static HelipadBindings get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(HelipadBindings::load,
                HelipadBindings::new, "commandable_gunners_helipad_bindings");
    }

    private static HelipadBindings load(CompoundTag tag) {
        var data = new HelipadBindings();
        for (String key : tag.getAllKeys()) {
            if (!tag.hasUUID(key)) continue;
            try {
                UUID site = UUID.fromString(key);
                UUID aircraft = tag.getUUID(key);
                if (!data.aircraftBySite.containsValue(aircraft)) data.aircraftBySite.put(site, aircraft);
            } catch (IllegalArgumentException ignored) { }
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        aircraftBySite.forEach((pad, aircraft) -> tag.putUUID(pad.toString(), aircraft));
        return tag;
    }

    public static boolean occupied(WallEntity site) {
        if (!supports(site)) return false;
        if (site.level() instanceof ServerLevel level) return get(level).aircraftBySite.containsKey(site.getUUID());
        return site instanceof Helipad.Side state && state.cg$aircraftOccupied();
    }

    static void bind(ServerLevel level, WallEntity site, VehicleEntity aircraft) {
        var data = get(level);
        data.aircraftBySite.put(site.getUUID(), aircraft.getUUID());
        data.setDirty();
        if (site instanceof Helipad.Side state) state.cg$setAircraftOccupied(true);
    }

    public static void aircraftLost(VehicleEntity aircraft) {
        if (!(aircraft.level() instanceof ServerLevel level)) return;
        var data = get(level);
        UUID origin = data.aircraftBySite.inverse().remove(aircraft.getUUID());
        if (origin == null) return;
        data.setDirty();
        for (ServerLevel dimension : level.getServer().getAllLevels()) {
            if (dimension.getEntity(origin) instanceof Helipad.Side state) {
                state.cg$setAircraftOccupied(false);
                break;
            }
        }
    }

    static void join(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel)) return;
        var entity = event.getEntity();
        if (entity instanceof WallEntity site && supports(site) && site instanceof Helipad.Side state) {
            state.cg$setAircraftOccupied(occupied(site));
        } else if (entity instanceof VehicleEntity aircraft && aircraft.isWreck()) {
            aircraftLost(aircraft);
        }
    }

    static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var entity = event.getEntity();
        var reason = entity.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return;
        if (entity instanceof VehicleEntity aircraft) {
            aircraftLost(aircraft);
        } else if (entity instanceof SiegeWorkshopEntity || entity instanceof ArcheryRangeEntity) {
            var data = get(level);
            if (data.aircraftBySite.remove(entity.getUUID()) != null) data.setDirty();
        }
    }
}

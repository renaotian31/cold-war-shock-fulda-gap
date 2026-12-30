package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.RtsFactionClient;
import cn.blockforge.generated.commandablegunners.mixin.NatoWarCrewAccess;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.ModItems;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.WallSize;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** 世界级名册：建筑和已生产的兵不会因为离开视野或卸载区块而腾出名额。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class RtsCapacity extends SavedData {
    private static final int BUILDINGS_PER_PLANT = 3;
    private static final int UNITS_PER_BARRACKS = 6;
    private static final int VEHICLES_PER_DEPOT = 3;
    private static final String SOURCE = "CGBarracksSource";
    private static final String VEHICLE_OWNER = "CGNatoVehicleOwner";
    private static final String COMMAND_VEHICLE = "CGCommandPostVehicle";
    public static final String VEHICLE_LOCK = "message.commandable_gunners.vehicle_capacity.full";

    private record Owner(String name, UUID id) {
        static Owner of(Entity entity) { return new Owner(FactionTags.dataOf(entity).owner, FactionTags.ownerUuidOf(entity)); }
        boolean known() { return id != null || !name.isEmpty(); }
        boolean matches(Owner other) {
            return id != null && other.id != null ? id.equals(other.id) : !name.isEmpty() && name.equals(other.name);
        }
        static Owner load(CompoundTag tag) {
            return new Owner(tag.getString("Owner"), tag.hasUUID("OwnerId") ? tag.getUUID("OwnerId") : null);
        }
        void save(CompoundTag tag) {
            tag.putString("Owner", name);
            if (id != null) tag.putUUID("OwnerId", id);
        }
    }

    private record Site(Owner owner, boolean power, RtsFaction powerSide, RtsFaction fuel,
                        boolean barracks, int pilotFacility, boolean upgraded, RtsFaction researchSide) {
        int bonus() { return upgraded ? 2 : 0; }
    }
    private record ProducedVehicle(Owner owner, RtsFaction side) {}
    private record ResearchOwner(Owner owner, RtsFaction side) {}
    private record Research(int level, UUID activeSite) {
        int flags() { return level | (activeSite == null ? 0 : RtsResearch.BUSY); }
    }
    private static final Research NO_RESEARCH = new Research(0, null);

    public record Status(int used, int max, int natoVehicles, int natoVehicleMax, int warsawVehicles, int warsawVehicleMax,
                         int population, int populationMax, int pilotFacilities, int powerSides, int resourcePoints,
                         int researchFlags) {
        public int research(RtsFaction side) { return (researchFlags >>> researchShift(side)) & 15; }
        public boolean full() { return used >= max; }
        public boolean hasPower(RtsFaction side) { return side != RtsFaction.NONE && (powerSides & (1 << side.ordinal())) != 0; }
        public boolean vehiclesFull(RtsFaction side) {
            return switch (side) {
                case NATO -> natoVehicles >= natoVehicleMax;
                case WARSAW -> warsawVehicles >= warsawVehicleMax;
                default -> false;
            };
        }

        public Component notice() {
            return Component.translatable("message.commandable_gunners.build_capacity.full", used, max);
        }
    }

    private final Map<UUID, Site> buildings = new HashMap<>();
    // 单独记录每座堆场的下一次收入，区块卸载、重进游戏和跨维度都不重置计时。
    private final Map<UUID, Long> resourceGenerators = new HashMap<>();
    private final Map<UUID, ProducedVehicle> vehicles = new HashMap<>();
    private final Map<UUID, Set<UUID>> troops = new HashMap<>();
    private final Map<ResearchOwner, Research> research = new HashMap<>();
    private final Map<ServerPlayer, Status> lastSent = new WeakHashMap<>();

    /** 只有两阵营的指挥所和发电设施豁免，不能把共用模板的储油田也算进去。 */
    public static boolean consumesPower(WallItem item) {
        if (item instanceof WarsawBuildingItem warsaw) {
            return warsaw.getWallSize() != WallSize.TOWN_CENTER && !warsaw.isPowerStation();
        }
        return item != ModItems.TOWN_CENTER.orElse(null) && item != ModItems.MONASTERY.orElse(null);
    }

    public static Status status(ServerPlayer player) {
        return get(player.server).status(new Owner(player.getGameProfile().getName(), player.getUUID()), -1);
    }

    private Status status(Owner owner, int points) {
        int used = 0, max = 0, natoMax = 0, warsawMax = 0, nato = 0, warsaw = 0;
        int population = 0, populationMax = 0, pilotFacilities = 0, powerSides = 0;
        int tech = research(owner, RtsFaction.NATO).flags() | (research(owner, RtsFaction.WARSAW).flags() << researchShift(RtsFaction.WARSAW));
        for (var entry : buildings.entrySet()) {
            Site site = entry.getValue();
            if (!site.owner.matches(owner)) continue;
            pilotFacilities |= site.pilotFacility;
            if (site.researchSide != RtsFaction.NONE) tech |= RtsResearch.CENTER << researchShift(site.researchSide);
            var living = troops.get(entry.getKey());
            if (living != null) population += living.size();
            if (site.barracks || living != null) populationMax += UNITS_PER_BARRACKS;
            if (site.power) {
                max += BUILDINGS_PER_PLANT + site.bonus();
                powerSides |= 1 << site.powerSide.ordinal();
            } else used++;
            if (site.fuel == RtsFaction.NATO) natoMax += VEHICLES_PER_DEPOT + site.bonus();
            else if (site.fuel == RtsFaction.WARSAW) warsawMax += VEHICLES_PER_DEPOT + site.bonus();
        }
        for (ProducedVehicle vehicle : vehicles.values()) {
            if (!vehicle.owner.matches(owner)) continue;
            if (vehicle.side == RtsFaction.NATO) nato++;
            else if (vehicle.side == RtsFaction.WARSAW) warsaw++;
        }
        return new Status(used, max, nato, natoMax, warsaw, warsawMax, population, populationMax, pilotFacilities, powerSides, points, tech);
    }

    private static int researchShift(RtsFaction side) { return side == RtsFaction.WARSAW ? 4 : 0; }

    private ResearchOwner researchKey(Owner owner, RtsFaction side) {
        var exact = new ResearchOwner(owner, side);
        if (research.containsKey(exact)) return exact;
        for (var key : research.keySet()) if (key.side == side && key.owner.matches(owner)) return key;
        return exact;
    }

    private Research research(Owner owner, RtsFaction side) {
        return research.getOrDefault(researchKey(owner, side), NO_RESEARCH);
    }

    static boolean researchOwnerKnown(WallEntity site) { return Owner.of(site).known(); }

    static int completedResearchLevel(WallEntity site) {
        if (site.level() instanceof ServerLevel level) {
            return get(level.getServer()).research(Owner.of(site), producerSide(site)).level();
        }
        return researchState(site) & RtsResearch.LEVEL_MASK;
    }

    static int researchState(WallEntity site) {
        var side = producerSide(site);
        if (!(site.level() instanceof ServerLevel level)) {
            var status = RtsFactionClient.capacity();
            return status == null ? 0 : status.research(side);
        }
        var data = get(level.getServer());
        var owner = Owner.of(site);
        int flags = data.research(owner, side).flags();
        for (var other : data.buildings.values()) {
            if (other.researchSide == side && other.owner.matches(owner)) return flags | RtsResearch.CENTER;
        }
        return flags;
    }

    public static void startResearch(WallEntity site, int requested) {
        if (RtsResearch.isCenter(site) && site.level() instanceof ServerLevel level) {
            var data = get(level.getServer());
            var key = data.researchKey(Owner.of(site), producerSide(site));
            var progress = data.research.getOrDefault(key, NO_RESEARCH);
            if (key.owner.known() && progress.level + 1 == requested && progress.activeSite == null) {
                data.research.put(key, new Research(progress.level, site.getUUID()));
                data.setDirty();
            }
        }
    }

    public static boolean finishResearch(WallEntity site, int requested) {
        if (!RtsResearch.isCenter(site) || !site.isAlive() || !(site.level() instanceof ServerLevel level)) return false;
        var data = get(level.getServer());
        var key = data.researchKey(Owner.of(site), producerSide(site));
        var progress = data.research.getOrDefault(key, NO_RESEARCH);
        if (progress.level + 1 != requested || !site.getUUID().equals(progress.activeSite)) return false;
        data.research.put(key, new Research(requested, null));
        data.setDirty();
        site.playUpgradeDoneSound();
        return true;
    }

    public static void cancelResearch(WallEntity site) {
        if (RtsResearch.isCenter(site) && site.level() instanceof ServerLevel level) {
            get(level.getServer()).releaseResearch(site.getUUID());
        }
    }

    private void releaseResearch(UUID siteId) {
        for (var it = research.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var progress = entry.getValue();
            if (!siteId.equals(progress.activeSite)) continue;
            if (progress.level == 0) it.remove();
            else entry.setValue(new Research(progress.level, null));
            setDirty();
        }
    }

    public static boolean pilotFacilityMissing(WallEntity barracks, UnitProduction entry) {
        var required = BarracksRoster.PilotFacility.required(entry);
        if (required == null) return false;
        int bit = required.bit();
        if (!(barracks.level() instanceof ServerLevel level)) {
            var status = RtsFactionClient.capacity();
            return status == null || (status.pilotFacilities() & bit) == 0;
        }
        var owner = Owner.of(barracks);
        // 名册只记完工且存活的设施，卸载区块不会把已有建筑当成被拆除。
        for (var site : get(level.getServer()).buildings.values()) {
            if ((site.pilotFacility & bit) != 0 && site.owner.matches(owner)) return false;
        }
        return true;
    }

    private static RtsFaction producerSide(WallEntity site) {
        int pad = Helipad.side(site);
        if (pad == Helipad.NATO) return RtsFaction.NATO;
        if (pad == Helipad.WARSAW) return RtsFaction.WARSAW;
        return WarsawBuilding.isWarsaw(site) ? RtsFaction.WARSAW : RtsFaction.NATO;
    }

    public static boolean controlsVehicle(WallEntity site, UnitProduction entry) {
        if (entry == null) return false;
        if (entry.building() == UnitProduction.Building.ARCHERY_RANGE) return NatoAirport.accepts(site, entry);
        int pad = Helipad.side(site);
        return pad != 0 ? HelipadRoster.accepts(pad, entry) : NatoFactoryRoster.accepts(site, entry);
    }

    public static boolean vehicleLocked(WallEntity site) {
        if (NatoCommandSite.matches(site)) return false;
        var side = producerSide(site);
        if (site.level().isClientSide) {
            var status = RtsFactionClient.capacity();
            return status != null && status.vehiclesFull(side);
        }
        if (!(site.level() instanceof ServerLevel level)) return false;
        // 华约的自动阵营基地不靠玩家建造储油田，保留原来的自动生产规则。
        if (side == RtsFaction.WARSAW && NatoWarCrewAccess.cg$isManaged(site)) return false;
        var owner = Owner.of(site);
        return owner.known() && get(level.getServer()).status(owner, -1).vehiclesFull(side);
    }

    static void registerVehicle(WallEntity producer, VehicleEntity vehicle) {
        if (NatoCommandSite.matches(producer)) {
            // 标记随车存档，避免重新加载时被旧车迁移逻辑计入储油厂名额。
            vehicle.getPersistentData().putBoolean(COMMAND_VEHICLE, true);
            return;
        }
        registerVehicle(Owner.of(producer), producerSide(producer), vehicle);
    }

    private static void registerVehicle(Owner owner, RtsFaction side, VehicleEntity vehicle) {
        if (!owner.known()) return;
        var tag = new CompoundTag();
        owner.save(tag);
        tag.putBoolean("Warsaw", side == RtsFaction.WARSAW);
        vehicle.getPersistentData().put(VEHICLE_OWNER, tag);
        updateVehicle(vehicle);
    }

    public static boolean isTrackedVehicle(VehicleEntity vehicle) {
        return vehicle.getPersistentData().contains(VEHICLE_OWNER, Tag.TAG_COMPOUND);
    }

    static boolean isProducedVehicle(Entity entity) {
        return entity instanceof VehicleEntity vehicle && (isTrackedVehicle(vehicle)
                || vehicle.getPersistentData().getBoolean(COMMAND_VEHICLE));
    }

    public static void updateVehicle(VehicleEntity vehicle) {
        if (!(vehicle.level() instanceof ServerLevel level) || !isTrackedVehicle(vehicle)) return;
        var data = get(level.getServer());
        if (vehicle.isWreck() || !vehicle.isAlive()) {
            data.removeVehicle(vehicle);
            return;
        }
        var tag = vehicle.getPersistentData().getCompound(VEHICLE_OWNER);
        var owner = Owner.load(tag);
        var produced = new ProducedVehicle(owner, vehicleSide(tag));
        if (owner.known() && !produced.equals(data.vehicles.put(vehicle.getUUID(), produced))) data.setDirty();
    }

    private static RtsFaction vehicleSide(CompoundTag tag) {
        // 旧存档只记录了北约载具，没有阵营字段。
        return tag.getBoolean("Warsaw") ? RtsFaction.WARSAW : RtsFaction.NATO;
    }

    private void removeVehicle(Entity vehicle) {
        if (vehicles.remove(vehicle.getUUID()) != null) setDirty();
    }

    public static int vacancies(WallEntity site) {
        if (!site.getWallSize().isBarracks() || !(site.level() instanceof ServerLevel level)) return UNITS_PER_BARRACKS;
        var living = get(level.getServer()).troops.get(site.getUUID());
        return living == null ? UNITS_PER_BARRACKS : Math.max(0, UNITS_PER_BARRACKS - living.size());
    }

    public static Entity markTrainee(WallEntity site, Entity unit) {
        if (site.getWallSize().isBarracks()) {
            unit.getPersistentData().putUUID(SOURCE, site.getUUID());
            if (unit instanceof Mob mob) mob.setPersistenceRequired();
        }
        return unit;
    }

    static boolean trainedAtBarracks(Entity unit) {
        return unit.getPersistentData().hasUUID(SOURCE);
    }

    // 主动解散使用 discard，不触发死亡；只有确认解散才释放名额，收纳和读档不释放。
    static void dismissTrainee(Entity unit) {
        if (trainedAtBarracks(unit) && unit.level() instanceof ServerLevel level) {
            get(level.getServer()).remove(unit);
        }
    }

    static boolean trackedOwnerMatches(VehicleEntity vehicle, ServerPlayer player) {
        var owner = Owner.load(vehicle.getPersistentData().getCompound(VEHICLE_OWNER));
        return owner.matches(new Owner(player.getGameProfile().getName(), player.getUUID()));
    }

    public static void registerTrainee(Entity unit) {
        if (unit == null || !unit.isAlive() || !unit.getPersistentData().hasUUID(SOURCE)
                || !(unit.level() instanceof ServerLevel level)) return;
        RtsCapacity data = get(level.getServer());
        if (data.troops.computeIfAbsent(unit.getPersistentData().getUUID(SOURCE), id -> new HashSet<>())
                .add(unit.getUUID())) data.setDirty();
    }

    public static boolean finishUpgrade(WallEntity building, UnitProduction entry) {
        if (!(building.level() instanceof ServerLevel level) || !building.isAlive()
                || !entry.entityId().equals(FacilityUpgrade.order(building))) return false;
        // 已完成的订单即使重试也不能重复叠加。立刻刷新名册，不等区块重载。
        ((FacilityUpgrade)building).cg$setUpgraded(true);
        get(level.getServer()).updateBuilding(building);
        return true;
    }

    private void updateBuilding(WallEntity building) {
        UUID id = building.getUUID();
        WallSize size = building.getWallSize();
        boolean commandPost = size == WallSize.TOWN_CENTER || size == WallSize.UNFINISHED_TOWN_CENTER;
        boolean powerPlant = (size == WallSize.MONASTERY || size == WallSize.UNFINISHED_MONASTERY)
                && (!WarsawBuilding.isWarsaw(building) || WarsawBuilding.powerStation(building));
        boolean power = powerPlant && size == WallSize.MONASTERY;
        // 普通工地开工即占名额；发电站工地不占名额，但完工后才供电。
        Owner owner = Owner.of(building);
        if (!building.isAlive() || commandPost || (powerPlant && !power) || !owner.known()) {
            removeBuilding(id);
            return;
        }
        RtsFaction powerSide = !power ? RtsFaction.NONE : WarsawBuilding.isWarsaw(building) ? RtsFaction.WARSAW : RtsFaction.NATO;
        RtsFaction fuel = NatoFuelDepot.finished(building) ? RtsFaction.NATO
                : size == WallSize.MONASTERY && !powerPlant ? RtsFaction.WARSAW : RtsFaction.NONE;
        RtsFaction researchSide = RtsResearch.isCenter(building) ? producerSide(building) : RtsFaction.NONE;
        Site site = new Site(owner, power, powerSide, fuel, size.isBarracks(), BarracksRoster.PilotFacility.completedBit(building),
                FacilityUpgrade.upgraded(building), researchSide);
        if (!site.equals(buildings.put(id, site))) setDirty();
        if (building instanceof ResourceGenerator.Yard && building.level() instanceof ServerLevel level) {
            long due = level.getServer().overworld().getGameTime() + ResourceGenerator.INTERVAL;
            if (resourceGenerators.putIfAbsent(id, due) == null) setDirty();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getEntity() instanceof WallEntity building) {
            var data = get(level.getServer());
            data.updateBuilding(building);
            // 读档时如果没有恢复队列，不能让旧的占用标记继续锁住科技。
            if (RtsResearch.isCenter(building)) {
                var queue = building.productionQueue();
                if (queue == null || queue.isEmpty()) data.releaseResearch(building.getUUID());
            }
        } else if (event.getEntity() instanceof VehicleEntity vehicle) {
            if (vehicle.getPersistentData().getBoolean(COMMAND_VEHICLE)) return;
            if (event.loadedFromDisk() && !isTrackedVehicle(vehicle) && !vehicle.isWreck() && VehicleCrew.crewIssued(vehicle)) {
                // 旧版建筑成品会复制建筑归属；直接从物品部署的车没有这份归属。
                String id = net.minecraft.world.entity.EntityType.getKey(vehicle.getType()).toString();
                if (NatoFactoryRoster.contains(id) || HelipadRoster.isHelicopterRow(id)) {
                    boolean warsaw = NatoFactoryRoster.WARSAW.stream().anyMatch(v -> v.entityId().equals(id))
                            || HelipadRoster.isWarsawHelicopter(id);
                    registerVehicle(Owner.of(vehicle), warsaw ? RtsFaction.WARSAW : RtsFaction.NATO, vehicle);
                }
            } else {
                updateVehicle(vehicle);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        if (entity instanceof VehicleEntity) get(level.getServer()).removeVehicle(entity);
        else if (entity instanceof WallEntity || entity.getPersistentData().hasUUID(SOURCE)) {
            get(level.getServer()).remove(entity);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || entity.getRemovalReason() == null
                || !entity.getRemovalReason().shouldDestroy()) return;
        // 工地取消和完工转换都移除旧实体。士兵被收纳或转移时不能腾出兵营名额。
        if (entity instanceof VehicleEntity) get(level.getServer()).removeVehicle(entity);
        else if (entity instanceof WallEntity || (entity.getRemovalReason() == Entity.RemovalReason.KILLED
                && entity.getPersistentData().hasUUID(SOURCE))) {
            get(level.getServer()).remove(entity);
        }
    }

    private void removeBuilding(UUID id) {
        Site removed = buildings.remove(id);
        if (removed != null && removed.researchSide != RtsFaction.NONE) releaseResearch(id);
        if (resourceGenerators.remove(id) != null || removed != null) setDirty();
    }

    private void remove(Entity entity) {
        UUID id = entity.getUUID();
        if (entity instanceof WallEntity) {
            removeBuilding(id);
            if (troops.remove(id) != null) setDirty();
        } else {
            UUID source = entity.getPersistentData().getUUID(SOURCE);
            Set<UUID> living = troops.get(source);
            if (living != null && living.remove(id)) {
                if (living.isEmpty()) troops.remove(source);
                setDirty();
            }
        }
    }

    @SubscribeEvent
    public static void payResourceIncome(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        var data = get(server);
        long now = server.overworld().getGameTime();
        Map<ServerPlayer, Integer> income = null;
        for (var timer : data.resourceGenerators.entrySet()) {
            long due = timer.getValue();
            if (now < due) continue;
            timer.setValue(now + ResourceGenerator.INTERVAL - (now - due) % ResourceGenerator.INTERVAL);
            data.setDirty();
            // 离线不堆积工资；在线时不要求站在建筑附近，也不会发给同阵营的其他玩家。
            var site = data.buildings.get(timer.getKey());
            if (site == null) continue;
            var owner = site.owner();
            var player = owner.id == null ? server.getPlayerList().getPlayerByName(owner.name) : server.getPlayerList().getPlayer(owner.id);
            if (player != null && player.isAlive() && !player.isSpectator()) {
                if (income == null) income = new HashMap<>();
                income.merge(player, ResourceGenerator.INCOME, (a, b) -> Math.min(a + b, RtsResources.PRODUCTION_LIMIT));
            }
        }
        if (income != null) income.forEach(RtsResources::depositIncome);
    }

    @SubscribeEvent
    public static void sync(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 10 != 0) return;
        RtsCapacity data = get(player.server);
        var stock = ResourceStation.stock(player, false);
        if (stock != null) stock.refill();
        int points = RtsFactionData.choice(player) == RtsFaction.NONE ? -1 : RtsResources.balance(player);
        Status now = data.status(new Owner(player.getGameProfile().getName(), player.getUUID()), points);
        if (!now.equals(data.lastSent.put(player, now))) {
            EnemyUnitPacket.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), now);
        }
    }

    static void register(SimpleChannel channel) {
        channel.messageBuilder(Status.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeVarInt(msg.used()).writeVarInt(msg.max())
                        .writeVarInt(msg.natoVehicles()).writeVarInt(msg.natoVehicleMax())
                        .writeVarInt(msg.warsawVehicles()).writeVarInt(msg.warsawVehicleMax())
                        .writeVarInt(msg.population()).writeVarInt(msg.populationMax()).writeVarInt(msg.pilotFacilities())
                        .writeVarInt(msg.powerSides()).writeVarInt(msg.resourcePoints()).writeVarInt(msg.researchFlags()))
                .decoder(buf -> new Status(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt(), buf.isReadable() ? buf.readVarInt() : -1,
                        buf.isReadable() ? buf.readVarInt() : 0, buf.isReadable() ? buf.readVarInt() : 0,
                        buf.isReadable() ? buf.readVarInt() : 0, buf.isReadable() ? buf.readVarInt() : -1,
                        buf.isReadable() ? buf.readVarInt() : 0))
                .consumerMainThread((msg, ctx) -> RtsFactionClient.receiveCapacity(msg)).add();
    }

    private static RtsCapacity get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RtsCapacity::load, RtsCapacity::new,
                "commandable_gunners_rts_capacity");
    }

    private static RtsCapacity load(CompoundTag tag) {
        RtsCapacity data = new RtsCapacity();
        for (Tag entry : tag.getList("Buildings", Tag.TAG_COMPOUND)) {
            CompoundTag value = (CompoundTag)entry;
            if (!value.hasUUID("Id")) continue;
            UUID id = value.getUUID("Id");
            data.buildings.put(id, new Site(Owner.load(value), value.getBoolean("Power"), RtsFaction.ofId(value.getInt("PowerSide")),
                    value.getBoolean("WarsawOil") ? RtsFaction.WARSAW : value.getBoolean("Fuel") ? RtsFaction.NATO : RtsFaction.NONE,
                    value.getBoolean("IsBarracks"), value.getInt("PilotFacility"), value.getBoolean("Upgraded"),
                    RtsFaction.ofId(value.getInt("ResearchSide"))));
            long due = value.getLong("NextResourceIncome");
            if (due > 0) data.resourceGenerators.put(id, due);
        }
        for (Tag entry : tag.getList("Vehicles", Tag.TAG_COMPOUND)) {
            var value = (CompoundTag)entry;
            if (value.hasUUID("Id")) data.vehicles.put(value.getUUID("Id"), new ProducedVehicle(Owner.load(value), vehicleSide(value)));
        }
        for (Tag entry : tag.getList("Barracks", Tag.TAG_COMPOUND)) {
            CompoundTag value = (CompoundTag)entry;
            if (!value.hasUUID("Id")) continue;
            Set<UUID> living = new HashSet<>();
            for (Tag unit : value.getList("Units", Tag.TAG_INT_ARRAY)) living.add(NbtUtils.loadUUID(unit));
            if (!living.isEmpty()) data.troops.put(value.getUUID("Id"), living);
        }
        for (Tag entry : tag.getList("Research", Tag.TAG_COMPOUND)) {
            var value = (CompoundTag)entry;
            var owner = Owner.load(value);
            var side = RtsFaction.ofId(value.getInt("Side"));
            if (!owner.known() || side == RtsFaction.NONE) continue;
            int completed = Math.max(0, Math.min(2, value.getInt("Level")));
            UUID active = value.hasUUID("ActiveSite") ? value.getUUID("ActiveSite") : null;
            if (completed > 0 || active != null) data.research.put(new ResearchOwner(owner, side), new Research(completed, active));
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        ListTag sites = new ListTag();
        buildings.forEach((id, site) -> {
            CompoundTag value = new CompoundTag();
            value.putUUID("Id", id);
            site.owner.save(value);
            value.putBoolean("Power", site.power);
            if (site.powerSide != RtsFaction.NONE) value.putInt("PowerSide", site.powerSide.ordinal());
            Long due = resourceGenerators.get(id);
            if (due != null) value.putLong("NextResourceIncome", due);
            if (site.upgraded) value.putBoolean("Upgraded", true);
            if (site.barracks) value.putBoolean("IsBarracks", true);
            if (site.pilotFacility != 0) value.putInt("PilotFacility", site.pilotFacility);
            if (site.researchSide != RtsFaction.NONE) value.putInt("ResearchSide", site.researchSide.ordinal());
            if (site.fuel == RtsFaction.NATO) value.putBoolean("Fuel", true);
            if (site.fuel == RtsFaction.WARSAW) value.putBoolean("WarsawOil", true);
            sites.add(value);
        });
        tag.put("Buildings", sites);
        ListTag produced = new ListTag();
        vehicles.forEach((id, vehicle) -> {
            var value = new CompoundTag();
            value.putUUID("Id", id);
            vehicle.owner.save(value);
            if (vehicle.side == RtsFaction.WARSAW) value.putBoolean("Warsaw", true);
            produced.add(value);
        });
        tag.put("Vehicles", produced);
        ListTag barracks = new ListTag();
        troops.forEach((id, living) -> {
            CompoundTag value = new CompoundTag();
            value.putUUID("Id", id);
            ListTag units = new ListTag();
            living.forEach(unit -> units.add(NbtUtils.createUUID(unit)));
            value.put("Units", units);
            barracks.add(value);
        });
        tag.put("Barracks", barracks);
        var tech = new ListTag();
        research.forEach((key, progress) -> {
            var value = new CompoundTag();
            key.owner.save(value);
            value.putInt("Side", key.side.ordinal());
            value.putInt("Level", progress.level);
            if (progress.activeSite != null) value.putUUID("ActiveSite", progress.activeSite);
            tech.add(value);
        });
        tag.put("Research", tech);
        return tag;
    }
}

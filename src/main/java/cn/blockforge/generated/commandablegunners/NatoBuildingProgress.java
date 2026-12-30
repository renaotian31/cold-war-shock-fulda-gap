package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallLoadTracker;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

public final class NatoBuildingProgress {
    private static final int COMMAND = 1 << 20, POWER = 1 << 21, BARRACKS = 1 << 22,
            FACTORY = 1 << 23, RESEARCH = 1 << 24, AIRPORT = 1 << 25;
    // 低 20 位由原建筑系统使用。北约占第 20～25 位，华约占第 26～31 位。
    private static final int WARSAW_SHIFT = 6;

    public static int forSide(int flags, boolean warsaw) {
        return warsaw ? flags << WARSAW_SHIFT : flags;
    }

    public static int trainingBit(String path) {
        return switch (path) {
            case "nato_vehicle_factory" -> FACTORY;
            case "nato_airport" -> AIRPORT;
            case "warsaw_vehicle_factory" -> FACTORY << WARSAW_SHIFT;
            case "warsaw_airport" -> AIRPORT << WARSAW_SHIFT;
            default -> 0;
        };
    }

    public static String trainingHint(String gate) {
        if (gate == null || !gate.startsWith(GeneratedMod.MOD_ID + ":")) return null;
        String path = gate.substring(GeneratedMod.MOD_ID.length() + 1);
        if (trainingBit(path) == 0) return null;
        String side = path.startsWith("warsaw_") ? "warsaw" : "nato";
        return "message.commandable_gunners." + side + "_build." + (path.endsWith("_airport") ? "airport" : "factory");
    }

    private NatoBuildingProgress() {}

    public static boolean airportConstructionLocked(RtsBuildEntry entry) {
        // 两边复用同一份机场尺寸和模板，只有华约的建造入口仍关闭。
        return entry != null && entry.name().equals("WARSAW_AIRPORT");
    }

    public static Component airportConstructionNotice() {
        return Component.translatable("message.commandable_gunners.airport_construction_locked");
    }

    public static int required(Enum<?> building) {
        if (building == null) return 0;
        if (building instanceof RtsBuildEntry entry) building = WarsawBuildingItem.baseEntry(entry);
        return switch (building.name()) {
            case "MONASTERY", "BARRACKS", "NATO_FUEL_DEPOT" -> COMMAND;
            case "STABLE" -> POWER | BARRACKS;
            case "RESEARCH_CENTER" -> FACTORY;
            case "ARCHERY_RANGE" -> RESEARCH;
            default -> 0;
        };
    }

    public static int required(RtsBuildEntry entry, WallSize size) {
        int required = required(entry);
        return required != 0 ? required : required(size);
    }

    public static boolean locked(int required, int owned) { return (owned & required) != required; }

    public static boolean hasCommandPost(net.minecraft.server.level.ServerPlayer player, RtsFaction side) {
        if (side == RtsFaction.NONE) return false;
        int owned = completed(player.server, player.getGameProfile().getName(), player.getUUID());
        return !locked(forSide(COMMAND, side == RtsFaction.WARSAW), owned);
    }

    public static Component notice(int required) {
        return notice(required, false);
    }

    public static Component notice(int required, boolean warsaw) {
        String key = switch (required) {
            case COMMAND -> "command";
            case POWER | BARRACKS -> "power_barracks";
            case FACTORY -> "factory";
            case RESEARCH -> "research";
            default -> throw new IllegalArgumentException("Unexpected prerequisites");
        };
        String prefix = warsaw ? "message.commandable_gunners.warsaw_build." : "message.commandable_gunners.nato_build.";
        return Component.translatable(prefix + key);
    }

    public static int completedBit(net.minecraft.world.entity.Entity building) {
        if (!building.isAlive() || building.isRemoved()) return 0;
        int flag = switch (NatoBuildingCollision.path(building)) {
            case "town_center" -> COMMAND;
            case "monastery" -> WarsawBuilding.powerStation(building) ? 0 : POWER;
            case "barracks" -> BARRACKS;
            case "stable" -> FACTORY;
            case "research_center" -> RESEARCH;
            case "archery_range" -> AIRPORT;
            default -> 0;
        };
        return forSide(flag, WarsawBuilding.isWarsaw(building));
    }

    public static int completed(MinecraftServer server, String owner, UUID uuid) {
        if (server == null || owner == null || owner.isEmpty()) return 0;
        int found = 0;
        for (var level : server.getAllLevels()) for (var building : WallLoadTracker.loadedBuildings(level)) {
            int bit = completedBit(building);
            if (bit == 0 || (found & bit) != 0) continue;
            UUID actual = FactionTags.ownerUuidOf(building);
            if (uuid != null && actual != null ? uuid.equals(actual) : owner.equals(FactionTags.dataOf(building).owner)) {
                found |= bit;
            }
        }
        return found;
    }
}

package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.RtsFactionClient;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 世界级存档按玩家 UUID 保存阵营，跨维度、死亡和重连都使用同一记录。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class RtsFactionData extends SavedData {
    private static final int STARTING_ENGINEERS = 2;
    private static final String PENDING = "PendingEngineers";
    private final Map<UUID, RtsFaction> choices = new HashMap<>();
    private final Map<UUID, Integer> pendingEngineers = new HashMap<>();

    private static RtsFactionData load(CompoundTag tag) {
        RtsFactionData data = new RtsFactionData();
        // 旧存档只有阵营，没有待发名额，不给已选过阵营的玩家追发。
        CompoundTag pending = tag.getCompound(PENDING);
        for (String key : tag.getAllKeys()) {
            if (PENDING.equals(key)) continue;
            try {
                RtsFaction choice = RtsFaction.ofId(tag.getInt(key));
                if (choice == RtsFaction.NONE) continue;
                UUID id = UUID.fromString(key);
                data.choices.put(id, choice);
                int remaining = pending.getInt(key);
                if (remaining > 0 && remaining <= STARTING_ENGINEERS) data.pendingEngineers.put(id, remaining);
            } catch (IllegalArgumentException ignored) {}
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        choices.forEach((uuid, choice) -> tag.putInt(uuid.toString(), choice.ordinal()));
        CompoundTag pending = new CompoundTag();
        pendingEngineers.forEach((id, count) -> pending.putInt(id.toString(), count));
        tag.put(PENDING, pending);
        return tag;
    }

    private void deployEngineers(ServerPlayer player) {
        UUID id = player.getUUID();
        int remaining = pendingEngineers.getOrDefault(id, 0);
        while (remaining > 0 && StartingEngineers.deployOne(player, choices.get(id), STARTING_ENGINEERS - remaining)) {
            // 只在成功加入世界后扣掉一个名额，阵亡或解散不补发。
            if (--remaining == 0) pendingEngineers.remove(id);
            else pendingEngineers.put(id, remaining);
            setDirty();
        }
    }

    @SubscribeEvent
    public static void retryEngineers(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 40 != 0 || !player.isAlive() || player.isSpectator()) return;
        get(player).deployEngineers(player);
    }

    private static RtsFactionData get(ServerPlayer player) {
        return player.getServer().overworld().getDataStorage().computeIfAbsent(RtsFactionData::load,
                RtsFactionData::new, "commandable_gunners_rts_factions");
    }

    public static RtsFaction choice(ServerPlayer player) {
        return get(player).choices.getOrDefault(player.getUUID(), RtsFaction.NONE);
    }

    public static boolean permits(ServerPlayer player, RtsBuildEntry entry) {
        if (player.isCreative()) return true;
        RtsFaction choice = choice(player);
        if (RtsFaction.allows(choice, entry)) return true;
        player.displayClientMessage(Component.translatable(choice == RtsFaction.NONE
                ? "message.commandable_gunners.faction.choose_first" : "message.commandable_gunners.faction.other_side"), true);
        return false;
    }

    public record Request(int side) {} // 0 查询，1 北约，2 华约
    public record Sync(int side) {}

    static void register(SimpleChannel channel) {
        channel.messageBuilder(Request.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, b) -> b.writeByte(p.side())).decoder(b -> new Request(b.readUnsignedByte()))
                .consumerMainThread((packet, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player == null) return;
                    RtsFactionData data = get(player);
                    RtsFaction requested = RtsFaction.ofId(packet.side());
                    if (requested != RtsFaction.NONE && !player.isSpectator() && player.isAlive()
                            && !data.choices.containsKey(player.getUUID())) {
                        data.choices.put(player.getUUID(), requested);
                        data.pendingEngineers.put(player.getUUID(), STARTING_ENGINEERS);
                        data.setDirty();
                        // 阵营只可首次选择；起始资源不会因重连、重生或更新旧存档重发。
                        RtsResources.credit(player, RtsResources.STARTING_POINTS);
                        data.deployEngineers(player);
                    }
                    channel.send(PacketDistributor.PLAYER.with(() -> player), new Sync(choice(player).ordinal()));
                }).add();
        channel.messageBuilder(Sync.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p, b) -> b.writeByte(p.side())).decoder(b -> new Sync(b.readUnsignedByte()))
                .consumerMainThread((packet, context) -> RtsFactionClient.receive(RtsFaction.ofId(packet.side()))).add();
    }

    public static void request(RtsFaction choice) {
        EnemyUnitPacket.CHANNEL.sendToServer(new Request(choice.ordinal()));
    }
}

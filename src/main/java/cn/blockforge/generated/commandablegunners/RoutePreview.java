package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.RouteOverlay;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;

/** 只发给下令者，不向其他玩家广播选区或路线。 */
public record RoutePreview(boolean recording, int orders, List<Mark> marks) {
    static final int MAX_MARKS = 192;
    public enum Kind { MOVE, SPRINT, ATTACK, PATROL, LOAD, UNLOAD }
    public enum Phase { DRAFT, ACTIVE, QUEUED }
    public record Mark(BlockPos point, int number, Kind kind, Phase phase, int leader, int[] from) {}

    static void register(SimpleChannel channel) {
        channel.messageBuilder(RoutePreview.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RoutePreview::encode).decoder(RoutePreview::decode)
                .consumerMainThread((packet, context) -> RouteOverlay.receive(packet)).add();
    }

    void send(ServerPlayer player) {
        EnemyUnitPacket.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(recording);
        buf.writeVarInt(orders);
        buf.writeVarInt(marks.size());
        for (Mark mark : marks) {
            buf.writeBlockPos(mark.point);
            buf.writeVarInt(mark.number);
            buf.writeEnum(mark.kind);
            buf.writeEnum(mark.phase);
            buf.writeVarInt(mark.leader);
            buf.writeVarIntArray(mark.from);
        }
    }

    private static RoutePreview decode(FriendlyByteBuf buf) {
        boolean recording = buf.readBoolean();
        int orders = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_MARKS) throw new IllegalArgumentException("Invalid route size");
        List<Mark> marks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            marks.add(new Mark(buf.readBlockPos(), buf.readVarInt(), buf.readEnum(Kind.class),
                    buf.readEnum(Phase.class), buf.readVarInt(), buf.readVarIntArray(i)));
        }
        return new RoutePreview(recording, orders, marks);
    }
}

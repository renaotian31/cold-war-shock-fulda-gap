package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.SandbagWallClient;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record SandbagWallPacket(boolean commit, int token, BlockPos start, BlockPos end, List<UUID> crew) {
    record Feedback(int token, SandbagWall.Problem problem) {}

    static void register(SimpleChannel channel) {
        channel.messageBuilder(SandbagWallPacket.class, 13, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SandbagWallPacket::encode).decoder(SandbagWallPacket::decode)
                .consumerMainThread((msg, ctx) -> SandbagWallWork.handle(ctx.get().getSender(), msg)).add();
        channel.messageBuilder(Feedback.class, 14, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeVarInt(msg.token()).writeEnum(msg.problem()))
                .decoder(buf -> new Feedback(buf.readVarInt(), buf.readEnum(SandbagWall.Problem.class)))
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> SandbagWallClient.accept(msg.token(), msg.problem()))).add();
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(commit);
        buf.writeVarInt(token);
        buf.writeBlockPos(start);
        buf.writeBlockPos(end);
        buf.writeVarInt(crew.size());
        for (var id : crew) buf.writeUUID(id);
    }

    private static SandbagWallPacket decode(FriendlyByteBuf buf) {
        boolean commit = buf.readBoolean();
        int token = buf.readVarInt();
        var start = buf.readBlockPos();
        var end = buf.readBlockPos();
        int size = buf.readVarInt();
        if (size < 1 || size > SandbagWall.MAX_CREW) throw new IllegalArgumentException("Invalid sandbag crew size");
        var crew = new ArrayList<UUID>(size);
        for (int i = 0; i < size; i++) crew.add(buf.readUUID());
        return new SandbagWallPacket(commit, token, start, end, List.copyOf(crew));
    }

    public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }

    void reply(net.minecraft.server.level.ServerPlayer player, SandbagWall.Problem problem) {
        EnemyUnitPacket.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Feedback(token, problem));
    }
}

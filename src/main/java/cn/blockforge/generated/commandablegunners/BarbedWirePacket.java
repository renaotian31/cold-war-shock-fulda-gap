package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.BarbedWireLine.Problem;
import cn.blockforge.generated.commandablegunners.client.BarbedWireClient;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.*;

public record BarbedWirePacket(boolean commit, int token, int rows, List<BlockPos> anchors, List<UUID> crew) {
    // 0 表示铁丝网；龙牙最多五排。
    private static final int MAX_POINTS = DragonTeethLayout.MAX_ROWS * ((BarbedWireLine.LIMIT + 2) / 3);
    public boolean dragon() { return rows != 0; }
    public record Feedback(boolean commit, int token, Problem problem, List<Problem> cells) {}
    public enum Phase { WORKING, FINISHED, CANCELLED }
    public record Segment(int first, int end, int next, int worker, Problem problem) {}
    public record Progress(int id, boolean dragon, Phase phase, List<BlockPos> route, List<Segment> segments,
                           int standby, int refund, Problem problem) {}

    static void register(SimpleChannel channel) {
        channel.messageBuilder(BarbedWirePacket.class, 15, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BarbedWirePacket::encode).decoder(BarbedWirePacket::decode)
                .consumerMainThread((msg, ctx) -> BarbedWireWork.handle(ctx.get().getSender(), msg)).add();
        channel.messageBuilder(Feedback.class, 16, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, b) -> {
                    b.writeBoolean(msg.commit());
                    b.writeVarInt(msg.token()).writeEnum(msg.problem()).writeVarInt(msg.cells().size());
                    msg.cells().forEach(b::writeEnum);
                }).decoder(b -> new Feedback(b.readBoolean(), b.readVarInt(), b.readEnum(Problem.class),
                        list(b, 0, MAX_POINTS, () -> b.readEnum(Problem.class))))
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> BarbedWireClient.feedback(msg))).add();
        channel.messageBuilder(Progress.class, 17, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BarbedWirePacket::writeProgress).decoder(BarbedWirePacket::readProgress)
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> BarbedWireClient.progress(msg))).add();
    }

    private void encode(FriendlyByteBuf b) {
        b.writeBoolean(commit);
        b.writeVarInt(token).writeVarInt(rows).writeVarInt(anchors.size());
        anchors.forEach(b::writeBlockPos);
        b.writeVarInt(crew.size());
        crew.forEach(b::writeUUID);
    }

    private static BarbedWirePacket decode(FriendlyByteBuf b) {
        return new BarbedWirePacket(b.readBoolean(), b.readVarInt(), b.readVarInt(), list(b, 1, BarbedWireLine.MAX_ANCHORS, b::readBlockPos),
                list(b, 1, BarbedWireLine.MAX_CREW, b::readUUID));
    }

    private static void writeProgress(Progress p, FriendlyByteBuf b) {
        b.writeVarInt(p.id());
        b.writeBoolean(p.dragon());
        b.writeEnum(p.phase()).writeVarInt(p.route().size());
        p.route().forEach(b::writeBlockPos);
        b.writeVarInt(p.segments().size());
        for (var s : p.segments()) b.writeVarInt(s.first()).writeVarInt(s.end()).writeVarInt(s.next())
                .writeVarInt(s.worker()).writeEnum(s.problem());
        b.writeVarInt(p.standby()).writeVarInt(p.refund()).writeEnum(p.problem());
    }

    private static Progress readProgress(FriendlyByteBuf b) {
        return new Progress(b.readVarInt(), b.readBoolean(), b.readEnum(Phase.class), list(b, 1, MAX_POINTS, b::readBlockPos),
                list(b, 1, MAX_POINTS, () -> new Segment(b.readVarInt(), b.readVarInt(), b.readVarInt(),
                        b.readVarInt(), b.readEnum(Problem.class))), b.readVarInt(), b.readVarInt(), b.readEnum(Problem.class));
    }

    private static <T> List<T> list(FriendlyByteBuf b, int min, int max, java.util.function.Supplier<T> next) {
        int size = b.readVarInt();
        if (size < min || size > max) throw new IllegalArgumentException("Invalid wire packet list length");
        var out = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) out.add(next.get());
        return List.copyOf(out);
    }

    public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }
    void reply(ServerPlayer player, Problem p, List<Problem> cells) {
        send(player, new Feedback(commit, token, p, cells));
    }
    static void send(ServerPlayer player, Object msg) {
        EnemyUnitPacket.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }
}

package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.TrenchClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 只传手势和选区；服务器自己算地块、限制、权限和价格。 */
public record TrenchPacket(boolean build, int token, int signature, TrenchShapeGenerator.Shape shape,
                           List<TrenchGeometry.Point> points, List<UUID> units) {
    public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }

    static void register(SimpleChannel channel) {
        channel.messageBuilder(TrenchPacket.class, 10, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TrenchPacket::encode).decoder(TrenchPacket::decode)
                .consumerMainThread((packet, context) -> TrenchWork.handle(context.get().getSender(), packet)).add();
        channel.messageBuilder(Probe.class, 11, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Probe::encode).decoder(Probe::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> TrenchClient.accept(packet))).add();
        channel.messageBuilder(Posts.class, 12, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Posts::encode).decoder(Posts::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> TrenchClient.accept(packet))).add();
    }

    /** 仅发给下令者，每次替换这一条战壕尚未到位的名单。空名单撤掉整组虚影。 */
    public record Post(int entityId, TrenchGeometry.Point feet, float yaw) {}
    public record Posts(UUID job, List<Post> pending) {
        void send(ServerPlayer player) { EnemyUnitPacket.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this); }
        private void encode(FriendlyByteBuf buf) {
            buf.writeUUID(job).writeVarInt(pending.size());
            for (var post : pending) {
                buf.writeVarInt(post.entityId);
                buf.writeVarInt(post.feet.x()).writeVarInt(post.feet.y()).writeVarInt(post.feet.z());
                buf.writeFloat(post.yaw);
            }
        }
        private static Posts decode(FriendlyByteBuf buf) {
            var job = buf.readUUID();
            int count = size(buf, TrenchGeometry.MAX_WORKERS);
            var pending = new ArrayList<Post>(count);
            for (int i = 0; i < count; i++) {
                int id = buf.readVarInt();
                var feet = new TrenchGeometry.Point(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
                pending.add(new Post(id, feet, buf.readFloat()));
            }
            return new Posts(job, List.copyOf(pending));
        }
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(build);
        buf.writeVarInt(token);
        buf.writeInt(signature);
        buf.writeEnum(shape);
        buf.writeVarInt(points.size());
        for (var p : points) buf.writeVarInt(p.x()).writeVarInt(p.y()).writeVarInt(p.z());
        buf.writeVarInt(units.size());
        for (var id : units) buf.writeUUID(id);
    }

    private static TrenchPacket decode(FriendlyByteBuf buf) {
        boolean build = buf.readBoolean();
        int token = buf.readVarInt(), signature = buf.readInt();
        var shape = buf.readEnum(TrenchShapeGenerator.Shape.class);
        int count = size(buf, TrenchGeometry.MAX_POINTS);
        var points = new ArrayList<TrenchGeometry.Point>(count);
        for (int i = 0; i < count; i++) points.add(new TrenchGeometry.Point(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        int workers = size(buf, TrenchGeometry.MAX_WORKERS);
        var ids = new ArrayList<UUID>(workers);
        for (int i = 0; i < workers; i++) ids.add(buf.readUUID());
        return new TrenchPacket(build, token, signature, shape, List.copyOf(points), List.copyOf(ids));
    }

    private static int size(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new IllegalArgumentException("Invalid trench packet size");
        return n;
    }

    public record Issue(long column, TrenchPlan.Problem problem) {}

    public record Probe(int token, int signature, List<Issue> issues, List<TrenchPlan.Problem> problems) {
        void send(ServerPlayer player) { EnemyUnitPacket.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this); }
        private void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(token);
            buf.writeInt(signature);
            buf.writeVarInt(issues.size());
            for (var issue : issues) {
                buf.writeLong(issue.column);
                buf.writeEnum(issue.problem);
            }
            buf.writeVarInt(problems.size());
            for (var issue : problems) buf.writeEnum(issue);
        }
        private static Probe decode(FriendlyByteBuf buf) {
            int token = buf.readVarInt(), signature = buf.readInt(), count = size(buf, TrenchGeometry.MAX_CELLS);
            var issues = new ArrayList<Issue>(count);
            for (int i = 0; i < count; i++) issues.add(new Issue(buf.readLong(), buf.readEnum(TrenchPlan.Problem.class)));
            count = size(buf, TrenchPlan.Problem.values().length);
            var problems = new ArrayList<TrenchPlan.Problem>(count);
            for (int i = 0; i < count; i++) problems.add(buf.readEnum(TrenchPlan.Problem.class));
            return new Probe(token, signature, List.copyOf(issues), List.copyOf(problems));
        }
    }
}

package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/** 服务器按原放置算法确定锚点，只对同一人、同一处、同一批方块的二次请求执行清障。 */
public record AirportClearPacket(BlockPos cell, int quarterTurns, int existingId) {
    private static final int LIMIT = 1024;
    private static final Map<ServerPlayer, Plan> PENDING = new WeakHashMap<>();
    private record Plan(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                        BlockPos anchor, int existingId, long time, Map<BlockPos, BlockState> blocks) {}

    static void register() {
        EnemyUnitPacket.CHANNEL.messageBuilder(AirportClearPacket.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, buf) -> {
                    buf.writeBlockPos(p.cell);
                    buf.writeByte(p.quarterTurns & 3);
                    buf.writeVarInt(p.existingId);
                })
                .decoder(buf -> new AirportClearPacket(buf.readBlockPos(), buf.readUnsignedByte(), buf.readVarInt()))
                .consumerMainThread(AirportClearPacket::handle).add();
    }

    public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }

    private static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal("[机场清障] " + message));
    }

    private static boolean removable(ServerPlayer player, BlockPos p, BlockState state) {
        ServerLevel level = player.serverLevel();
        return !state.hasBlockEntity() && level.getBlockEntity(p) == null && state.getFluidState().isEmpty()
                && !NatoBuildingCollision.isCell(state) && !NatoCommandSite.isCell(state)
                && state.getDestroySpeed(level, p) >= 0 && level.mayInteract(player, p)
                && level.getWorldBorder().isWithinBounds(p);
    }

    private static void handle(AirportClearPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player == null || !player.isAlive() || player.isSpectator() || !player.mayBuild()) return;
        ServerLevel level = player.serverLevel();
        var server = level.getServer();
        if (!server.isSingleplayerOwner(player.getGameProfile()) && !player.hasPermissions(2)) {
            tell(player, "批量清障仅限单人存档主人或服务器管理员。");
            return;
        }
        if (!player.blockPosition().closerThan(packet.cell, 128) || packet.quarterTurns > 3) {
            tell(player, "请靠近要建机场的位置再试。");
            return;
        }
        BlockPos anchor;
        WallEntity airport;
        if (packet.existingId != -1) {
            if (!(level.getEntity(packet.existingId) instanceof WallEntity site) || !site.isAlive()
                    || NatoBuildingCollision.kind(site) != NatoBuildingCollision.Kind.AIRPORT
                    || !site.blockPosition().equals(packet.cell)) return;
            airport = site;
            anchor = site.blockPosition();
        } else {
            if (NatoBuildingProgress.airportConstructionLocked(RtsBuildEntry.ARCHERY_RANGE)) {
                player.displayClientMessage(NatoBuildingProgress.airportConstructionNotice(), true);
                return;
            }
            airport = null;
            var preview = RtsBuildEntry.ARCHERY_RANGE.wallItem().previewBox(player, packet.cell, packet.quarterTurns);
            anchor = BlockPos.containing(preview.getCenter().x, packet.cell.getY(), preview.getCenter().z);
        }
        if (!NatoBuildingCollision.airportLoaded(level, anchor) || level.isOutsideBuildHeight(anchor)
                || level.isOutsideBuildHeight(anchor.above(NatoBuildingCollision.AIRPORT_HEIGHT - 1))) {
            tell(player, "机场范围还没全部加载，或超出世界高度。请靠近跑道中段再试。");
            return;
        }
        AABB box = NatoBuildingCollision.airportClearBox(anchor).expandTowards(0, 24 - NatoBuildingCollision.AIRPORT_HEIGHT, 0);
        if (!level.getEntitiesOfClass(WallEntity.class, box.inflate(70, 32, 70),
                site -> site != airport && site.isAlive() && site.placementFootprintBox().intersects(box)).isEmpty()) {
            tell(player, "范围内有其它建筑或工地，未清除任何方块。请换一处位置。");
            PENDING.remove(player);
            return;
        }
        long now = level.getGameTime();
        Plan previous = PENDING.get(player);
        if (previous != null && previous.dimension == level.dimension() && now - previous.time < 6) return;
        PENDING.remove(player);
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        int protectedCount = 0;
        BlockPos firstProtected = null;
        int minX = NatoBuildingCollision.AIRPORT_MIN_X, maxX = NatoBuildingCollision.AIRPORT_MAX_X;
        for (int x = minX; x < maxX; x++) for (int z = -NatoBuildingCollision.AIRPORT_NORTH;
                z < NatoBuildingCollision.AIRPORT_SOUTH; z++) {
            BlockPos base = anchor.offset(x, 0, z);
            boolean runway = NatoBuildingCollision.runwayFloor(x, z);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, base.getX(), base.getZ());
            int height = Math.min(top - base.getY(), runway ? 24 : NatoBuildingCollision.AIRPORT_HEIGHT);
            // 预览时只提示地基的保护方块，不让清障键直接挖掉这一整层。
            if (airport == null && !AirportFoundation.replaceable(level, base.below(), player)) {
                protectedCount++;
                if (firstProtected == null) firstProtected = base.below();
            }
            // 自上而下拆除，避免先挖掉沙砾的支撑。绝不扫描地基以下的方块。
            for (int y = height - 1; y >= 0; y--) {
                BlockPos pos = base.above(y);
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || NatoBuildingCollision.Kind.AIRPORT.isCell(state)
                        || state.canBeReplaced() && state.getFluidState().isEmpty()
                        && state.getCollisionShape(level, pos).isEmpty()) continue;
                if (!removable(player, pos, state)) {
                    protectedCount++;
                    if (firstProtected == null) firstProtected = pos;
                } else if (blocks.size() < LIMIT) blocks.put(pos, state);
            }
        }
        if (protectedCount != 0) tell(player, "保留 " + protectedCount + " 个容器、液体或受保护方块，首个位置："
                + firstProtected.toShortString() + "。这些方块可能仍会阻挡施工。");
        if (blocks.isEmpty()) {
            tell(player, "范围内没有可清除的障碍。");
            return;
        }
        if (previous == null || previous.dimension != level.dimension() || !previous.anchor.equals(anchor)
                || previous.existingId != packet.existingId || now - previous.time > 200 || !previous.blocks.equals(blocks)) {
            PENDING.put(player, new Plan(level.dimension(), anchor, packet.existingId, now, blocks));
            String key = airport == null ? "X" : "Shift + X";
            tell(player, "位置 " + anchor.toShortString() + "，占地 " + (maxX - minX) + "×"
                    + (NatoBuildingCollision.AIRPORT_NORTH + NatoBuildingCollision.AIRPORT_SOUTH)
                    + "，跑道上方检查至 24 格。本批将破坏 "
                    + blocks.size() + " 个普通方块（含手搭方块）。10 秒内对准原位置再按 " + key + " 确认，否则取消。");
            return;
        }
        int removed = 0;
        for (var entry : blocks.entrySet()) {
            BlockPos pos = entry.getKey();
            if (level.getBlockState(pos) == entry.getValue() && removable(player, pos, entry.getValue())
                    && player.gameMode.destroyBlock(pos)) removed++;
        }
        if (airport != null && removed > 0) NatoBuildingCollision.extendAirport(airport);
        tell(player, "已清除 " + removed + " 个方块。" + (blocks.size() == LIMIT ? "可再检查下一批。"
                : airport == null ? "请重新尝试放置机场。" : "已检查并补齐可铺设的跑道。"));
    }
}

package cn.blockforge.generated.commandablegunners;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/** 领地模组可取消此只读查询，让受保护格在预览期间就显示为红色。查询不代表已经施工。 */
@Cancelable
public final class TrenchPermissionEvent extends Event {
    private final ServerPlayer player;
    private final BlockPos position;

    TrenchPermissionEvent(ServerPlayer player, BlockPos position) {
        this.player = player;
        this.position = position.immutable();
    }

    public ServerPlayer player() { return player; }
    public BlockPos position() { return position; }
}

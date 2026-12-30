package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.SandbagWall.Problem;
import net.minecraft.server.level.ServerPlayer;
import ydmsama.hundred_years_war.main.utils.FreecamStateManager;

/** 服务端重新规划整条墙；预览和实际下单共用校验，只有提交扣款。 */
public final class SandbagWallWork {
    private SandbagWallWork() {}

    static void handle(ServerPlayer player, SandbagWallPacket msg) {
        if (player == null) return;
        if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild
                || !FreecamStateManager.isPlayerInFreecam(player)) { msg.reply(player, Problem.PROTECTED); return; }
        if (DefenseWork.throttled(player, msg.commit())) {
            if (msg.commit()) msg.reply(player, Problem.BUSY);
            return;
        }
        var level = player.serverLevel();
        if (!level.isInWorldBounds(msg.start()) || !level.isInWorldBounds(msg.end())) { msg.reply(player, Problem.UNLOADED); return; }
        var units = DefenseWork.selected(player, msg.crew());
        if (units.isEmpty()) { msg.reply(player, Problem.SELECTION); return; }
        if (DefenseWork.busy(player, units)) { msg.reply(player, Problem.BUSY); return; }
        var layout = SandbagWall.layout(level, msg.start(), msg.end());
        var problem = SandbagWall.inspect(level, layout);
        if (problem != Problem.OK) { msg.reply(player, problem); return; }
        for (int i = 0; i < layout.length(); i++) {
            if (DefenseWork.reserves(level, layout.slice(i))) { msg.reply(player, Problem.BUSY); return; }
            for (int row = 0; row < 2; row++) {
                var base = layout.cell(i, row, 0);
                if (!DefenseTerrain.permittedColumn(player, base, 2, msg.commit())) { msg.reply(player, Problem.PROTECTED); return; }
            }
        }
        int paid = layout.cost();
        if (RtsResources.balance(player) < paid || msg.commit() && !RtsResources.charge(player, paid)) {
            msg.reply(player, Problem.NO_POINTS); return;
        }
        if (msg.commit()) DefenseWork.start(player, units, layout, null, false, paid);
        msg.reply(player, Problem.OK);
    }
}

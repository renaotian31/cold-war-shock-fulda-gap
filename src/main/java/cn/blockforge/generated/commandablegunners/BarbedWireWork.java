package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.BarbedWireLine.Problem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import ydmsama.hundred_years_war.main.utils.FreecamStateManager;

import java.util.ArrayList;
import java.util.List;

/** 铁丝网和龙牙共用分段工单，只按点位扣资源点，不读取龙牙物品库存。 */
public final class BarbedWireWork {
    private BarbedWireWork() {}

    static void handle(ServerPlayer player, BarbedWirePacket msg) {
        if (player == null) return;
        if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild || !FreecamStateManager.isPlayerInFreecam(player)) {
            msg.reply(player, Problem.PROTECTED, List.of()); return;
        }
        if (DefenseWork.throttled(player, msg.commit())) {
            if (msg.commit()) msg.reply(player, Problem.BUSY, List.of());
            return;
        }
        var units = DefenseWork.selected(player, msg.crew());
        if (units.isEmpty()) { msg.reply(player, Problem.SELECTION, List.of()); return; }
        if (DefenseWork.busy(player, units)) { msg.reply(player, Problem.BUSY, List.of()); return; }
        var level = player.serverLevel();
        var plan = msg.dragon() ? DragonTeethLayout.plan(level, msg.anchors(), msg.rows(), msg.crew()) : BarbedWireLine.plan(level, msg.anchors());
        if (plan.overall() != Problem.OK) { msg.reply(player, plan.overall(), List.of()); return; }
        var errors = new ArrayList<>(plan.problems());
        for (int i = 0; i < plan.length(); i++) if (errors.get(i) == Problem.OK) {
            var p = plan.cells().get(i).pos();
            var box = msg.dragon() ? DragonTeethLayout.clearance(p) : DefenseTerrain.wireBox(level, p);
            if (DefenseWork.reserves(level, box)) errors.set(i, Problem.BUSY);
            else if (!DefenseTerrain.permittedColumn(player, p, (int)box.getYsize(), msg.commit())) errors.set(i, Problem.PROTECTED);
        }
        var invalid = errors.stream().filter(p -> p != Problem.OK).findFirst();
        if (invalid.isPresent()) { msg.reply(player, invalid.get(), errors); return; }
        int paid = plan.cost(msg.dragon());
        if (RtsResources.balance(player) < paid || msg.commit() && !RtsResources.charge(player, paid)) {
            msg.reply(player, Problem.NO_POINTS, List.of()); return;
        }
        if (msg.commit()) DefenseWork.start(player, units, null, plan, msg.dragon(), paid);
        msg.reply(player, Problem.OK, List.of());
    }

    static Problem placeTooth(ServerPlayer player, BlockPos target, BlockState state) {
        var level = player.serverLevel();
        var bad = DragonTeethLayout.terrain(level, target, state);
        if (bad != Problem.OK) return bad;
        var box = DragonTeethLayout.clearance(target);
        if (SandbagWall.buildings(level, box).stream().anyMatch(b -> b.intersects(box))) return Problem.BLOCKED;
        if (DragonTeethLayout.occupied(level, target)) return Problem.BUSY;
        return DefenseTerrain.place(player, target, state, false, false);
    }
}

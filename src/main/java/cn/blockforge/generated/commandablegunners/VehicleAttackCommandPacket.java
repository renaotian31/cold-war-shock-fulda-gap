package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.pathing.MarchFormationManager;
import ydmsama.hundred_years_war.main.entity.utils.Headquarters;
import ydmsama.hundred_years_war.main.entity.utils.PathingTaskManagerRegistry;
import ydmsama.hundred_years_war.main.item.CommandStaffItem;
import ydmsama.hundred_years_war.main.selection.SelectionSystem;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** 客户端只报车和指挥棒，执行者由服务端的选区或所持指挥棒确定。 */
public record VehicleAttackCommandPacket(UUID target, boolean queued, UUID staff) {
    static void register(SimpleChannel channel) {
        channel.messageBuilder(VehicleAttackCommandPacket.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, buf) -> {
                    buf.writeUUID(p.target).writeBoolean(p.queued).writeBoolean(p.staff != null);
                    if (p.staff != null) buf.writeUUID(p.staff);
                })
                .decoder(buf -> new VehicleAttackCommandPacket(buf.readUUID(), buf.readBoolean(),
                        buf.readBoolean() ? buf.readUUID() : null))
                .consumerMainThread(VehicleAttackCommandPacket::handle).add();
    }

    public void send() { EnemyUnitPacket.CHANNEL.sendToServer(this); }

    private List<BaseCombatEntity> selected(ServerPlayer player) {
        var units = new ArrayList<BaseCombatEntity>();
        if (staff == null) {
            var selection = SelectionSystem.getSelection(player);
            if (selection != null) units.addAll(selection.getEntities());
        } else {
            for (ItemStack stack : player.getHandSlots()) {
                if (!(stack.getItem() instanceof CommandStaffItem) || !staff.equals(CommandStaffItem.getItemUUID(stack))
                        || stack.getTag() == null) continue;
                var ids = stack.getTag().getList(CommandStaffItem.TEAM_UUID_LIST_KEY, 8);
                for (int i = 0; i < ids.size(); i++) {
                    try {
                        if (player.serverLevel().getEntity(UUID.fromString(ids.getString(i))) instanceof BaseCombatEntity unit)
                            units.add(unit);
                    } catch (IllegalArgumentException ignored) { /* 忽略无效的旧队员记录 */ }
                }
                break;
            }
        }
        return units;
    }

    private static boolean allowed(ServerPlayer player, BaseCombatEntity unit, VehicleEntity vehicle) {
        if (!unit.isAlive() || unit.level() != player.level() || unit.isArmyRecallFrozen()
                || !ServerRelationHelper.hasControlOver(player, unit)) return false;
        if (unit instanceof VehicleDriver driver) return driver.canTargetHull(vehicle, true);
        return unit instanceof LauncherGunner airDefense && airDefense.canTargetVehicle(vehicle, true);
    }

    private static net.minecraft.world.entity.ai.goal.Goal attackGoal(BaseCombatEntity unit, VehicleEntity vehicle) {
        return unit instanceof VehicleDriver driver ? new VehicleAttackGoal(driver, vehicle)
                : new LauncherGoal((LauncherGunner) unit, vehicle);
    }

    private static void handle(VehicleAttackCommandPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player == null || !player.isAlive() || player.isSpectator()
                || !(player.serverLevel().getEntity(packet.target) instanceof VehicleEntity vehicle)) return;
        if (packet.staff == null && RtsOrders.intercept(player, null, () -> handle(packet, context))) return;
        var units = packet.selected(player);
        units.removeIf(unit -> !allowed(player, unit, vehicle));
        // 步兵对车点名也不能走清空掩体的分支；车上驾驶员仍按原来的载具命令处理。
        units.removeIf(unit -> {
            if (!MarchFire.holdsPosition(unit) || MarchFire.moving(unit)) return false;
            MarchFire.orderAtPosition(player, unit, attackGoal(unit, vehicle), packet.queued);
            return true;
        });
        if (units.isEmpty()) return;
        if (!packet.queued) {
            units = new ArrayList<>(MarchFormationManager.beforeExternalCommand(player, units));
            units.removeIf(unit -> !allowed(player, unit, vehicle));
            PathingTaskManagerRegistry.getInstance().clearTasksForEntities(units);
        }
        for (BaseCombatEntity unit : units) {
            if (!packet.queued) {
                unit.clearCommandedGoals();
                unit.clearFollowTargets();
                unit.stopActiveMovementIntent();
                unit.setForceMoveOnly(false);
            }
            unit.clearPatrolPoints();
            var goal = attackGoal(unit, vehicle);
            unit.addCustomGoal(1, goal);
            Headquarters.acceptedGoal(player, unit, goal);
        }
    }
}

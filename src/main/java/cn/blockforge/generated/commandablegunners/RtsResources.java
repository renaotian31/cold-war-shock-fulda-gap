package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.HywFreeMode;
import cn.blockforge.generated.entity_walls.ResourceDepot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 与建筑、训练和解散返还共用原有资源点物品，不另设一种货币。 */
public final class RtsResources {
    public static final int STARTING_POINTS = 500;
    public static final int PRODUCTION_LIMIT = 3000;

    private RtsResources() {}

    static int balance(ServerPlayer player) {
        return BuildCost.countPayMaterials(player).getOrDefault(BuildCost.Material.valueOf("NATO_SUPPLY"), 0);
    }

    // 工兵建造不使用创造模式免单。返回实扣的物品栈，供建筑原有的取消退款流程使用。
    public static List<ItemStack> payment(ServerPlayer player, int points) {
        if (points <= 0 || balance(player) < points) return null;
        var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
        var paid = new ArrayList<>(ResourceDepot.takeMaterials(player, supply, points));
        int remaining = points - paid.stream().mapToInt(ItemStack::getCount).sum();
        if (remaining > 0) {
            var item = GeneratedMod.SUPPLY_POINT.get().getDefaultInstance();
            int taken = HywFreeMode.takeFromBackpack(player, item, remaining);
            while (taken > 0) {
                int count = Math.min(taken, item.getMaxStackSize());
                paid.add(new ItemStack(item.getItem(), count));
                remaining -= count;
                taken -= count;
            }
        }
        if (remaining != 0) {
            credit(player, points - remaining);
            return null;
        }
        player.containerMenu.broadcastChanges();
        return paid;
    }

    static boolean charge(ServerPlayer player, int points) { return payment(player, points) != null; }

    static int productionRoom(int points) {
        return PRODUCTION_LIMIT - Math.max(0, Math.min(points, PRODUCTION_LIMIT));
    }

    static void depositIncome(ServerPlayer player, int requested) {
        int amount = Math.min(requested, productionRoom(balance(player)));
        if (amount <= 0) return;
        credit(player, amount);
    }

    // 生产受上限约束，开局资源和返还不受限制；都不向背包或地面发放。
    static void credit(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        var stock = ResourceStation.stock(player, true);
        stock.store(new ItemStack(GeneratedMod.SUPPLY_POINT.get(), amount));
        player.containerMenu.broadcastChanges();
    }
}

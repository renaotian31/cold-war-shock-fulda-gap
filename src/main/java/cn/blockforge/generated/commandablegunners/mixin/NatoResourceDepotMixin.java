package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.ResourceStation;
import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.ResourceDepot;
import cn.blockforge.generated.entity_walls.TownResourceChestBlockEntity;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原来依赖仓库的购买、生产和退款也能访问玩家的资源站点。 */
@Mixin(value = ResourceDepot.class, remap = false)
abstract class NatoResourceDepotMixin {
    @Inject(method = "addMaterials", at = @At("HEAD"))
    private static void cg$countStation(Player player, EnumMap<BuildCost.Material, Integer> counts, CallbackInfo ci) {
        var stock = ResourceStation.stock(player, false);
        if (stock != null) stock.forEach(stack -> BuildCost.addStack(counts, stack));
    }

    @Inject(method = "takeMaterials", at = @At("RETURN"))
    private static void cg$takeFromStation(Player player, BuildCost.Material material, int amount,
                                           CallbackInfoReturnable<List<ItemStack>> cir) {
        var stock = ResourceStation.stock(player, false);
        if (stock == null) return;
        int remaining = amount;
        for (var stack : cir.getReturnValue()) remaining -= stack.getCount();
        if (remaining > 0) stock.take(material, remaining, cir.getReturnValue());
    }

    @Inject(method = "depositMaterials", at = @At("RETURN"), cancellable = true)
    private static void cg$depositInStation(Player player, List<ItemStack> stacks, CallbackInfoReturnable<List<ItemStack>> cir) {
        var leftovers = cir.getReturnValue();
        if (leftovers.isEmpty()) return;
        var stock = ResourceStation.stock(player, false);
        if (stock == null) return;
        var remaining = new ArrayList<ItemStack>();
        for (var stack : leftovers) {
            var rest = TownResourceChestBlockEntity.isAllowed(stack) ? stock.insert(stack) : stack;
            if (!rest.isEmpty()) remaining.add(rest);
        }
        cir.setReturnValue(remaining);
    }
}

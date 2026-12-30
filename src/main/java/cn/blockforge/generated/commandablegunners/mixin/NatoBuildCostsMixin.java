package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.commandablegunners.RtsResources;
import net.minecraft.server.level.ServerPlayer;
import cn.blockforge.generated.commandablegunners.WarsawBuildingItem;
import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.HywFreeMode;
import cn.blockforge.generated.entity_walls.ResourceDepot;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BuildCost.class, remap = false)
abstract class NatoBuildCostsMixin {
    @Inject(method = "requirements", at = @At("HEAD"), cancellable = true)
    private static void cg$requirements(RtsBuildEntry entry, CallbackInfoReturnable<Map<BuildCost.Material,Integer>> cir) {
        if (RtsFaction.buildingSide(entry) == RtsFaction.NONE) return;
        int points = switch (WarsawBuildingItem.baseEntry(entry).name()) {
            case "TOWN_CENTER", "STABLE", "ARCHERY_RANGE", "SIEGE_WORKSHOP" -> 64;
            case "RESEARCH_CENTER" -> 48;
            case "MONASTERY" -> 20;
            default -> 32;
        };
        cir.setReturnValue(Map.of(BuildCost.Material.valueOf("NATO_SUPPLY"), points));
    }

    @Inject(method = {"charge", "chargeAllowBackpack", "chargePay"}, at = @At("HEAD"), cancellable = true)
    private static void cg$chargeConstruction(Player player, RtsBuildEntry entry, CallbackInfoReturnable<List<ItemStack>> cir) {
        if (!(player instanceof ServerPlayer owner) || RtsFaction.buildingSide(entry) == RtsFaction.NONE) return;
        int points = BuildCost.requirements(entry).getOrDefault(BuildCost.Material.valueOf("NATO_SUPPLY"), 0);
        cir.setReturnValue(RtsResources.payment(owner, points));
    }

    // 两种经济模式下，资源点都可以从资源站点或背包支付；其他建材不改走账规则。
    @Inject(method = {"countPayMaterials", "countShopMaterials"}, at = @At("RETURN"))
    private static void cg$sharedBackpackBalance(Player player, CallbackInfoReturnable<EnumMap<BuildCost.Material, Integer>> cir) {
        if (HywFreeMode.backpackEconomy(player)) {
            var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
            cir.getReturnValue().put(supply, BuildCost.countDepotMaterials(player).getOrDefault(supply, 0));
        }
    }

    @Inject(method = "chargeBackpackOnly", at = @At("HEAD"), cancellable = true)
    private static void cg$sharedBackpackPayment(Player player, Map<BuildCost.Material, Integer> costs,
                                                 CallbackInfoReturnable<List<ItemStack>> cir) {
        if (player == null || BuildCost.freeInCreative(player)) return;
        var supply = BuildCost.Material.valueOf("NATO_SUPPLY");
        int points = costs.getOrDefault(supply, 0);
        if (points <= 0) return;
        if (BuildCost.countDepotMaterials(player).getOrDefault(supply, 0) < points) {
            cir.setReturnValue(null);
            return;
        }
        var other = new EnumMap<BuildCost.Material, Integer>(BuildCost.Material.class);
        other.putAll(costs);
        other.remove(supply);
        var paid = BuildCost.chargePayMaterials(player, other);
        if (paid == null) {
            cir.setReturnValue(null);
            return;
        }
        var fromStation = BuildCost.chargeMaterials(player, Map.of(supply, points));
        if (fromStation == null) {
            BuildCost.refundIntoDepot(player, new ArrayList<>(paid));
            cir.setReturnValue(null);
            return;
        }
        var result = new ArrayList<>(paid);
        result.addAll(fromStation);
        cir.setReturnValue(result);
    }
    @Inject(method = "countDepotMaterials", at = @At("RETURN"))
    private static void cg$countCarriedPoints(Player player, CallbackInfoReturnable<EnumMap<BuildCost.Material, Integer>> cir) {
        int carried = HywFreeMode.countInBackpack(player, GeneratedMod.SUPPLY_POINT.get().getDefaultInstance());
        if (carried > 0) cir.getReturnValue().merge(BuildCost.Material.valueOf("NATO_SUPPLY"), carried, Integer::sum);
    }

    @Redirect(method = {"chargeMaterials", "chargeOne"}, at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/ResourceDepot;takeMaterials(Lnet/minecraft/world/entity/player/Player;Lcn/blockforge/generated/entity_walls/BuildCost$Material;I)Ljava/util/List;"))
    private static List<ItemStack> cg$takeCarriedPoints(Player player, BuildCost.Material material, int amount) {
        var fromDepot = ResourceDepot.takeMaterials(player, material, amount);
        if (!material.name().equals("NATO_SUPPLY")) return fromDepot;
        int remaining = amount;
        for (var stack : fromDepot) remaining -= stack.getCount();
        if (remaining <= 0) return fromDepot;
        ItemStack points = GeneratedMod.SUPPLY_POINT.get().getDefaultInstance();
        int taken = HywFreeMode.takeFromBackpack(player, points, remaining);
        if (taken <= 0) return fromDepot;
        var combined = new ArrayList<>(fromDepot);
        while (taken > 0) {
            int count = Math.min(taken, points.getMaxStackSize());
            var stack = points.copy();
            stack.setCount(count);
            combined.add(stack);
            taken -= count;
        }
        return combined;
    }
}

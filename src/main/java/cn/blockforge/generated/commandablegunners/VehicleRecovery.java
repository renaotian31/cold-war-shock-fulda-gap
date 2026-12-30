package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModTags;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/** 撬棍只把本模组的阵营版本收成对应的部署物品。 */
public final class VehicleRecovery {
    private VehicleRecovery() {}

    @Nullable
    public static InteractionResult tryPack(VehicleEntity vehicle, Player player) {
        if (!player.isSecondaryUseActive() || !player.getMainHandItem().is(ModTags.Items.TOOLS_CROWBAR)
                || vehicle.isVehicle() || vehicle.isWreck() || SuperbWarfareCompat.locked(vehicle)) return null;

        var key = EntityType.getKey(vehicle.getType());
        boolean factionVariant = GeneratedMod.MOD_ID.equals(key.getNamespace())
                || (vehicle instanceof NatoVehicleCrates.Appearance appearance && appearance.commandableGunners$hasBradleyPaint());
        VehicleDeployItem item = factionVariant ? VehicleDeployItems.forVehicle(key) : null;
        // 没有对应部署箱，就让载具继续走它自己的交互逻辑。
        if (item == null) return null;

        if (!(vehicle.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (player.isSpectator() || !vehicle.isAlive() || !level.mayInteract(player, vehicle.blockPosition())) {
            return InteractionResult.CONSUME;
        }
        if (RtsCapacity.isTrackedVehicle(vehicle)) return deny(player, "message.commandable_gunners.vehicle_capacity.no_pack");
        if (SuperbWarfareCompat.beingTowed(vehicle) || SuperbWarfareCompat.towingAny(vehicle)) {
            return deny(player, "message.commandable_gunners.vehicle_pack.towing");
        }

        var packed = item.pack(vehicle);
        vehicle.discard();
        ItemHandlerHelper.giveItemToPlayer(player, packed);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult deny(Player player, String message) {
        player.displayClientMessage(Component.translatable(message), true);
        return InteractionResult.CONSUME;
    }
}

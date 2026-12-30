package cn.blockforge.generated.commandablegunners;

import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.AttackStrategy;
import ydmsama.hundred_years_war.main.utils.CreativeModeSettings;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class SquadRecruitment {
    private static final String FROM_BUILDING = "commandable_gunners:from_building";

    private SquadRecruitment() {}

    // 普通训练走原出兵流水线，随车机组和指挥所增援则由本模组直接生成。
    // 等原阵营兼容逻辑恢复归属和补给标志后再处理，读档时也只执行一次。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUnitJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof BaseCombatEntity unit)) return;
        var data = unit.getPersistentData();
        // 旧版机组没有单独的来源标记，只迁移仍随建筑成品载具存档的驾驶员和机组。
        if (event.loadedFromDisk() && unit instanceof VehicleDriver && !data.contains(FROM_BUILDING)
                && RtsCapacity.isProducedVehicle(unit.getVehicle())) {
            data.putBoolean(FROM_BUILDING, true);
        }
        if (data.getBoolean("ew_produced_active_unit") || data.getBoolean(FROM_BUILDING)) {
            unit.setRequiresSupply(false);
        }
    }

    static void enlistProduced(BaseCombatEntity unit, UUID owner, BlockPos pos, float yaw) {
        unit.getPersistentData().putBoolean(FROM_BUILDING, true);
        enlist(unit, owner, pos, yaw, false);
    }

    static void enlist(BaseCombatEntity unit, Player player, BlockPos pos) {
        // 招募令放下的驾驶员即使后来登上生产的载具，也不是随车出厂的机组。
        if (unit instanceof VehicleDriver) unit.getPersistentData().putBoolean(FROM_BUILDING, false);
        var settings = player.isCreative() ? CreativeModeSettings.getScrollSummonConfig(player) : null;
        enlist(unit, settings != null ? settings.getOwnerUUID() : player.getUUID(), pos,
                player.getYRot(), !player.getAbilities().instabuild);
        if (settings != null) {
            unit.applyLevelWithStats(settings.getLevel());
            unit.setCommandHold(settings.isHold());
            unit.setAttackStrategy(settings.getAttackStrategy());
        }
    }

    private static void enlist(BaseCombatEntity unit, UUID owner, BlockPos pos, float yaw, boolean requiresSupply) {
        unit.m_30586_(owner);
        unit.setHomePosition(pos);
        unit.setCanNaturalDespawn(false);
        unit.setRequiresSupply(requiresSupply);
        unit.setEquipment(0);
        unit.setAttackStrategy(AttackStrategy.DEFAULT);
        unit.applyScrollPlacementYaw(yaw);
    }

    static void feedback(Player player, String normalMessage) {
        if (player.isCreative()) {
            CreativeModeSettings.sendSummonFeedback(player);
        } else {
            player.displayClientMessage(Component.translatable(normalMessage).withStyle(ChatFormatting.GREEN), true);
        }
    }
}

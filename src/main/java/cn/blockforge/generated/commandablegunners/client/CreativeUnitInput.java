package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.EnemyUnitPacket;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.client.utils.ClientCreativeModeSettings;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class CreativeUnitInput {
    private CreativeUnitInput() {}

    @SubscribeEvent
    public static void pickUnit(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isPickBlock()) return;
        var game = Minecraft.getInstance();
        if (game.player == null || !game.player.isCreative() || !game.player.getMainHandItem().isEmpty()
                || ClientCreativeModeSettings.shouldShowSummonIndicator()
                || !(game.hitResult instanceof EntityHitResult hit) || !EnemyUnitPacket.supports(hit.getEntity())) return;
        event.setCanceled(true);
        EnemyUnitPacket.send(hit.getEntity());
    }
}

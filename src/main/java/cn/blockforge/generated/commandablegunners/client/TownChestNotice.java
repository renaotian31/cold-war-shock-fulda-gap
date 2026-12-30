package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class TownChestNotice {
    private TownChestNotice() {}

    @SubscribeEvent
    public static void hideBindingConfirmation(ClientChatReceivedEvent.System event) {
        // 只隐藏绑定成功提示；绑定本身和资源箱丢失等警告不受影响。
        if (event.getMessage().getContents() instanceof TranslatableContents text
                && "msg.entity_walls.town_chest.bound".equals(text.getKey())) {
            event.setCanceled(true);
        }
    }
}

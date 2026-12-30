package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import cn.blockforge.generated.commandablegunners.RtsFactionData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import ydmsama.hundred_years_war.client.freecam.Freecam;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class RtsFactionClient {
    private static ClientPacketListener connection;
    private static RtsFaction choice = RtsFaction.NONE;
    private static boolean known;
    private static int retry;
    private static ClientPacketListener capacityConnection;
    private static RtsCapacity.Status capacity;

    public static RtsFaction choice() { return choice; }

    public static RtsCapacity.Status capacity() {
        return capacityConnection == Minecraft.getInstance().getConnection() ? capacity : null;
    }

    public static void receiveCapacity(RtsCapacity.Status value) {
        capacityConnection = Minecraft.getInstance().getConnection();
        capacity = capacityConnection != null ? value : null;
    }

    public static void receive(RtsFaction side) {
        if (connection == null || connection != Minecraft.getInstance().getConnection()) return;
        choice = side;
        known = true;
        if (Minecraft.getInstance().screen instanceof RtsFactionScreen screen) screen.confirmed(side);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (connection != mc.getConnection()) {
            connection = mc.getConnection();
            known = false;
            choice = RtsFaction.NONE;
            retry = 0;
        }
        if (mc.player == null || mc.level == null || connection == null) return;
        if (!known && retry-- <= 0) {
            RtsFactionData.request(RtsFaction.NONE);
            retry = 40;
        }
        boolean rts = Freecam.isEnabled() && !Freecam.isPlayerControlEnabled();
        if (mc.screen instanceof RtsFactionScreen && (!rts || !mc.player.isAlive() || mc.player.isSpectator())) {
            mc.setScreen(null);
        } else if (known && choice == RtsFaction.NONE && rts && mc.player.isAlive()
                && !mc.player.isSpectator() && mc.screen == null) {
            mc.setScreen(new RtsFactionScreen());
        }
    }
}

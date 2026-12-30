package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.M113Entity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 只限制本地玩家坐在驾驶位的相机；机枪手仍保留第一人称瞄准。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class M113DriverCamera {
    private static CameraType beforeDriving;
    private static M113Entity driven;

    private M113DriverCamera() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) enforce();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeRender(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) enforce();
    }

    private static void enforce() {
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        M113Entity vehicle = player != null && player.isAlive() && player.getVehicle() instanceof M113Entity m113
                && m113.getSeatIndex(player) == M113Entity.DRIVER_SEAT ? m113 : null;
        if (vehicle != driven) {
            if (beforeDriving != null) client.options.setCameraType(beforeDriving);
            beforeDriving = null;
            driven = vehicle;
            if (vehicle != null) {
                beforeDriving = client.options.getCameraType();
                client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        }
        // 原版 F5 顺序为背面 → 正面 → 第一人称。渲染前将最后一步改为背面。
        if (vehicle != null && client.options.getCameraType().isFirstPerson()) {
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }
}

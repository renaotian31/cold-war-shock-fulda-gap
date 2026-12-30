package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.LauncherRenderer;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.item.gun.launcher.RpgItem;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.Map;
import java.util.function.Consumer;

/** 使用 RPG 的弹药、发射流程及音效，换筒时不执行 RPG 的装填动作。 */
public final class AntiTankLauncher extends RpgItem {
    public static final int RELOAD_TICKS = 78;

    @Override public void addReloadTimeBehavior(Map<Integer, Consumer<GunData>> events) {
        events.put(9, data -> {
            data.closeHammer.set(false);
            data.isEmpty.set(false);
        });
    }

    @Override public IClientItemExtensions getClientExtensions() {
        return LauncherRenderer.extensions();
    }
}

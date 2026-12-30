package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.client.StingerRenderer;
import com.atsuishio.superbwarfare.item.gun.launcher.IglaItem;

/** 沿用 9K38 的锁定、发射和换弹流程，仅替换武器外观。 */
public final class StingerLauncher extends IglaItem {
    @Override public java.util.function.Supplier<? extends software.bernie.geckolib.renderer.GeoItemRenderer<? extends net.minecraft.world.item.Item>> getRenderer() {
        return StingerRenderer::new;
    }
}

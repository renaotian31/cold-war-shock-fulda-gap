package cn.blockforge.generated.commandablegunners.client.mixin;

import cn.blockforge.generated.commandablegunners.StingerLauncher;
import com.atsuishio.superbwarfare.client.overlay.IglaHudOverlay;
import com.atsuishio.superbwarfare.init.ModItems;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 毒刺共用 9K38 的瞄准界面，不改原物品。 */
@Mixin(value = IglaHudOverlay.class, remap = false)
abstract class StingerHudMixin {
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/registries/RegistryObject;get()Ljava/lang/Object;", ordinal = 0))
    private Object commandableGunners$recognizeStinger(net.minecraftforge.registries.RegistryObject<?> item) {
        var player = Minecraft.getInstance().player;
        if (item == ModItems.IGLA_9K38 && player != null && player.getMainHandItem().getItem() instanceof StingerLauncher) {
            return player.getMainHandItem().getItem();
        }
        return item.get();
    }
}

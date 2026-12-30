package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.FactionTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.main.banner.PlayerBannerData;
import ydmsama.hundred_years_war.main.banner.PlayerBannerHelper;

/** 服务器按建筑主人取旗帜底色；同步的是颜色，不是观看者自己的旗帜。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class BuildingBanner {
    public static final int UNSET = -1;

    private BuildingBanner() {}

    public interface ColorAccess {
        int cg$bannerColor();
        void cg$setBannerColor(int dye);
    }

    public static int color(Entity site) {
        return site instanceof ColorAccess data ? data.cg$bannerColor() : UNSET;
    }

    @SubscribeEvent
    public static void refresh(LivingEvent.LivingTickEvent event) {
        var site = event.getEntity();
        if (!(site instanceof ColorAccess data) || !(site.level() instanceof ServerLevel level) || !site.isAlive()
                || (site.tickCount > 1 && (site.tickCount + site.getId()) % 20 != 0)) return;
        if (!Helipad.matches(site) && !"town_center".equals(NatoBuildingCollision.path(site))
                && NatoBuildingCollision.kind(site) == null) return;

        var owner = FactionTags.ownerUuidOf(site);
        int dye = owner == null ? UNSET : PlayerBannerHelper.getBaseColor(PlayerBannerData.get(level).getBanner(owner)).getId();
        // 建筑主人改旗、换人，或从旧存档载入时都会更新。未变化时不发包。
        if (dye != data.cg$bannerColor()) data.cg$setBannerColor(dye);
    }
}

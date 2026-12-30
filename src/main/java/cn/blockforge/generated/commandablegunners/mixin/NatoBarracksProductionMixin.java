package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.BarracksRoster;
import cn.blockforge.generated.commandablegunners.CommandPostProduction;
import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.FacilityUpgrade;
import cn.blockforge.generated.commandablegunners.HelipadRoster;
import cn.blockforge.generated.commandablegunners.NatoAirport;
import cn.blockforge.generated.commandablegunners.NatoFactoryRoster;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.RtsResearch;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.entity_walls.BarracksEntity;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.UnitProduction;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = UnitProduction.class, remap = false)
abstract class NatoBarracksProductionMixin {
    @Redirect(method = "buildCatalog", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/ModBalance;units()Ljava/util/List;"))
    private static List<ModBalance.UnitRow> cg$catalog() {
        var rows = BarracksRoster.catalog();
        NatoFactoryRoster.appendRows(rows);
        HelipadRoster.appendRows(rows);
        CommandPostProduction.appendRows(rows);
        FacilityUpgrade.appendRows(rows);
        RtsResearch.appendRows(rows);
        NatoAirport.appendRows(rows);
        return rows;
    }

    @Inject(method = "menu", at = @At("RETURN"), cancellable = true)
    private static void cg$filterProductionMenu(UnitProduction.Building building, CallbackInfoReturnable<UnitProduction[]> cir) {
        if (building == UnitProduction.Building.ARCHERY_RANGE) {
            cir.setReturnValue(NatoAirport.menu(cir.getReturnValue()));
        } else if (building == RtsResearch.QUEUE) {
            cir.setReturnValue(java.util.Arrays.stream(cir.getReturnValue())
                    .filter(entry -> RtsResearch.levelOf(entry) == 0).toArray(UnitProduction[]::new));
        } else if (building == UnitProduction.Building.TOWN_CENTER) {
            // 其他阵营的旧城镇中心不混入新指挥所的项目。
            cir.setReturnValue(java.util.Arrays.stream(cir.getReturnValue())
                    .filter(entry -> !CommandPostProduction.isEntry(entry)).toArray(UnitProduction[]::new));
        }
    }

    @Inject(method = "unitClassOf", at = @At("HEAD"), cancellable = true)
    private static void cg$class(String path, ModBalance.UnitRow row, CallbackInfoReturnable<UnitProduction.UnitClass> cir) {
        if (row != null && BarracksRoster.contains(path) && (GeneratedMod.MOD_ID + ":" + path).equals(row.id())) {
            cir.setReturnValue(UnitProduction.UnitClass.INFANTRY);
        }
    }

    // 战车复用原 STABLE 队列；建筑目录内部要求条目通过该队列的分类校验。
    @Inject(method = "unitClassOf", at = @At("HEAD"), cancellable = true)
    private static void cg$vehicleClass(String path, ModBalance.UnitRow row, CallbackInfoReturnable<UnitProduction.UnitClass> cir) {
        if (row != null && (FacilityUpgrade.POWER.equals(row.id()) || FacilityUpgrade.FUEL.equals(row.id())
                || RtsResearch.levelOf(row.id()) > 0)) {
            cir.setReturnValue(UnitProduction.Building.MONASTERY.unitClass());
        } else if (row != null && "stable".equals(row.sourceBuilding()) && NatoFactoryRoster.contains(row.id())) {
            cir.setReturnValue(UnitProduction.Building.STABLE.unitClass());
        } else if (row != null && HelipadRoster.SOURCE.equals(row.sourceBuilding()) && HelipadRoster.isHelicopterRow(row.id())) {
            cir.setReturnValue(UnitProduction.Building.SIEGE_WORKSHOP.unitClass());
        } else if (row != null && NatoAirport.SOURCE.equals(row.sourceBuilding()) && NatoAirport.isJetRow(row.id())) {
            cir.setReturnValue(UnitProduction.Building.ARCHERY_RANGE.unitClass());
        }
    }

    @Inject(method = "displayName", at = @At("HEAD"), cancellable = true)
    private void cg$vehicleName(CallbackInfoReturnable<net.minecraft.network.chat.MutableComponent> cir) {
        UnitProduction entry = (UnitProduction)(Object)this;
        if (FacilityUpgrade.isEntry(entry)) {
            cir.setReturnValue(net.minecraft.network.chat.Component.translatable(FacilityUpgrade.NAME));
            return;
        }
        int research = RtsResearch.levelOf(entry);
        if (research > 0) {
            cir.setReturnValue(net.minecraft.network.chat.Component.translatable(RtsResearch.KEY + "." + research));
            return;
        }
        String key = CommandPostProduction.nameKey(entry);
        if (key == null) key = NatoFactoryRoster.nameKey(entry);
        if (key != null) cir.setReturnValue(net.minecraft.network.chat.Component.translatable(key));
    }

    // 客户端绘制菜单和服务端校验订单均从具体兵营取列表，不能按共用的建筑类型过滤。
    @Mixin(value = BarracksEntity.class, remap = false)
    abstract static class Menu {
        @Inject(method = "productionMenu", at = @At("RETURN"), cancellable = true)
        private void cg$menu(CallbackInfoReturnable<UnitProduction[]> cir) {
            cir.setReturnValue(BarracksRoster.menu(cir.getReturnValue(), WarsawBuilding.isWarsaw((BarracksEntity)(Object)this)));
        }

        @Inject(method = "productionEntryUnlocked", at = @At("HEAD"), cancellable = true)
        private void cg$pilotFacility(UnitProduction entry, CallbackInfoReturnable<Boolean> cir) {
            if (RtsCapacity.pilotFacilityMissing((BarracksEntity)(Object)this, entry)) cir.setReturnValue(false);
        }
    }

    @Inject(method = "icon", at = @At("HEAD"), cancellable = true)
    private void cg$icon(CallbackInfoReturnable<ResourceLocation> cir) {
        UnitProduction entry = (UnitProduction)(Object)this;
        if (FacilityUpgrade.isEntry(entry)) {
            cir.setReturnValue(FacilityUpgrade.LABEL);
            return;
        }
        int research = RtsResearch.levelOf(entry);
        if (research > 0) {
            cir.setReturnValue(RtsResearch.label(research));
            return;
        }
        ResourceLocation vehicleIcon = NatoFactoryRoster.icon(entry);
        if (vehicleIcon == null) vehicleIcon = CommandPostProduction.icon(entry);
        if (vehicleIcon != null) {
            cir.setReturnValue(vehicleIcon);
            return;
        }
        if (!GeneratedMod.MOD_ID.equals(entry.namespace()) || !BarracksRoster.contains(entry.unitPath())) return;
        String path = switch (entry.unitPath()) {
            case "vehicle_driver" -> "driver";
            case "us_medic", "us_anti_tank", "us_air_defense", "us_engineer" -> "rifleman";
            case "us_desert_medic", "us_desert_anti_tank", "us_desert_air_defense" -> "desert_rifleman";
            case "soviet_anti_tank", "soviet_air_defense", "soviet_engineer" -> "soviet";
            case "soviet_summer_anti_tank", "soviet_summer_air_defense" -> "soviet_summer_rifleman";
            case "soviet_ttskoo_anti_tank", "soviet_ttskoo_air_defense" -> "soviet_ttskoo_rifleman";
            default -> entry.unitPath();
        };
        cir.setReturnValue(new ResourceLocation(GeneratedMod.MOD_ID, "textures/item/" + path + "_order.png"));
    }
}

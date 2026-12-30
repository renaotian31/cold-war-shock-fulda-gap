package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.data.gun.AmmoConsumer;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.value.ReloadState;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModItems;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraft.world.item.ItemStack;

final class DriverVehicleSupply {
    private DriverVehicleSupply() {}

    static void refill(VehicleEntity vehicle) {
        if (vehicle.hasEnergyStorage()) vehicle.setEnergy(vehicle.getMaxEnergy());
        Entity supplier = vehicle.getAmmoSupplier();
        for (String weapon : vehicle.getGunDataMap().keySet()) {
            vehicle.modifyGunData(weapon, gun -> refillWeapon(gun, supplier));
        }
        if (!vehicle.hasContainer()) return;
        // 优先给创造弹药盒留一个空位。再次上车只补缺少的物资，不覆盖原有物品。
        stock(vehicle, new ItemStack(ModItems.CREATIVE_AMMO_BOX.get()));
        for (GunData gun : vehicle.getGunDataMap().values()) {
            AmmoConsumer ammo = gun.selectedAmmoConsumer();
            if (ammo.getType() != AmmoConsumer.AmmoConsumeType.ITEM
                    && ammo.getType() != AmmoConsumer.AmmoConsumeType.PLAYER_AMMO) continue;
            ItemStack sample = ammo.stack();
            if (sample != null && !sample.isEmpty()) stock(vehicle, sample.copyWithCount(sample.getMaxStackSize()));
        }
    }

    private static void stock(VehicleEntity vehicle, ItemStack supply) {
        var inventory = vehicle.getInventory();
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack present = inventory.getStackInSlot(slot);
            if (ItemStack.isSameItemSameTags(present, supply)) supply.shrink(present.getCount());
            if (supply.isEmpty()) return;
        }
        ItemHandlerHelper.insertItemStacked(inventory, supply, false);
    }

    private static void refillWeapon(GunData gun, Entity supplier) {
        int capacity = gun.get(GunProp.MAGAZINE);
        if (capacity > 0) {
            gun.ammo.set(Math.max(capacity, gun.ammo.get()));
            gun.reload.setState(ReloadState.NOT_RELOADING);
            gun.reload.setStage(0);
            gun.reload.reloadTimer.reset();
            gun.reload.prepareTimer.reset();
            gun.reload.prepareLoadTimer.reset();
            gun.reload.iterativeLoadTimer.reset();
            gun.reload.finishTimer.reset();
            gun.reload.reloadStarter.finish();
            gun.reload.singleReloadStarter.finish();
            gun.reload.stage3Starter.finish();
            gun.bolt.needed.set(false);
            gun.bolt.actionTimer.reset();
            gun.fireIndex.reset();
            return;
        }

        // 无弹匣武器直接从备弹取用；补到一组对应弹药，不占用载具物品格。
        AmmoConsumer ammo = gun.selectedAmmoConsumer();
        if (ammo.getType() != AmmoConsumer.AmmoConsumeType.ITEM
                && ammo.getType() != AmmoConsumer.AmmoConsumeType.PLAYER_AMMO) return;
        ItemStack stack = ammo.stack();
        if (stack == null || stack.isEmpty()) return;
        int target = (int) Math.min(Integer.MAX_VALUE, Math.max((long) gun.get(GunProp.AMMO_COST_PER_SHOOT),
                (long) stack.getMaxStackSize() * ammo.getLoadAmount()));
        SuperbWarfareCompat.invalidateAmmoCache(gun);
        int available = gun.countBackupAmmo(supplier);
        if (available < target) {
            gun.virtualAmmo.add(target - available);
            SuperbWarfareCompat.invalidateAmmoCache(gun);
            available = gun.countBackupAmmo(supplier);
        }
        gun.backupAmmoCount.set(available);
    }
}

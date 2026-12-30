package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.BuildCost;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.ModBlocks;
import cn.blockforge.generated.entity_walls.ResourceDepot;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import cn.blockforge.generated.entity_walls.TownResourceChestBlockEntity;
import cn.blockforge.generated.entity_walls.TownResourceChestMenu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;

/** 每位玩家一个资源站点。仍用原仓库菜单，但容器不占用地图中的方块。 */
public final class ResourceStation extends SavedData {
    private final Map<String, Stock> owners = new HashMap<>();

    private static ResourceStation get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ResourceStation::load, ResourceStation::new,
                "commandable_gunners_resource_stations");
    }

    private static String key(UUID id, String name) {
        return id != null ? id.toString() : "name:" + name.toLowerCase(Locale.ROOT);
    }

    public static Stock stock(Player player, boolean create) {
        if (!(player instanceof ServerPlayer serverPlayer)) return null;
        var ledger = get(serverPlayer.server);
        UUID uuid = player.getUUID();
        String name = player.getGameProfile().getName();
        String id = key(uuid, name);
        var stock = ledger.owners.get(id);
        var legacy = ledger.owners.remove(key(null, name));
        if (legacy != null) {
            if (stock == null) {
                stock = legacy;
                ledger.owners.put(id, stock);
            } else {
                legacy.forEach(stock::store);
                for (int i = 0; i < TownResourceChestBlockEntity.SPELL_CONFIG_SLOTS; i++) {
                    var stack = legacy.getSpellConfigItem(i);
                    if (!stack.isEmpty()) stock.storeSpell(i, stack);
                }
            }
            stock.setOwner(uuid, name);
            ledger.setDirty();
        } else if (stock == null && create) {
            stock = ledger.new Stock();
            stock.setOwner(uuid, name);
            ledger.owners.put(id, stock);
            ledger.setDirty();
        }
        return stock;
    }

    public static boolean owns(TownCenterEntity site, Player player) {
        UUID owner = FactionTags.ownerUuidOf(site);
        return owner != null ? owner.equals(player.getUUID())
                : player.getGameProfile().getName().equals(FactionTags.dataOf(site).owner);
    }

    public static boolean open(TownCenterEntity site, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator() || !player.isAlive()
                || !site.isAlive() || player.level() != site.level() || !owns(site, player)) return false;
        migrate(site);
        Stock stock = stock(player, true);
        stock.refill();
        return serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> {
            stock.openedFrom = site;
            return TownResourceChestMenu.server(id, inventory, stock);
        }, Component.translatable("menu.commandable_gunners.resource_station"))).isPresent();
    }

    /** 先收走旧库存，再拆原方块，避免原箱子的掉落逻辑重复发物品。 */
    public static void migrate(TownCenterEntity site) {
        if (!(site.level() instanceof ServerLevel level)) return;
        BlockPos pos = site.resourceChestPos();
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof TownResourceChestBlockEntity old)
                || old.isStrongholdChest()) return;
        UUID id = FactionTags.ownerUuidOf(site);
        String name = FactionTags.dataOf(site).owner;
        if (name == null) name = "";
        UUID holder = old.getHolderTownId();
        if (holder != null && !holder.equals(site.getUUID())) return;
        if (old.getOwnerId() != null && id != null && !old.getOwnerId().equals(id)) return;
        if (holder == null && old.getOwnerName() != null && !old.getOwnerName().equals(name)
                && (id == null || !id.equals(old.getOwnerId()))) return;
        if (id == null) id = old.getOwnerId();
        if (id == null && name.isEmpty()) return;
        ServerPlayer owner = id == null ? level.getServer().getPlayerList().getPlayerByName(name)
                : level.getServer().getPlayerList().getPlayer(id);
        Stock stock;
        if (owner != null) {
            stock = stock(owner, true);
        } else {
            var ledger = get(level.getServer());
            stock = ledger.owners.computeIfAbsent(key(id, name), ignored -> ledger.new Stock());
            stock.setOwner(id, name);
        }
        for (int i = 0; i < old.getContainerSize(); i++) stock.store(old.getItem(i));
        for (int i = 0; i < TownResourceChestBlockEntity.SPELL_CONFIG_SLOTS; i++) stock.storeSpell(i, old.getSpellConfigItem(i));
        old.clearContent();
        for (int i = 0; i < TownResourceChestBlockEntity.SPELL_CONFIG_SLOTS; i++) old.setSpellConfigItem(i, ItemStack.EMPTY);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        if (owner != null) {
            var binding = ResourceDepot.of(owner);
            if (binding != null && binding.dimension().equals(level.dimension()) && binding.pos().equals(pos)) {
                ResourceDepot.forceUnbind(owner);
            }
        }
    }

    private static ResourceStation load(CompoundTag tag) {
        var ledger = new ResourceStation();
        for (Tag entry : tag.getList("Owners", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            var stock = ledger.new Stock();
            stock.load(row.getCompound("Inventory"));
            for (Tag saved : row.getList("Overflow", Tag.TAG_COMPOUND)) {
                var item = (CompoundTag) saved;
                var stack = ItemStack.of(item.getCompound("Item")).copyWithCount(item.getInt("Size"));
                if (!stack.isEmpty()) stock.overflow.add(stack);
            }
            ledger.owners.put(row.getString("Owner"), stock);
        }
        return ledger;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var entries = new ListTag();
        owners.forEach((key, stock) -> {
            var row = new CompoundTag();
            row.putString("Owner", key);
            row.put("Inventory", stock.saveWithoutMetadata());
            var overflow = new ListTag();
            for (var stack : stock.overflow) {
                var item = new CompoundTag();
                item.put("Item", stack.copyWithCount(1).save(new CompoundTag()));
                item.putInt("Size", stack.getCount());
                overflow.add(item);
            }
            row.put("Overflow", overflow);
            entries.add(row);
        });
        tag.put("Owners", entries);
        return tag;
    }

    public final class Stock extends TownResourceChestBlockEntity {
        private final List<ItemStack> overflow = new ArrayList<>();
        private TownCenterEntity openedFrom;

        private Stock() { super(BlockPos.ZERO, ModBlocks.TOWN_RESOURCE_CHEST.get().defaultBlockState()); }

        @Override public void setChanged() { ResourceStation.this.setDirty(); }

        // 这个库存没有世界坐标，不播放箱盖声音，也不登记方块的开关状态。
        @Override public void startOpen(Player player) {}
        @Override public void stopOpen(Player player) { openedFrom = null; }
        // 原仓库菜单每次检查的是 canOpen，而不是普通箱子的 stillValid。
        @Override public boolean canOpen(Player player) {
            return openedFrom != null && openedFrom.isAlive() && openedFrom.level() == player.level()
                    && !player.isSpectator() && player.getUUID().equals(getOwnerId()) && owns(openedFrom, player);
        }

        public void forEach(Consumer<ItemStack> visitor) {
            for (int i = 0; i < getContainerSize(); i++) visitor.accept(getItem(i));
            overflow.forEach(visitor);
        }

        /** 普通入库只占用可见格子；旧存档迁移及自动发放允许暂存超出的物品。 */
        public ItemStack insert(ItemStack source) {
            if (source.isEmpty()) return ItemStack.EMPTY;
            int remaining = source.getCount();
            for (int i = 0; i < getContainerSize() && remaining > 0; i++) {
                var stack = getItem(i);
                if (stack.isEmpty() || !ItemStack.isSameItemSameTags(stack, source)) continue;
                int added = Math.min(remaining, Math.max(0, getMaxStackSize() - stack.getCount()));
                if (added > 0) {
                    stack.grow(added);
                    remaining -= added;
                }
            }
            for (int i = 0; i < getContainerSize() && remaining > 0; i++) {
                if (!getItem(i).isEmpty()) continue;
                int added = Math.min(remaining, getMaxStackSize());
                setItem(i, source.copyWithCount(added));
                remaining -= added;
            }
            if (remaining != source.getCount()) setChanged();
            return source.copyWithCount(remaining);
        }

        void store(ItemStack stack) {
            var left = insert(stack);
            if (!left.isEmpty()) {
                overflow.add(left);
                setChanged();
            }
        }

        private void storeSpell(int slot, ItemStack stack) {
            if (stack.isEmpty()) return;
            if (getSpellConfigItem(slot).isEmpty()) setSpellConfigItem(slot, stack.copy());
            else store(stack);
        }

        public void refill() {
            var iterator = overflow.listIterator();
            while (iterator.hasNext()) {
                var left = insert(iterator.next());
                if (left.isEmpty()) iterator.remove();
                else iterator.set(left);
            }
        }

        public void take(BuildCost.Material material, int amount, List<ItemStack> taken) {
            int remaining = amount;
            for (int i = 0; i < getContainerSize() && remaining > 0; i++) {
                var stack = getItem(i);
                if (stack.isEmpty() || !material.counts(stack)) continue;
                var part = removeItem(i, remaining);
                remaining -= part.getCount();
                if (!part.isEmpty()) taken.add(part);
            }
            var iterator = overflow.iterator();
            while (remaining > 0 && iterator.hasNext()) {
                var stack = iterator.next();
                if (!material.counts(stack)) continue;
                var part = stack.split(remaining);
                remaining -= part.getCount();
                taken.add(part);
                if (stack.isEmpty()) iterator.remove();
            }
            if (remaining != amount) setChanged();
        }
    }
}

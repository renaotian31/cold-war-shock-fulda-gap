package cn.blockforge.generated.commandablegunners;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.function.Function;

/** 施工中与完工建筑共用，阵营与玩家可修改的显示名分开保存。 */
public interface WarsawBuilding {
    String SAVE_KEY = "commandable_gunners:WarsawBuilding";
    String COLLISION_VERSION = "CGWarsawCollisionV2";

    boolean cg$isPowerStation();
    void cg$setPowerStation(boolean value);
    static boolean powerStation(Entity entity) {
        return entity instanceof WarsawBuilding site && site.cg$isPowerStation();
    }
    static boolean usesWarsawLayout(Entity entity) {
        return isWarsaw(entity) && !powerStation(entity);
    }
    boolean cg$isWarsaw();
    void cg$setWarsaw(boolean warsaw);

    /** 两种工地都必须在铺设结构前保留建筑用途，不能只复制阵营。 */
    static void transferToFinished(Entity site, Entity finished) {
        if (!(finished instanceof WarsawBuilding building)) return;
        if (powerStation(site)) building.cg$setPowerStation(true);
        if (isWarsaw(site)) building.cg$setWarsaw(true);
    }

    static boolean isWarsaw(Entity entity) {
        // 旧存档的完工实体可能只剩可翻译名称；它也会随实体同步给客户端。
        return entity instanceof WarsawBuilding building && (building.cg$isWarsaw() || legacyName(entity.getCustomName()));
    }

    /** 返回建筑实体当前应使用的模型资源；未替换的华约建筑继续沿用北约模型。 */
    public static String modelPath(Entity entity) {
        String original = NatoBuildingCollision.path(entity);
        if (!usesWarsawLayout(entity)) return original.equals("stable") && !NatoBuildingCollision.expandedFactory(entity)
                ? "stable_legacy" : original;
        return switch (original) {
            case "town_center" -> "warsaw_command_post";
            case "barracks" -> "warsaw_barracks";
            case "stable" -> "warsaw_vehicle_factory";
            case "monastery" -> "warsaw_oil_field";
            default -> original;
        };
    }

    /** 旧建筑只替换仍完全吻合的模板方块，保留附近玩家方块和物资箱。 */
    static void upgradeCollision(Entity site, java.util.Collection<BlockPos> oldOffsets, List<BlockPos> newOffsets,
                                 java.util.function.BiPredicate<BlockPos, BlockState> oldState, Function<BlockPos, BlockState> newState) {
        var data = site.getPersistentData();
        if (data.getBoolean(COLLISION_VERSION)) return;
        var level = site.level();
        BlockPos origin = site.blockPosition();
        var offsets = new java.util.LinkedHashSet<>(oldOffsets);
        offsets.addAll(newOffsets);
        for (BlockPos offset : offsets) if (!level.hasChunkAt(origin.offset(offset))) return;
        boolean complete = true;
        for (BlockPos offset : offsets) {
            BlockPos pos = origin.offset(offset);
            BlockState current = level.getBlockState(pos);
            BlockState next = newState.apply(offset);
            if (current == next) continue;
            if (level.getBlockEntity(pos) == null && (oldState.test(offset, current) || current.isAir() && next != null)
                    && level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)) {
                if (next == null) next = Blocks.AIR.defaultBlockState();
                level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } else if (next != null) complete = false;
        }
        if (complete) data.putBoolean(COLLISION_VERSION, true);
    }

    // R100 只有可翻译的物品名称。不要把玩家手写的同名文本当作阵营标记。
    static boolean legacyName(Component name) {
        if (name == null || !(name.getContents() instanceof TranslatableContents text)) return false;
        return switch (text.getKey()) {
            case "item.commandable_gunners." + WarsawBuildingItem.POWER_STATION, "item.commandable_gunners.warsaw_command_post", "item.commandable_gunners.warsaw_power_plant",
                    "item.commandable_gunners.warsaw_barracks", "item.commandable_gunners.warsaw_vehicle_factory",
                    "item.commandable_gunners.warsaw_research_center", "item.commandable_gunners.warsaw_airport" -> true;
            default -> false;
        };
    }
}

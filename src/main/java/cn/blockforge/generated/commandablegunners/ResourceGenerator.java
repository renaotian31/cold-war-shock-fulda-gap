package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.CastleWallEntity;
import cn.blockforge.generated.entity_walls.UnfinishedTowerEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.WallSize;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 两阵营使用同一堆场模型，独立记录阵营和每一座建筑的收入。 */
public final class ResourceGenerator extends WallItem {
    public static final String NATO_ID = "nato_resource_generator", WARSAW_ID = "warsaw_resource_generator";
    public static final int INTERVAL = 30 * 20, INCOME = 250;
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GeneratedMod.MOD_ID);
    public static final RegistryObject<EntityType<Yard>> NATO_TYPE = type(NATO_ID);
    public static final RegistryObject<EntityType<Yard>> WARSAW_TYPE = type(WARSAW_ID);
    public final RtsFaction side;

    private static RegistryObject<EntityType<Yard>> type(String id) {
        return ENTITIES.register(id, () -> EntityType.Builder.of(Yard::new, MobCategory.MISC)
                .sized(1F, 4.55F).clientTrackingRange(10).updateInterval(3).fireImmune()
                .build(GeneratedMod.MOD_ID + ":" + id));
    }

    static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.<net.minecraftforge.event.entity.EntityAttributeCreationEvent>addListener(event -> {
            event.put(NATO_TYPE.get(), WallEntity.createAttributes(WallSize.SIEGE_WORKSHOP).build());
            event.put(WARSAW_TYPE.get(), WallEntity.createAttributes(WallSize.SIEGE_WORKSHOP).build());
        });
    }

    ResourceGenerator(RtsFaction side) {
        super(new Properties(), WallSize.SIEGE_WORKSHOP, side == RtsFaction.WARSAW ? WARSAW_TYPE : NATO_TYPE);
        this.side = side;
    }

    public static boolean entry(Enum<?> entry) {
        return entry != null && (entry.name().equals("NATO_RESOURCE_GENERATOR") || entry.name().equals("WARSAW_RESOURCE_GENERATOR"));
    }

    public static boolean matches(Entity site) {
        if (site instanceof Yard) return true;
        if (!(site instanceof UnfinishedTowerEntity tower) || tower.getWallSize() != WallSize.UNFINISHED_SIEGE_WORKSHOP) return false;
        var type = tower.targetEntityType();
        return type != null && (type == NATO_TYPE.orElse(null) || type == WARSAW_TYPE.orElse(null));
    }

    public static Component powerNotice(RtsFaction side) {
        return Component.translatable("message.commandable_gunners.resource_generator." + (side == RtsFaction.WARSAW ? "warsaw_power" : "nato_power"));
    }

    public static AABB box(BlockPos anchor) {
        // 四角灯具略超出底板；选框也包含灯具，不旋转参考图中的方形布局。
        return new AABB(-5.20, 0, -5.20, 6.20, 4.55, 6.20).move(anchor);
    }

    public static boolean loaded(Level level, BlockPos anchor) {
        BlockPos a = anchor.offset(-6, 0, -6), b = anchor.offset(6, 4, 6);
        return level.isInWorldBounds(a) && level.isInWorldBounds(b) && level.hasChunksAt(a, b)
                && level.getWorldBorder().isWithinBounds(a) && level.getWorldBorder().isWithinBounds(b);
    }

    private static NatoBuildingCollision.Kind layout() { return NatoBuildingCollision.Kind.RESOURCE_GENERATOR; }
    private static boolean replaceable(BlockState state) {
        return state.canBeReplaced() && state.getFluidState().isEmpty() && !state.hasBlockEntity();
    }

    public static boolean canPlace(Level level, BlockPos anchor, Entity worksite) {
        if (!loaded(level, anchor) || WallEntity.hasPlacementFootprintConflict(level, worksite, box(anchor))) return false;
        for (BlockPos offset : layout().offsets()) {
            if (!replaceable(level.getBlockState(anchor.offset(offset)))) return false;
        }
        return true;
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.commandable_gunners.resource_generator.tooltip", INTERVAL / 20, INCOME, RtsResources.PRODUCTION_LIMIT)
                .withStyle(ChatFormatting.GRAY));
        lines.add(powerNotice(side).copy().withStyle(ChatFormatting.GRAY));
    }

    public static final class Yard extends CastleWallEntity {
        private Yard(EntityType<Yard> type, Level level) { super(type, level, WallSize.SIEGE_WORKSHOP); }

        public boolean install(Entity worksite) {
            if (level().isClientSide) return true;
            if (!canPlace(level(), blockPosition(), worksite == null ? this : worksite)) return false;
            writeCells();
            return true;
        }

        private void writeCells() {
            var level = level();
            BlockPos anchor = blockPosition();
            for (BlockPos offset : layout().offsets()) {
                BlockPos pos = anchor.offset(offset);
                if (replaceable(level.getBlockState(pos))) {
                    level.setBlock(pos, layout().stateAt(offset), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }

        @Override protected AABB m_142242_() { return modelBox(); }
        @Override public AABB modelBox() { return box(blockPosition()); }
        @Override public AABB selectionBox() { return modelBox(); }
        @Override public AABB placementFootprintBox() { return modelBox(); }
        @Override public List<AABB> solidBoxes() { return List.of(); }
        @Override public List<BlockPos> structurePositions() { return layout().offsets().stream().map(blockPosition()::offset).toList(); }
        @Override protected BlockState structureStateFor(BlockPos origin, boolean alongX, BlockPos pos) {
            return layout().stateAt(pos.subtract(origin));
        }
        @Override protected boolean isStructureBlockState(BlockState state) { return layout().isCell(state); }
        @Override public boolean ownsStructureBlock(BlockPos pos) {
            BlockState expected = layout().stateAt(pos.subtract(blockPosition()));
            return expected != null && level().getBlockState(pos) == expected;
        }
        @Override public boolean placeStructureBlocks() { return install(null); }
        @Override protected void restoreStructure() {
            if (!level().isClientSide && isAlive() && loaded(level(), blockPosition())) writeCells();
        }
        @Override protected void restoreFoundationAndSnow() {} // 原模型平台自带底板，不铺其他方块。
        @Override public ItemStack m_142340_() {
            return (getType() == WARSAW_TYPE.get() ? GeneratedMod.WARSAW_RESOURCE_GENERATOR : GeneratedMod.NATO_RESOURCE_GENERATOR)
                    .get().getDefaultInstance();
        }
    }
}

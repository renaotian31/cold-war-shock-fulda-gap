package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.CastleWallEntity;
import cn.blockforge.generated.entity_walls.UnitProduction;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** 独立于发电厂，只为北约载具提供名额；沿用工坊模板的施工及拆除流程。 */
public final class NatoFuelDepot extends WallItem {
    public static final String ID = "nato_fuel_depot";

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GeneratedMod.MOD_ID);
    public static final net.minecraftforge.registries.RegistryObject<EntityType<DepotEntity>> TYPE = ENTITIES.register(ID,
            () -> EntityType.Builder.<DepotEntity>of(DepotEntity::new, MobCategory.MISC).sized(1, 4)
                    .clientTrackingRange(10).updateInterval(3).fireImmune().build(GeneratedMod.MOD_ID + ":" + ID));

    static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener(NatoFuelDepot::attributes);
    }

    private static void attributes(net.minecraftforge.event.entity.EntityAttributeCreationEvent event) {
        event.put(TYPE.get(), LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 200)
                .add(Attributes.ARMOR, 8).add(Attributes.MOVEMENT_SPEED, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).build());
    }

    NatoFuelDepot() { super(new Properties(), WallSize.SIEGE_WORKSHOP, TYPE); }

    public static boolean finished(Entity site) { return site instanceof DepotEntity; }

    public static boolean matches(Entity site) {
        return finished(site) || site instanceof UnfinishedTowerEntity tower
                && tower.getWallSize() == WallSize.UNFINISHED_SIEGE_WORKSHOP
                && tower.targetEntityType() == TYPE.orElse(null);
    }

    public static AABB box(BlockPos anchor) {
        return new AABB(-8, 0, -9, 9, 4, 9).move(anchor);
    }

    public static boolean loaded(Level level, BlockPos anchor) {
        BlockPos a = anchor.offset(-8, 0, -9), b = anchor.offset(8, 3, 8);
        return level.isInWorldBounds(a) && level.isInWorldBounds(b) && level.hasChunksAt(a, b)
                && level.getWorldBorder().isWithinBounds(a) && level.getWorldBorder().isWithinBounds(b);
    }

    public static List<BlockPos> offsets() { return NatoBuildingCollision.Kind.FUEL_DEPOT.offsets(); }

    public static boolean canPlace(Level level, BlockPos anchor, Entity worksite) {
        if (!loaded(level, anchor) || WallEntity.hasPlacementFootprintConflict(level, worksite, box(anchor))) return false;
        for (BlockPos offset : offsets()) {
            var pos = anchor.offset(offset);
            var state = level.getBlockState(pos);
            if (!state.canBeReplaced() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
        }
        return true;
    }

    public static boolean install(WallEntity site, Entity worksite) {
        Level level = site.level();
        if (level.isClientSide) return true;
        BlockPos anchor = site.blockPosition();
        if (!canPlace(level, anchor, worksite == null ? site : worksite)) return false;
        writeCells(level, anchor);
        return true;
    }

    public static void repair(WallEntity site) {
        if (!site.level().isClientSide && site.isAlive() && loaded(site.level(), site.blockPosition())) {
            writeCells(site.level(), site.blockPosition());
        }
    }

    private static void writeCells(Level level, BlockPos anchor) {
        for (var offset : offsets()) {
            var pos = anchor.offset(offset);
            var state = level.getBlockState(pos);
            var expected = NatoBuildingCollision.Kind.FUEL_DEPOT.stateAt(offset);
            if (state != expected && state.canBeReplaced() && state.getFluidState().isEmpty() && !state.hasBlockEntity()) {
                level.setBlock(pos, expected, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    public static final class DepotEntity extends CastleWallEntity {
        DepotEntity(EntityType<DepotEntity> type, Level level) { super(type, level, WallSize.SIEGE_WORKSHOP); }

        // 施工仍沿用工坊，生产只接收储油设施升级，不开放工坊单位。
        @Override public UnitProduction.Building productionBuilding() { return UnitProduction.Building.MONASTERY; }
        @Override public UnitProduction[] productionMenu() { return FacilityUpgrade.menu(this); }
        @Override public boolean isProductionBuilding() { return true; }

        @Override public AABB placementFootprintBox() { return box(blockPosition()); }
        @Override public AABB modelBox() { return box(blockPosition()); }
        @Override public AABB selectionBox() { return modelBox(); }
        @Override public List<AABB> solidBoxes() { return List.of(); } // 使用分块碰撞，保留围栏入口。
        @Override public List<BlockPos> structurePositions() {
            return offsets().stream().map(blockPosition()::offset).toList();
        }
        @Override protected BlockState structureStateFor(BlockPos origin, boolean alongX, BlockPos pos) {
            return NatoBuildingCollision.Kind.FUEL_DEPOT.stateAt(pos.subtract(origin));
        }
        @Override protected boolean isStructureBlockState(BlockState state) {
            return NatoBuildingCollision.Kind.FUEL_DEPOT.isCell(state);
        }
        @Override public boolean ownsStructureBlock(BlockPos pos) {
            var expected = structureStateFor(blockPosition(), false, pos);
            return expected != null && level().getBlockState(pos) == expected;
        }
        @Override public boolean placeStructureBlocks() { return install(this, null); }
        @Override protected void restoreStructure() { repair(this); }
        @Override protected void restoreFoundationAndSnow() {} // 没有放置额外的地基方块。
        @Override public ItemStack m_142340_() { return GeneratedMod.NATO_FUEL_DEPOT.get().getDefaultInstance(); }
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}

package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.mixin.NatoWarCrewAccess;
import cn.blockforge.generated.entity_walls.FactionTags;
import cn.blockforge.generated.entity_walls.ModBalance;
import cn.blockforge.generated.entity_walls.SiegeWorkshopEntity;
import cn.blockforge.generated.entity_walls.WallEntity;
import cn.blockforge.generated.entity_walls.WallSize;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class Helipad {
    private static final double HEIGHT = 1.5;
    private static final int GROUND_OFFSET = -1;
    public static final int NATO = 1, WARSAW = 2;
    public static final String SAVE_KEY = "commandable_gunners:helipad_side";
    public static final String GROUND_KEY = "commandable_gunners:helipad_in_ground";
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GeneratedMod.MOD_ID);
    public static final net.minecraftforge.registries.RegistryObject<EntityType<SiegeWorkshopEntity>> NATO_TYPE = registerType("nato_helipad");
    public static final net.minecraftforge.registries.RegistryObject<EntityType<SiegeWorkshopEntity>> WARSAW_TYPE = registerType("warsaw_helipad");
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, GeneratedMod.MOD_ID);
    private static final net.minecraftforge.registries.RegistryObject<Block> BASE = BLOCKS.register("helipad_base", () -> new PadBlock(16));
    private static final net.minecraftforge.registries.RegistryObject<Block> TOP = BLOCKS.register("helipad_top", () -> new PadBlock(8));
    private static final List<BlockPos> CELLS = cells();

    public interface Side {
        int cg$helipadSide();
        boolean cg$helipadInGround();
        void cg$setHelipad(int side, boolean inGround);
        boolean cg$aircraftOccupied();
        void cg$setAircraftOccupied(boolean occupied);
    }

    private Helipad() {}
    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(Helipad::attributes);
    }

    private static net.minecraftforge.registries.RegistryObject<EntityType<SiegeWorkshopEntity>> registerType(String path) {
        var size = WallSize.SIEGE_WORKSHOP;
        return ENTITIES.register(path, () -> EntityType.Builder.<SiegeWorkshopEntity>of(SiegeWorkshopEntity::new, MobCategory.MISC)
                .sized(size.thicknessBlocks(), size.heightBlocks()).clientTrackingRange(10).updateInterval(3)
                .fireImmune().build(GeneratedMod.MOD_ID + ":" + path));
    }

    private static void attributes(net.minecraftforge.event.entity.EntityAttributeCreationEvent event) {
        String template = "entity_walls:siege_workshop";
        var attributes = LivingEntity.createLivingAttributes()
                .add(Attributes.MAX_HEALTH, ModBalance.buildingHealth(template, 200))
                .add(Attributes.ARMOR, ModBalance.buildingArmor(template, 8))
                .add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1).build();
        event.put(NATO_TYPE.get(), attributes);
        event.put(WARSAW_TYPE.get(), attributes);
    }

    public static int sideOfType(EntityType<?> type) {
        if (type == null) return 0;
        return type == WARSAW_TYPE.orElse(null) ? WARSAW : type == NATO_TYPE.orElse(null) ? NATO : 0;
    }

    public static int side(Entity entity) {
        if (entity == null) return 0;
        int registeredSide = sideOfType(entity.getType());
        if (registeredSide != 0) return registeredSide;
        return entity instanceof Side pad ? pad.cg$helipadSide() : 0;
    }

    // 旧存档的两种停机坪共用工坊编号；仅在生产总览里换成各自的分组编号。
    public static EntityType<?> rosterType(WallEntity entity) {
        if (entity instanceof SiegeWorkshopEntity) {
            int side = side(entity);
            if (side == WARSAW) return WARSAW_TYPE.get();
            if (side == NATO) return NATO_TYPE.get();
        }
        return entity.getType();
    }

    public static boolean matches(Entity entity) { return side(entity) != 0; }
    public static void transfer(Entity worksite, Entity finished) {
        int side = side(worksite);
        if (side != 0 && finished instanceof Side pad) {
            pad.cg$setHelipad(side, inGround(worksite));
            finished.setCustomName(name(side));
        }
    }

    public static Component name(int side) { return Component.translatable(nameKey(side)); }
    private static String nameKey(int side) {
        return "item.commandable_gunners." + (side == WARSAW ? "warsaw_helipad" : "nato_helipad");
    }

    public static int sideOfName(Component name) {
        if (name != null && name.getContents() instanceof TranslatableContents contents) {
            if (nameKey(WARSAW).equals(contents.getKey())) return WARSAW;
            if (nameKey(NATO).equals(contents.getKey())) return NATO;
        }
        return 0;
    }
    private static boolean inGround(Entity site) {
        return site instanceof Side pad && pad.cg$helipadInGround();
    }
    public static BlockPos baseAnchor(Entity site) {
        return inGround(site) ? site.blockPosition().offset(0, GROUND_OFFSET, 0) : site.blockPosition();
    }
    private static AABB box(BlockPos base) {
        return new AABB(base.getX() - 4, base.getY(), base.getZ() - 4,
                base.getX() + 5, base.getY() + HEIGHT, base.getZ() + 5);
    }
    public static AABB placementBox(double x, double y, double z) {
        return box(BlockPos.containing(x, y, z).offset(0, GROUND_OFFSET, 0));
    }
    public static AABB box(Entity entity) { return box(baseAnchor(entity)); }
    public static Vec3 spawn(Entity entity) { return Vec3.atBottomCenterOf(baseAnchor(entity)).add(0, HEIGHT, 0); }

    private static List<BlockPos> cells() {
        var cells = new ArrayList<BlockPos>(162);
        for (int y = 0; y < 2; y++) for (int z = -4; z <= 4; z++) for (int x = -4; x <= 4; x++) {
            cells.add(new BlockPos(x, y, z));
        }
        return List.copyOf(cells);
    }

    public static List<BlockPos> positions(Entity site) { return CELLS.stream().map(baseAnchor(site)::offset).toList(); }
    public static boolean isCell(BlockState state) { return state.is(BASE.get()) || state.is(TOP.get()); }
    public static BlockState stateAt(BlockPos base, BlockPos pos) {
        return (base.getY() == pos.getY() ? BASE.get() : TOP.get()).defaultBlockState();
    }

    public static boolean canPlace(Level level, BlockPos cell) {
        return clear(level, cell.offset(0, GROUND_OFFSET, 0), false, true);
    }

    private static boolean clear(Level level, BlockPos base, boolean allowPadCells, boolean replaceSurface) {
        for (var off : CELLS) {
            var pos = base.offset(off);
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
            var state = level.getBlockState(pos);
            if (allowPadCells && state == stateAt(base, pos)) continue;
            if (isCell(state) || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
            if (!state.canBeReplaced() && !(replaceSurface && off.getY() == 0 && state.getDestroySpeed(level, pos) >= 0)) return false;
        }
        return true;
    }

    public static boolean install(WallEntity site, boolean completing) {
        var level = site.level();
        if (level.isClientSide) return true;
        var anchor = baseAnchor(site);
        // 只在完工时允许地基替换地表；日常补方块不能挖掉玩家后来放的实心方块。
        if (!clear(level, anchor, true, completing && inGround(site))) return false;
        for (var off : CELLS) {
            var pos = anchor.offset(off);
            var target = stateAt(anchor, pos);
            if (level.getBlockState(pos) != target) level.setBlock(pos, target, Block.UPDATE_ALL);
        }
        return true;
    }

    private static boolean blocked(WallEntity site, String reason) {
        var owner = FactionTags.ownerUuidOf(site);
        if (owner != null && site.level() instanceof ServerLevel level && !NatoWarCrewAccess.cg$isManaged(site)) {
            var player = level.getServer().getPlayerList().getPlayer(owner);
            if (player != null && player.distanceToSqr(site) < 256 * 256) {
                player.displayClientMessage(Component.literal("直升机等待交付：" + reason + "，稍后自动重试").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
            }
        }
        return false;
    }

    // 外框只用来找附近的障碍，机尾和旋翼之间的空白不算机身。
    private static boolean touches(VehicleEntity vehicle, AABB obstacle) {
        if (vehicle.getBoundingBox().intersects(obstacle)) return true;
        for (var part : vehicle.getOBBs()) {
            if (com.atsuishio.superbwarfare.tools.OBB.isColliding(part, obstacle)) return true;
        }
        return false;
    }

    public static boolean produce(WallEntity site, EntityType<?> type) {
        if (!(site.level() instanceof ServerLevel level)) return false;
        if (HelipadBindings.occupied(site)) return blocked(site, "停机坪已有绑定飞机");
        if (RtsCapacity.vehicleLocked(site)) return blocked(site, "载具名额已满");
        if (type == null || !(type.create(level) instanceof VehicleEntity vehicle)) return blocked(site, "机型数据不可用");
        var pos = spawn(site);
        vehicle.moveTo(pos.x, pos.y, pos.z, site.getYRot(), 0);
        var area = VehicleDeployItem.placementBounds(vehicle);
        if (area.minY < pos.y) {
            vehicle.moveTo(pos.x, pos.y + (pos.y - area.minY), pos.z, site.getYRot(), 0);
            area = VehicleDeployItem.placementBounds(vehicle);
        }
        var bounds = area.deflate(0.001);
        if (bounds.maxY >= level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(bounds)
                || !level.hasChunksAt(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                        BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) return blocked(site, "出机范围未加载或超出边界");
        for (var shape : level.getBlockCollisions(vehicle, bounds)) {
            for (var solid : shape.toAabbs()) {
                if (solid.intersects(bounds) && touches(vehicle, solid)) return blocked(site, "方块挡住机体或旋翼");
            }
        }
        if (level.containsAnyLiquid(bounds)) {
            for (var cell : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                    BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
                var fluid = level.getFluidState(cell);
                if (!fluid.isEmpty() && touches(vehicle, new AABB(cell).setMaxY(cell.getY() + fluid.getHeight(level, cell))))
                    return blocked(site, "出机位置有液体");
            }
        }
        for (var e : level.getEntities(vehicle, bounds, e -> e != site && e.isAlive() && !e.isSpectator()
                && !(e instanceof VehicleEntity) && (e instanceof LivingEntity || e.isPickable()))) {
            if (touches(vehicle, e.getBoundingBox())) return blocked(site, e.getName().getString() + "挡住出机位置");
        }
        for (var other : level.getEntitiesOfClass(VehicleEntity.class, bounds.inflate(7, 0, 7), VehicleEntity::isAlive)) {
            if (VehicleDeployItem.placementBounds(other).intersects(bounds))
                return blocked(site, "其他载具挡住出机位置");
        }
        boolean warsaw = side(site) == WARSAW;
        VehicleDeployItem.applyFactionAppearance(vehicle);
        FactionTags.copyData(site, vehicle);
        var owner = FactionTags.ownerUuidOf(site);
        if (owner != null) vehicle.setLastDriverUUID(owner.toString());
        if (!VehicleCrew.deliverHelicopter(level, vehicle, warsaw, unit -> {
            SquadRecruitment.enlistProduced(unit, owner, vehicle.blockPosition(), vehicle.getYRot());
            FactionTags.copyData(site, unit);
            NatoWarCrewAccess.cg$inherit(site, unit);
        })) return blocked(site, "飞机或机组未能入场");
        if (vehicle.hasEnergyStorage() && vehicle.getEnergy() <= 0) vehicle.setEnergy(vehicle.getMaxEnergy());
        RtsCapacity.registerVehicle(site, vehicle);
        HelipadBindings.bind(level, site, vehicle);
        return true;
    }

    private static final class PadBlock extends Block {
        private final VoxelShape shape;
        private PadBlock(double pixels) {
            super(BlockBehaviour.Properties.of().strength(-1, 3600000).noLootTable().noOcclusion());
            shape = Block.box(0, 0, 0, 16, pixels, 16);
        }
        @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
        @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return shape; }
        @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return shape; }
    }
}

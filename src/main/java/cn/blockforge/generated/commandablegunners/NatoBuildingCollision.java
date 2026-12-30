package cn.blockforge.generated.commandablegunners;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class NatoBuildingCollision {
    public static final String INSTALLED = "commandable_gunners_nato_building_layout";
    private static final String AIRPORT_RESIZED = "commandable_gunners_airport_single_36r";
    private static final int OLD_SOUTH = 13;
    private static final int LEGACY_HALF_WIDTH = 25;
    private static final int LEGACY_SOUTH = 36;
    private static final int LEGACY_HEIGHT = 10;
    private static final String AIRPORT_CORE = "commandable_gunners_airport_single_36r_core";
    // 复用旧机场的放置点，避免已停在 36R 上的飞机随升级失去支撑。
    public static final int AIRPORT_MIN_X = -2, AIRPORT_MAX_X = 16;
    public static final int AIRPORT_SOUTH = 7;
    public static final int AIRPORT_NORTH = 67;
    public static final int AIRPORT_HEIGHT = 1;

    public static boolean runwayFloor(int x, int z) {
        return x >= AIRPORT_MIN_X && x < AIRPORT_MAX_X && z >= -AIRPORT_NORTH && z < AIRPORT_SOUTH;
    }

    /** 玩家主动清障时使用的机场模型占地；不包含机场外的整地范围。 */
    public static AABB airportClearBox(BlockPos origin) {
        return new AABB(origin.getX() + AIRPORT_MIN_X, origin.getY() - 1, origin.getZ() - AIRPORT_NORTH,
                origin.getX() + AIRPORT_MAX_X, origin.getY() + AIRPORT_HEIGHT, origin.getZ() + AIRPORT_SOUTH);
    }
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, GeneratedMod.MOD_ID);
    private static final RegistryObject<RunwayCell> RUNWAY = BLOCKS.register("nato_airport_runway", RunwayCell::new);

    public enum Kind {
        BARRACKS("barracks", "barracks", 8, 11),
        FACTORY("stable", "vehicle_factory", 9, 6),
        RESEARCH("research_center", "research", 7, 21),
        // 仅用旧机库区的尺寸迁移旧模板；北侧延长段按模型逐格补齐。
        AIRPORT("archery_range", "airport", 10, OLD_SOUTH, 17),
        POWER("monastery", "power", 7, 26),
        FUEL_DEPOT(NatoFuelDepot.ID, "fuel_depot", 9, 4),
        RESOURCE_GENERATOR(ResourceGenerator.NATO_ID, "resource_generator", 7, 5);

        public final String original, asset;
        private final int halfX, halfZ, legacyHeight;
        private final Layout layout;
        private final Layout warsawLayout;
        private final Layout oldWarsawLayout;
        private final Layout legacyFactory;
        private final IntegerProperty part;
        private static final BooleanProperty WARSAW = BooleanProperty.create("warsaw");
        private RegistryObject<Block> block;

        Kind(String original, String name, int half, int legacyHeight) {
            this(original, name, half, half, legacyHeight);
        }

        Kind(String original, String name, int halfX, int halfZ, int legacyHeight) {
            this.original = original;
            this.asset = original.equals(ResourceGenerator.NATO_ID) ? name : "nato_" + name;
            this.halfX = halfX;
            this.halfZ = halfZ;
            this.legacyHeight = legacyHeight;
            layout = readLayout(asset);
            String warsaw = warsawAsset(name);
            warsawLayout = warsaw == null ? layout : readLayout(warsaw);
            oldWarsawLayout = warsaw == null ? null : readLayout(warsaw + "_v1");
            legacyFactory = name.equals("vehicle_factory") ? readLayout("nato_vehicle_factory_legacy") : null;
            // 旧分片保留原编号；新布局放到同阵营的旧编号之后。
            int count = name.equals("airport") ? Math.max(373, layout.frames.length)
                    : Math.max(layout.frames.length + factoryPartBase(), warsawLayout.frames.length + warsawPartBase());
            part = IntegerProperty.create("part", 0, count - 1);
        }

        private static String warsawAsset(String name) {
            return switch (name) {
                case "barracks" -> "warsaw_barracks";
                case "vehicle_factory" -> "warsaw_vehicle_factory";
                case "power" -> "warsaw_oil_field";
                default -> null;
            };
        }

        private Layout layout(boolean warsaw) { return warsaw ? warsawLayout : layout; }
        public boolean hasWarsawLayout() { return oldWarsawLayout != null; }
        private int factoryPartBase() { return legacyFactory == null ? 0 : legacyFactory.frames.length; }
        private int warsawPartBase() { return oldWarsawLayout == null ? 0 : oldWarsawLayout.frames.length; }
        private Layout layout(BlockState state) {
            int index = state.getValue(part);
            if (state.getValue(WARSAW)) return index < warsawPartBase() ? oldWarsawLayout : warsawLayout;
            return legacyFactory != null && index < factoryPartBase() ? legacyFactory : layout;
        }
        private int partIndex(BlockState state, Layout selected) {
            boolean warsaw = state.getValue(WARSAW);
            int base = warsaw ? (selected == warsawLayout ? warsawPartBase() : 0) : (selected == layout ? factoryPartBase() : 0);
            int index = state.getValue(part) - base;
            return index >= 0 && index < selected.frames.length ? index : 0;
        }
        private BlockState oldWarsawState(BlockPos pos) {
            Integer index = oldWarsawLayout.parts.get(pos);
            return index == null ? null : block.get().defaultBlockState().setValue(part, index).setValue(WARSAW, true);
        }
        private BlockState legacyFactoryState(BlockPos pos) {
            Integer index = legacyFactory.parts.get(pos);
            return index == null ? null : block.get().defaultBlockState().setValue(part, index);
        }
        public List<BlockPos> offsets() { return layout.offsets; }
        public List<BlockPos> offsets(boolean warsaw) { return layout(warsaw).offsets; }
        public BlockState stateAt(BlockPos pos) { return stateAt(pos, false); }
        public BlockState stateAt(BlockPos pos, boolean warsaw) {
            Layout selected = layout(warsaw);
            Integer index = selected.parts.get(pos);
            if (index == null) return null;
            if (this == AIRPORT && pos.getY() == -1) return RUNWAY.get().defaultBlockState();
            return block.get().defaultBlockState().setValue(part, index + (warsaw ? warsawPartBase() : factoryPartBase())).setValue(WARSAW, warsaw);
        }
        public boolean isCell(BlockState state) {
            return state != null && (state.is(block.get()) || this == AIRPORT && state.getBlock() instanceof RunwayCell);
        }

        public boolean isWarsawCell(BlockState state) {
            return state.is(block.get()) && state.getValue(WARSAW);
        }
    }

    private NatoBuildingCollision() {}
    private static final class Kinds { private static final Kind[] ALL = Kind.values(); }
    public interface LegacyLayout { void cg$upgradeBuilding(); }

    public static void register(IEventBus bus) {
        for (var kind : Kinds.ALL) kind.block = BLOCKS.register(kind.asset + "_structure", () -> new StructureCell(kind));
        BLOCKS.register(bus);
        MinecraftForge.EVENT_BUS.addListener(NatoBuildingCollision::tick);
    }

    public static String path(Entity entity) {
        if (entity instanceof ResourceGenerator.Yard) return ResourceGenerator.NATO_ID; // 共用选择模型。
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return "entity_walls".equals(id.getNamespace()) || NatoFuelDepot.finished(entity) ? id.getPath() : "";
    }

    public static Kind kind(Entity entity) {
        String path = path(entity);
        for (var kind : Kinds.ALL) if (kind.original.equals(path)) return kind;
        return null;
    }

    public static boolean isNatoBarracks(Entity entity) {
        return kind(entity) == Kind.BARRACKS;
    }

    private static void tick(LivingEvent.LivingTickEvent event) {
        var entity = event.getEntity();
        if (entity.level().isClientSide || !entity.isAlive()) return;
        NatoFactory.advanceExit(entity);
        if (!(entity instanceof LegacyLayout layout) || (entity.tickCount >= 2 && entity.tickCount % 100 != 0)) return;
        Kind kind = kind(entity);
        boolean installed = entity.getPersistentData().getBoolean(INSTALLED);
        if (kind != null && kind.hasWarsawLayout() && WarsawBuilding.usesWarsawLayout(entity) && installed) {
            if (entity.getPersistentData().getBoolean(WarsawBuilding.COLLISION_VERSION)) return;
            var previous = new java.util.LinkedHashSet<>(kind.oldWarsawLayout.offsets);
            previous.addAll(kind.offsets());
            if (kind == Kind.FACTORY) previous.addAll(kind.legacyFactory.offsets);
            WarsawBuilding.upgradeCollision(entity, previous, kind.offsets(true), (offset, state) ->
                    state == kind.oldWarsawState(offset) || state == kind.stateAt(offset)
                            || kind == Kind.FACTORY && state == kind.legacyFactoryState(offset),
                    offset -> kind.stateAt(offset, true));
            return;
        }
        if (kind == Kind.FACTORY && installed && !entity.getPersistentData().getBoolean(NatoFactory.EXPANDED)) {
            if (factoryAreaClear(entity, true)) installFactoryExpansion(entity);
            return;
        }
        if (kind != null && (!entity.getPersistentData().getBoolean(INSTALLED)
                || kind == Kind.AIRPORT && !entity.getPersistentData().getBoolean(AIRPORT_RESIZED))) {
            if (kind == Kind.AIRPORT && entity.getPersistentData().getBoolean(AIRPORT_CORE)) extendAirport(entity);
            else layout.cg$upgradeBuilding();
        }
    }

    public static boolean expandedFactory(Entity site) {
        var kind = Kind.FACTORY;
        var state = site.level().getBlockState(site.blockPosition().offset(7, 0, 0));
        return state.is(kind.block.get()) && !state.getValue(Kind.WARSAW) && state.getValue(kind.part) >= kind.factoryPartBase();
    }

    static boolean ownFactoryCell(Entity site, BlockPos pos, BlockState state) {
        if (!Kind.FACTORY.isCell(state) || Kind.FACTORY.isWarsawCell(state)) return false;
        BlockPos offset = pos.subtract(site.blockPosition());
        return state == (expandedFactory(site) ? Kind.FACTORY.stateAt(offset) : Kind.FACTORY.legacyFactoryState(offset));
    }

    public static List<BlockPos> factoryOffsets(Entity site) {
        var factory = Kind.FACTORY;
        if (WarsawBuilding.usesWarsawLayout(site)) return factory.offsets(true);
        if (site.level().isClientSide ? expandedFactory(site) : site.getPersistentData().getBoolean(NatoFactory.EXPANDED)) {
            return factory.offsets();
        }
        return factory.legacyFactory.offsets;
    }

    static boolean factoryDoorCell(Entity site, BlockPos pos) {
        BlockPos offset = pos.subtract(site.blockPosition());
        Layout selected = offset.getZ() == -8 ? Kind.FACTORY.layout
                : offset.getZ() == -5 ? Kind.FACTORY.legacyFactory : null;
        if (selected == null) return false;
        Integer index = selected.parts.get(offset);
        if (index == null) return false;
        int[] frames = selected.frames[index];
        return frames[0] != frames[frames.length - 1];
    }

    public static AABB factoryFootprint(BlockPos origin) {
        return new AABB(origin.offset(-14, -1, -12), origin.offset(15, 9, 11));
    }

    public static boolean factoryAreaClear(Entity site, boolean upgrading) {
        Level level = site.level();
        BlockPos origin = site.blockPosition();
        if (!level.hasChunksAt(origin.offset(-14, -1, -12), origin.offset(14, 8, 10))) return false;
        AABB footprint = factoryFootprint(origin);
        if (!level.getEntitiesOfClass(cn.blockforge.generated.entity_walls.WallEntity.class,
                footprint.inflate(75, 20, 75), other -> other != site && other.isAlive()
                        && !(origin.equals(other.blockPosition()) && path(other).equals("unfinished_stable"))
                        && other.placementFootprintBox().intersects(footprint)).isEmpty()) return false;
        Kind factory = Kind.FACTORY;
        for (BlockPos offset : factory.offsets()) {
            BlockPos pos = origin.offset(offset);
            var state = level.getBlockState(pos);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || level.getBlockEntity(pos) != null) return false;
            if (state.canBeReplaced()) continue;
            if (upgrading && (state == factory.legacyFactoryState(offset) || state == factory.stateAt(offset))) continue;
            return false;
        }
        return true;
    }

    public static void installFactoryExpansion(Entity site) {
        Kind factory = Kind.FACTORY;
        Level level = site.level();
        BlockPos origin = site.blockPosition();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos offset : factory.legacyFactory.offsets) {
            BlockPos pos = origin.offset(offset);
            if (factory.stateAt(offset) == null && level.getBlockEntity(pos) == null
                    && level.getBlockState(pos) == factory.legacyFactoryState(offset)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
            }
        }
        for (BlockPos offset : factory.offsets()) {
            BlockPos pos = origin.offset(offset);
            level.setBlock(pos, factory.stateAt(offset), flags);
        }
        site.getPersistentData().putBoolean(NatoFactory.EXPANDED, true);
        site.getPersistentData().putBoolean(INSTALLED, true);
    }

    public static boolean airportLoaded(Level level, BlockPos anchor) {
        return !level.isOutsideBuildHeight(anchor.below()) && !level.isOutsideBuildHeight(anchor.above(AIRPORT_HEIGHT - 1))
                && level.hasChunksAt(anchor.offset(-LEGACY_HALF_WIDTH, -1, -AIRPORT_NORTH),
                anchor.offset(LEGACY_HALF_WIDTH - 1, LEGACY_HEIGHT - 1, LEGACY_SOUTH - 1));
    }

    /** 只填充模型所需的格子，不清空外围的玩家方块。 */
    public static void extendAirport(Entity entity) {
        Level level = entity.level();
        BlockPos anchor = entity.blockPosition();
        if (!airportLoaded(level, anchor)) return;
        // 旧布局的道面在 y=0；移走旧跑道、坡道、机库后墙和屋顶，避免产生隐形台阶。
        var data = entity.getPersistentData();
        if (!AirportFoundation.installed(entity)) AirportFoundation.pave(entity, null, false);
        if (!data.getBoolean(AIRPORT_CORE)) {
            // 仅升级旧机场时扫描旧占地；新机场不触碰旁边建筑的任何格子。
            if (data.getBoolean(INSTALLED)) {
                for (int x = -LEGACY_HALF_WIDTH; x < LEGACY_HALF_WIDTH; x++) {
                    for (int z = -AIRPORT_NORTH; z < LEGACY_SOUTH; z++) {
                        for (int y = -1; y < LEGACY_HEIGHT; y++) {
                            var offset = new BlockPos(x, y, z);
                            if (Kind.AIRPORT.stateAt(offset) != null) continue;
                            var pos = anchor.offset(offset);
                            if (Kind.AIRPORT.isCell(level.getBlockState(pos)) && level.getBlockEntity(pos) == null) {
                                var restored = y == -1 ? AirportFoundation.original(entity, pos) : null;
                                level.setBlock(pos, restored == null ? Blocks.AIR.defaultBlockState() : restored,
                                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                            }
                        }
                    }
                }
            }
            data.putBoolean(AIRPORT_CORE, true);
        }
        boolean complete = true;
        for (BlockPos offset : Kind.AIRPORT.offsets()) {
            if (offset.getY() < 0) continue; // 地表仅在首次铺装时替换一次。
            BlockPos pos = anchor.offset(offset);
            BlockState current = level.getBlockState(pos);
            var next = Kind.AIRPORT.stateAt(offset);
            if (current == next) continue;
            boolean oldCell = offset.getZ() < OLD_SOUTH && Kind.AIRPORT.isCell(current);
            if ((current.canBeReplaced() || oldCell) && level.getBlockEntity(pos) == null) {
                level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } else complete = false;
        }
        entity.getPersistentData().putBoolean(AIRPORT_RESIZED, complete);
    }

    /** 旧布局只在原位置仍与模板相同时更换，避免清除玩家放置的方块。 */
    public static void migrate(Entity entity, Kind kind, Function<BlockPos, BlockState> original) {
        Level level = entity.level();
        BlockPos anchor = entity.blockPosition();
        for (int x : new int[]{-kind.halfX, 0, kind.halfX - 1}) for (int z : new int[]{-kind.halfZ, 0, kind.halfZ - 1}) {
            if (!level.hasChunkAt(anchor.offset(x, 0, z))) return;
        }
        boolean resizing = kind == Kind.AIRPORT && entity.getPersistentData().getBoolean(INSTALLED);
        if (kind == Kind.AIRPORT && !airportLoaded(level, anchor)) return;
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        boolean warsaw = WarsawBuilding.usesWarsawLayout(entity);
        var offset = new BlockPos.MutableBlockPos();
        for (int y = 0; y < kind.legacyHeight; y++) for (int x = -kind.halfX; x < kind.halfX; x++) {
            for (int z = -kind.halfZ; z < kind.halfZ; z++) {
                offset.set(x, y, z);
                BlockPos pos = anchor.offset(offset);
                var old = resizing ? null : original.apply(offset);
                var current = level.getBlockState(pos);
                var next = kind == Kind.FACTORY && !warsaw ? kind.legacyFactoryState(offset) : kind.stateAt(offset, warsaw);
                if (level.getBlockEntity(pos) != null) continue;
                if (next != null && (current.isAir() || current == old || kind.isCell(current))) {
                    if (current != next) level.setBlock(pos, next, flags);
                } else if (next == null && ((old != null && !old.isAir() && current == old)
                        || (kind == Kind.AIRPORT && kind.isCell(current)))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
                }
            }
        }
        if (kind == Kind.AIRPORT) extendAirport(entity);
        entity.getPersistentData().putBoolean(INSTALLED, true);
    }

    public static int doorFrame(long time, int frames) {
        int t = Math.floorMod(time, 240);
        int progress = t < 60 ? 0 : t < 80 ? t - 60 : t < 200 ? 20 : t < 220 ? 220 - t : 0;
        return (frames - 1) * progress / 20;
    }

    // 1.20.1 不会把动态门的方块形状缓存为实心地面。主跑道使用固定整格，
    // 使高度图和起飞时的顶面支撑检查均能识别它，机库、灯具和标线不受影响。
    private static final class RunwayCell extends Block {
        private static final List<AABB> BOXES = List.of(new AABB(0, 0, 0, 1, 1, 1));

        RunwayCell() {
            super(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noOcclusion().noLootTable()
                    .pushReaction(PushReaction.BLOCK));
        }

        @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    }

    public static boolean isCell(BlockState state) {
        return state != null && (state.getBlock() instanceof StructureCell || state.getBlock() instanceof RunwayCell);
    }

    static List<AABB> cellBoxes(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.getBlock() instanceof RunwayCell) return RunwayCell.BOXES;
        var block = (StructureCell) state.getBlock();
        Layout selected = block.kind.layout(state);
        return selected.boxes.get(block.shapeId(state, level, pos));
    }

    private static Layout readLayout(String asset) {
        String path = "/assets/commandable_gunners/models/building/" + asset + ".collision";
        try (var in = new DataInputStream(java.util.Objects.requireNonNull(
                NatoBuildingCollision.class.getResourceAsStream(path), path))) {
            VoxelShape[] shapes = new VoxelShape[in.readUnsignedShort()];
            int partCount = in.readUnsignedShort();
            int count = in.readUnsignedShort();
            int frameCount = in.readUnsignedByte();
            List<List<AABB>> boxes = new ArrayList<>(shapes.length);
            boolean[] walls = new boolean[shapes.length];
            for (int i = 0; i < shapes.length; i++) {
                VoxelShape merged = Shapes.empty();
                int boxCount = in.readUnsignedByte();
                for (int j = 0; j < boxCount; j++) {
                    merged = Shapes.or(merged, Shapes.box(in.readUnsignedByte() / 64D, in.readUnsignedByte() / 64D,
                            in.readUnsignedByte() / 64D, in.readUnsignedByte() / 64D,
                            in.readUnsignedByte() / 64D, in.readUnsignedByte() / 64D));
                }
                shapes[i] = merged.optimize();
                List<AABB> local = List.copyOf(shapes[i].toAabbs());
                boxes.add(local);
                walls[i] = local.stream().anyMatch(b -> b.maxY > 0.6D && b.minY < 0.75D
                        && b.minX < 0.7D && b.maxX > 0.3D && b.minZ < 0.7D && b.maxZ > 0.3D);
            }
            int[][] frames = new int[partCount][frameCount];
            for (var row : frames) for (int i = 0; i < row.length; i++) {
                row[i] = in.readUnsignedShort();
                if (row[i] >= shapes.length) throw new IOException("Invalid collision frame");
            }
            Map<BlockPos, Integer> parts = new HashMap<>();
            List<BlockPos> offsets = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                BlockPos pos = new BlockPos(in.readByte(), in.readByte(), in.readByte());
                int id = in.readUnsignedShort();
                if (id >= partCount || parts.put(pos, id) != null) throw new IOException("Invalid collision cell: " + pos);
                offsets.add(pos);
            }
            if (frameCount < 1 || in.read() != -1) throw new IOException("Invalid collision data");
            return new Layout(shapes, List.copyOf(boxes), walls, frames, Map.copyOf(parts), List.copyOf(offsets));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read NATO building collision: " + path, ex);
        }
    }

    private record Layout(VoxelShape[] shapes, List<List<AABB>> boxes, boolean[] walls, int[][] frames,
                          Map<BlockPos, Integer> parts, List<BlockPos> offsets) {}

    private static final class StructureCell extends Block {
        // Block 的构造函数先创建方块状态，再执行子类构造函数体。
        private static final ThreadLocal<Kind> CONSTRUCTING = new ThreadLocal<>();
        private final Kind kind;

        StructureCell(Kind kind) {
            super(properties(kind));
            this.kind = kind;
            registerDefaultState(defaultBlockState().setValue(Kind.WARSAW, false));
            CONSTRUCTING.remove();
        }

        private static BlockBehaviour.Properties properties(Kind kind) {
            CONSTRUCTING.set(kind);
            var props = BlockBehaviour.Properties.of().strength(-1F, 3600000F).noOcclusion().noLootTable()
                    .pushReaction(PushReaction.BLOCK);
            return kind.layout.frames[0].length > 1 ? props.dynamicShape() : props;
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(CONSTRUCTING.get().part, Kind.WARSAW);
        }

        private int shapeId(BlockState state, BlockGetter level, BlockPos pos) {
            Kind type = kind == null ? CONSTRUCTING.get() : kind;
            Layout selected = type.layout(state);
            var frames = selected.frames[type.partIndex(state, selected)];
            if (frames.length == 1 || frames[0] == frames[frames.length - 1]) return frames[0];
            if (level instanceof net.minecraft.world.level.PathNavigationRegion region) {
                level = region.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4);
            }
            Level world = level instanceof Level l ? l : level instanceof net.minecraft.world.level.chunk.LevelChunk chunk ? chunk.getLevel() : null;
            if (world == null) return frames[0];
            if (type == Kind.FACTORY) return frames[NatoFactory.doorFrame(world, pos, frames.length)];
            if (type == Kind.AIRPORT) {
                // 主门在 z=7，副门在 z=1..6；仅活动门片查询所属机场，地面和屋顶不查实体。
                AABB anchors = new AABB(pos.offset(-18, -7, -7), pos.offset(24, 1, 0));
                for (var site : world.getEntitiesOfClass(cn.blockforge.generated.entity_walls.ArcheryRangeEntity.class, anchors)) {
                    if (anchors.contains(Vec3.atCenterOf(site.blockPosition())) && kind(site) == Kind.AIRPORT) {
                        return frames[NatoFactory.doorFrame(site, frames.length)];
                    }
                }
            }
            return frames[doorFrame(world.getGameTime(), frames.length)];
        }

        @Override public BlockPathTypes getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob) {
            Kind type = kind == null ? CONSTRUCTING.get() : kind;
            Layout selected = type.layout(state);
            return selected.walls[shapeId(state, mob == null ? level : mob.level(), pos)] ? BlockPathTypes.BLOCKED : null;
        }

        @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

        @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            Kind type = kind == null ? CONSTRUCTING.get() : kind;
            return type.layout(state).shapes[shapeId(state, level, pos)];
        }

        @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return getShape(state, level, pos, context);
        }
    }
}

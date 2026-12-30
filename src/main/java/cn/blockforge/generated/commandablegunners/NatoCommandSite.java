package cn.blockforge.generated.commandablegunners;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import cn.blockforge.generated.entity_walls.ModItems;
import cn.blockforge.generated.entity_walls.TownCenterEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 指挥所碰撞按方块分片，由服务器和客户端使用同一份形状。 */
public final class NatoCommandSite {
    private static final ResourceLocation TYPE = new ResourceLocation("entity_walls", "town_center");
    private static final Layout LAYOUT = readLayout("nato_command.collision");
    private static final Layout WARSAW_LAYOUT = readLayout("warsaw_command_post.collision");
    private static final Layout OLD_WARSAW_LAYOUT = readLayout("warsaw_command_post_v1.collision");
    private static final int WARSAW_PART_BASE = OLD_WARSAW_LAYOUT.shapes.length;
    private static final IntegerProperty PART = IntegerProperty.create("part", 0,
            Math.max(LAYOUT.shapes.length, WARSAW_LAYOUT.shapes.length + WARSAW_PART_BASE) - 1);
    private static final BooleanProperty WARSAW = BooleanProperty.create("warsaw");
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, GeneratedMod.MOD_ID);
    private static final RegistryObject<Block> STRUCTURE = BLOCKS.register("nato_command_structure", StructureCell::new);
    public static final BlockPos CHEST = new BlockPos(2, 0, 0);
    public static final String INSTALLED = "commandable_gunners_nato_command_layout";

    private NatoCommandSite() {}

    public interface LegacySite { void cg$upgradeNatoSite(); }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(NatoCommandSite::upgradeOnTick);
    }

    private static void upgradeOnTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide || !entity.isAlive() || !(entity instanceof LegacySite site) || !matches(entity)) return;
        if (!entity.getPersistentData().getBoolean(INSTALLED)) site.cg$upgradeNatoSite();
        else if (WarsawBuilding.isWarsaw(entity) && (entity.tickCount < 2 || entity.tickCount % 100 == 0)
                && !entity.getPersistentData().getBoolean(WarsawBuilding.COLLISION_VERSION)) {
            var previous = new java.util.LinkedHashSet<>(LAYOUT.offsets);
            previous.addAll(OLD_WARSAW_LAYOUT.offsets);
            WarsawBuilding.upgradeCollision(entity, previous, offsets(true), (offset, state) ->
                    state == stateAt(offset) || state == stateAt(offset, OLD_WARSAW_LAYOUT, true, 0),
                    offset -> stateAt(offset, true));
        }
        if (entity instanceof TownCenterEntity town && (entity.tickCount <= 2 || entity.tickCount % 100 == 0)) {
            ResourceStation.migrate(town); // 旧存档的箱格可能比指挥所实体晚加载。
        }
        NatoCommandReinforcements.tick(entity);
    }

    public static boolean matches(Entity entity) {
        return TYPE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    public static List<BlockPos> offsets() { return offsets(false); }
    public static List<BlockPos> offsets(boolean warsaw) { return (warsaw ? WARSAW_LAYOUT : LAYOUT).offsets; }

    public static boolean isCell(BlockState state) { return state.is(STRUCTURE.get()); }

    private static Layout layout(BlockState state) {
        if (!state.getValue(WARSAW)) return LAYOUT;
        return state.getValue(PART) < WARSAW_PART_BASE ? OLD_WARSAW_LAYOUT : WARSAW_LAYOUT;
    }

    private static int index(BlockState state, Layout layout) {
        int index = state.getValue(PART) - (layout == WARSAW_LAYOUT ? WARSAW_PART_BASE : 0);
        return index < layout.shapes.length ? index : 0;
    }

    static List<AABB> cellBoxes(BlockState state) {
        Layout selected = layout(state);
        return selected.boxes.get(index(state, selected));
    }

    public static BlockState stateAt(BlockPos offset) { return stateAt(offset, false); }
    public static BlockState stateAt(BlockPos offset, boolean warsaw) {
        return stateAt(offset, warsaw ? WARSAW_LAYOUT : LAYOUT, warsaw, warsaw ? WARSAW_PART_BASE : 0);
    }

    private static BlockState stateAt(BlockPos offset, Layout selected, boolean warsaw, int base) {
        Integer part = selected.parts.get(offset);
        return part == null ? null : STRUCTURE.get().defaultBlockState().setValue(PART, part + base).setValue(WARSAW, warsaw);
    }

    private static Layout readLayout(String asset) {
        String path = "/assets/commandable_gunners/models/building/" + asset;
        try (var in = new DataInputStream(java.util.Objects.requireNonNull(NatoCommandSite.class.getResourceAsStream(path), path))) {
            var shapes = new VoxelShape[in.readUnsignedShort()];
            var cellBoxes = new java.util.ArrayList<List<AABB>>(shapes.length);
            boolean[] walls = new boolean[shapes.length];
            int count = in.readUnsignedShort();
            for (int i = 0; i < shapes.length; i++) {
                VoxelShape merged = Shapes.empty();
                int boxes = in.readUnsignedByte();
                for (int j = 0; j < boxes; j++) {
                    merged = Shapes.or(merged, Shapes.box(in.readUnsignedByte()/64D, in.readUnsignedByte()/64D,
                            in.readUnsignedByte()/64D, in.readUnsignedByte()/64D,
                            in.readUnsignedByte()/64D, in.readUnsignedByte()/64D));
                }
                shapes[i] = merged.optimize();
                List<AABB> boxesAtCell = List.copyOf(shapes[i].toAabbs());
                cellBoxes.add(boxesAtCell);
                // 高墙挡住格心时，先告诉原版和编队寻路器这格不是空地。
                // 贴在格边的薄墙由步兵的实际体积检查处理，不把整格的通道封死。
                walls[i] = boxesAtCell.stream().anyMatch(b -> b.maxY > 0.6D && b.minY < 0.75D
                        && b.minX < 0.7D && b.maxX > 0.3D && b.minZ < 0.7D && b.maxZ > 0.3D);
            }
            var parts = new HashMap<BlockPos, Integer>();
            var offsets = new java.util.ArrayList<BlockPos>(count);
            for (int i = 0; i < count; i++) {
                var pos = new BlockPos(in.readByte(), in.readByte(), in.readByte());
                int id = in.readUnsignedShort();
                if (id >= shapes.length || parts.put(pos, id) != null) throw new IOException("Invalid collision cell: " + pos);
                offsets.add(pos);
            }
            if (in.read() != -1) throw new IOException("Extra collision data");
            return new Layout(shapes, List.copyOf(cellBoxes), walls, Map.copyOf(parts), List.copyOf(offsets));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read NATO command collision", ex);
        }
    }

    private record Layout(VoxelShape[] shapes, List<List<AABB>> boxes, boolean[] walls,
                          Map<BlockPos, Integer> parts, List<BlockPos> offsets) {}

    private static final class StructureCell extends Block {
        StructureCell() {
            super(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noOcclusion().noLootTable()
                    .pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(WARSAW, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PART, WARSAW);
        }

        @Override
        public BlockPathTypes getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob) {
            Layout selected = layout(state);
            return selected.walls[index(state, selected)] ? BlockPathTypes.BLOCKED : null;
        }

        @Override
        public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            var held = player.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator()
                    || held.getItem() instanceof BlockItem || held.is(ModItems.WALL_REPAIR_KIT.get())) return InteractionResult.PASS;
            for (var site : level.getEntitiesOfClass(TownCenterEntity.class, new AABB(pos).inflate(1.0),
                    town -> town.isAlive() && matches(town) && town.ownsStructureBlock(pos))) {
                if (level.isClientSide) return InteractionResult.SUCCESS;
                if (ResourceStation.open(site, player)) return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }

        @Override
        public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            Layout selected = layout(state);
            return selected.shapes[index(state, selected)];
        }

        @Override
        public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            Layout selected = layout(state);
            return selected.shapes[index(state, selected)];
        }
    }
}

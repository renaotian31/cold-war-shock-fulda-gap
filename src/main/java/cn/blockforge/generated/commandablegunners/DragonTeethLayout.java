package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.commandablegunners.BarbedWireLine.Cell;
import cn.blockforge.generated.commandablegunners.BarbedWireLine.Plan;
import cn.blockforge.generated.commandablegunners.BarbedWireLine.Problem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 双端从同一条轴向中心线生成交错点，不由客户端上传施工点。 */
public final class DragonTeethLayout {
    public static final String LANG = "gui.commandable_gunners.dragon_teeth.";
    public static final int GAP = 2, DEFAULT_ROWS = 3, MAX_ROWS = 5, POINTS = 1;
    private static final int STRIDE = GAP + 1, ROW_STRIDE = 2;
    private static final ResourceLocation ID = new ResourceLocation("superbwarfare", "dragon_teeth");

    private DragonTeethLayout() {}

    private static Block block() { return ForgeRegistries.BLOCKS.containsKey(ID) ? ForgeRegistries.BLOCKS.getValue(ID) : null; }
    public static Item item() { return ForgeRegistries.ITEMS.containsKey(ID) ? ForgeRegistries.ITEMS.getValue(ID) : null; }

    // SBW 龙牙没有朝向属性；干地使用原生默认状态，不添加自定义方块状态。
    public static BlockState state() {
        var block = block();
        return block == null ? null : block.defaultBlockState();
    }

    public static Plan plan(Level level, List<BlockPos> anchors, int rows) {
        return plan(level, anchors, rows, List.of());
    }

    public static Plan plan(Level level, List<BlockPos> anchors, int rows, List<UUID> crew) {
        // 只有本次选中的工兵能在开工后自行让位。实际放置时仍检查所有实体。
        var moving = Set.copyOf(crew);
        if (rows < 1 || rows > MAX_ROWS || rows % 2 == 0 || anchors.isEmpty() || anchors.size() > 2)
            return new Plan(List.of(), List.of(), Problem.AIM);
        var a = anchors.get(0);
        var b = anchors.get(anchors.size() - 1);
        if (!level.isInWorldBounds(a) || !level.isInWorldBounds(b)) return new Plan(List.of(), List.of(), Problem.UNLOADED);
        int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), dy = b.getY() - a.getY();
        if (dx != 0 && dz != 0) return new Plan(List.of(), List.of(), Problem.AIM);
        int length = Math.abs(dx) + Math.abs(dz);
        Problem overall = length >= BarbedWireLine.LIMIT ? Problem.LONG : Math.abs(dy) > length ? Problem.HEIGHT : Problem.OK;
        var state = state();
        if (state == null) overall = Problem.MISSING;
        Direction along = dx != 0 ? dx > 0 ? Direction.EAST : Direction.WEST
                : dz < 0 ? Direction.NORTH : dz > 0 ? Direction.SOUTH : Direction.EAST;
        var across = along.getClockWise();
        var cells = new ArrayList<Cell>();
        for (int i = 0; i <= Math.min(length, BarbedWireLine.LIMIT - 1); i++) {
            int y = length == 0 ? a.getY() : a.getY() + (int)Math.round((double)dy * i / length);
            var anchor = new BlockPos(a.getX(), y, a.getZ()).relative(along, i);
            for (int row = -rows / 2; row <= rows / 2; row++) {
                if (i % STRIDE != Math.floorMod(row, 2)) continue;
                cells.add(new Cell(anchor.relative(across, row * ROW_STRIDE), null, along));
            }
        }
        var bounds = new Plan(cells, List.of(), overall).bounds();
        var houses = SandbagWall.buildings(level, bounds);
        var problems = cells.stream().map(c -> {
            var bad = terrain(level, c.pos(), state);
            if (bad != Problem.OK) return bad;
            return houses.stream().anyMatch(h -> h.intersects(clearance(c.pos()))) || occupied(level, c.pos(), moving)
                    ? Problem.BLOCKED : Problem.OK;
        }).toList();
        return new Plan(List.copyOf(cells), problems, overall);
    }

    static Problem terrain(Level level, BlockPos pos, BlockState state) {
        if (!SandbagWall.loaded(level, pos.above()) || !level.getWorldBorder().isWithinBounds(pos)) return Problem.UNLOADED;
        var basic = BarbedWireLine.terrain(level, pos);
        if (basic != Problem.OK) return basic;
        if (!level.isEmptyBlock(pos.above())) return Problem.BLOCKED;
        if (state == null) return Problem.MISSING;
        return state.canSurvive(level, pos) ? Problem.OK : Problem.FLOATING;
    }

    static AABB clearance(BlockPos pos) { return new AABB(pos, pos.offset(1, 2, 1)); }

    static boolean occupied(Level level, BlockPos pos) {
        return occupied(level, pos, Set.of());
    }

    private static boolean occupied(Level level, BlockPos pos, Set<UUID> moving) {
        return !level.getEntities((Entity)null, clearance(pos), e -> e.isAlive() && !e.isSpectator()
                && (e.blocksBuilding || e instanceof LivingEntity)
                && !(e instanceof EngineerUnit && moving.contains(e.getUUID()))).isEmpty();
    }
}

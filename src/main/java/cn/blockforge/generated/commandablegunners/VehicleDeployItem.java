package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 只在服务端生成载具；失败时不消耗物品。 */
final class VehicleDeployItem extends Item {
    private static final String PACKED_VEHICLE = "PackedVehicle";
    private static final String PACKED_TYPE = "PackedVehicleType";
    private final ResourceLocation target;
    private final boolean warsaw;
    @Nullable private final NatoJet jet;

    VehicleDeployItem(ResourceLocation target, boolean warsaw) {
        super(new Properties().stacksTo(1));
        this.target = target;
        this.warsaw = warsaw;
        this.jet = NatoJet.forType(target);
    }

    boolean isAvailable() {
        return VehicleDeployItems.type(target) != null;
    }

    ItemStack pack(VehicleEntity vehicle) {
        var state = vehicle.saveWithoutId(new CompoundTag());
        // 重新部署时使用新位置和新实体身份，留下车辆自身的状态。
        for (String key : List.of("UUID", "Passengers", "Leash", "Pos", "Rotation", "Motion", "FallDistance", "OnGround")) {
            state.remove(key);
        }
        ItemStack stack = new ItemStack(this);
        stack.addTagElement(PACKED_VEHICLE, state);
        var type = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        if (type != null) stack.getOrCreateTag().putString(PACKED_TYPE, type.toString());
        return stack;
    }

    private static void restore(VehicleEntity vehicle, CompoundTag snapshot, Vec3 pos, float yaw) {
        CompoundTag state = snapshot.copy();
        // 物品只决定出厂车况，不能指定实体类型、身份或乘员。
        for (String key : List.of("id", "UUID", "Passengers", "Leash")) state.remove(key);
        var position = new ListTag();
        position.add(DoubleTag.valueOf(pos.x));
        position.add(DoubleTag.valueOf(pos.y));
        position.add(DoubleTag.valueOf(pos.z));
        var rotation = new ListTag();
        rotation.add(FloatTag.valueOf(yaw));
        rotation.add(FloatTag.valueOf(0));
        state.put("Pos", position);
        state.put("Rotation", rotation);
        state.remove("Motion");
        vehicle.load(state);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (isPacked(stack)) {
            String key = canRestore(stack) ? "message.commandable_gunners.vehicle_pack.saved"
                    : "message.commandable_gunners.vehicle_pack.warsaw_upgrade";
            tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
        if (jet != null && isAvailable()) {
            tooltip.add(Component.translatable("message.commandable_gunners.deploy_jet").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("message.commandable_gunners.pack_jet").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable(isAvailable() ? "message.commandable_gunners.deploy_hint"
                    : "message.commandable_gunners.deploy_missing", target.getNamespace()).withStyle(ChatFormatting.GRAY));
        }
    }

    private static boolean isPacked(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(PACKED_VEHICLE, Tag.TAG_COMPOUND);
    }

    private boolean canRestore(ItemStack stack) {
        if (!isPacked(stack)) return false;
        // 这批车的旧箱子没有车型字段，而且座位、弹药槽等与新版不一定兼容。
        if (GeneratedMod.MOD_ID.equals(target.getNamespace())
                && (WarsawGroundVehicles.forPath(target.getPath()) != null
                    || ReplacementVehicles.forPath(target.getPath()) != null)) {
            return target.toString().equals(stack.getTag().getString(PACKED_TYPE));
        }
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || player.isSpectator()) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        var type = VehicleDeployItems.type(target);
        if (type == null) return fail(player, "message.commandable_gunners.deploy_missing", target.getNamespace());
        BlockPos ground = context.getClickedPos();
        ItemStack stack = context.getItemInHand();
        if (context.getClickedFace() != Direction.UP || !server.mayInteract(player, ground)
                || !player.mayUseItemAt(ground.above(), Direction.UP, stack)) {
            return fail(player, "message.commandable_gunners.deploy_space");
        }
        if (!server.hasChunkAt(ground) || !server.getWorldBorder().isWithinBounds(ground)) {
            return placementFailed(player, VehiclePlacement.Problem.BOUNDARY);
        }
        double x = ground.getX() + 0.5;
        double z = ground.getZ() + 0.5;
        double surface = VehiclePlacement.surfaceAt(server, ground, x, z);
        if (!Double.isFinite(surface)) return placementFailed(player, VehiclePlacement.Problem.GROUND);
        float yaw = player.getYRot();
        Vec3 pos = new Vec3(x, surface, z);
        if (jet != null) {
            // 以点击处为机尾；机身中心同样必须有权限、地面支撑，之后仍检查整架飞机。
            Vec3 center = pos.add(Vec3.directionFromRotation(0, yaw).scale(jet.tailOffset));
            BlockPos runway = BlockPos.containing(center.x, ground.getY(), center.z);
            if (!server.hasChunkAt(runway) || !server.getWorldBorder().isWithinBounds(runway)) {
                return placementFailed(player, VehiclePlacement.Problem.BOUNDARY);
            }
            if (!server.mayInteract(player, runway) || !player.mayUseItemAt(runway.above(), Direction.UP, stack)) {
                return fail(player, "message.commandable_gunners.deploy_space");
            }
            pos = new Vec3(runway.getX() + .5, surface, runway.getZ() + .5);
            if (VehiclePlacement.surfaceAt(server, runway, pos.x, pos.z) != surface) {
                return placementFailed(player, VehiclePlacement.Problem.GROUND);
            }
        }
        if (!(type.create(server) instanceof VehicleEntity vehicle)) {
            return placementFailed(player, VehiclePlacement.Problem.TYPE);
        }
        boolean packed = isPacked(stack);
        boolean restored = canRestore(stack);
        if (restored) restore(vehicle, stack.getTag().getCompound(PACKED_VEHICLE), pos, yaw);
        AABB area = VehiclePlacement.position(vehicle, pos, yaw);
        var problem = VehiclePlacement.obstruction(server, null, vehicle, area, false);
        if (problem != null) return placementFailed(player, problem);
        applyFactionAppearance(vehicle);
        if (!restored) VehicleCrew.markDirectDeployment(vehicle, player, warsaw);
        if (!server.addFreshEntity(vehicle)) return placementFailed(player, VehiclePlacement.Problem.SPAWN);
        if (packed || !player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResult.CONSUME;
    }

    static void applyFactionAppearance(VehicleEntity vehicle) {
        if (vehicle instanceof NatoVehicleCrates.Appearance appearance) {
            appearance.commandableGunners$setBradleyPaint(true);
        }
    }

    static AABB placementBounds(VehicleEntity vehicle) {
        vehicle.updateOBB();
        AABB vanilla = vehicle.getBoundingBox();
        double minX = vanilla.minX, minY = vanilla.minY, minZ = vanilla.minZ;
        double maxX = vanilla.maxX, maxY = vanilla.maxY, maxZ = vanilla.maxZ;
        for (var box : vehicle.getOBBs()) {
            for (var p : box.getVertices()) {
                minX = Math.min(minX, p.x); minY = Math.min(minY, p.y); minZ = Math.min(minZ, p.z);
                maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y); maxZ = Math.max(maxZ, p.z);
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static InteractionResult placementFailed(Player player, VehiclePlacement.Problem problem) {
        return fail(player, "message.commandable_gunners.vehicle_placement.failed", Component.translatable(problem.key));
    }

    private static InteractionResult fail(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(ChatFormatting.RED), true);
        return InteractionResult.FAIL;
    }
}

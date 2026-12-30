package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.*;
import cn.blockforge.generated.entity_walls.GarrisonRoster;
import cn.blockforge.generated.entity_walls.client.LordRemoteClient;
import cn.blockforge.generated.entity_walls.client.RtsBuildClientEvents;
import cn.blockforge.generated.entity_walls.client.VanillaBuildPlacement;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.compat.OriginalFreecamCompat;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.config.keys.HywInputRouter;
import ydmsama.hundred_years_war.client.freecam.formation.FormationDragHandler;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.freecam.util.FreeCamera;
import ydmsama.hundred_years_war.client.utils.ClientRelationHelper;
import ydmsama.hundred_years_war.client.utils.CommandPickSanitizer;
import ydmsama.hundred_years_war.main.utils.RelationSystem;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.*;

@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class CoverClient {
    private static final InputConstants.Key RIGHT = InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    private static ClientLevel world;
    private static List<CommandableGunner> units = List.of();
    private static CoverLayout.Aim aim, calculatedAim;
    private static Vec3 cursor, calculatedCursor;
    private static CoverLayout.Plan plan;
    private static RayKey ray;
    private static long tick, pickedAt = -1, checkedAt = -1;
    private static long poseSeed;
    private static boolean claimed, entityUnderCursor;
    private static VehicleEntity vehicleUnderCursor;

    private record RayKey(double x, double y, Vec3 camera, float yaw, float pitch, int width, int height, int fov) {}

    private CoverClient() {}

    private static boolean enabled(Minecraft mc) {
        return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator() && mc.level != null
                && Freecam.isEnabled() && !Freecam.isPlayerControlEnabled() && !Freecam.isCameraControlActive()
                && !TacticalPanel.hasBlockingInterface(mc) && !OriginalFreecamCompat.isPendingMouseChoice()
                && LordRemoteClient.controlledLord() == null && !RouteOverlay.recording() && !TrenchClient.blocksCover()
                && !RtsBuildClientEvents.isPlacementActive() && !VanillaBuildPlacement.isActive()
                && !RtsBuildClientEvents.skillAimRotationActive && (EngineerBuildBar.unit() == null || EngineerBuildBar.page() == EngineerBuildBar.Page.CHOICE)
                && !FormationDragHandler.isDragging() && !VehicleArrows.active() && !HotKeyManager.isQueueMode() && !HotKeyManager.isPatrolMode()
                && !Screen.hasControlDown() && !Screen.hasShiftDown() && !Screen.hasAltDown()
                && !HotKeyManager.hasBuildingFocus() && "".equals(HotKeyManager.getCurrentActive())
                && HywInputRouter.matches(HotKeyManager.getMoveCommandKey(), RIGHT) && !Freecam.isCameraControlInput(RIGHT)
                && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_MIDDLE) != GLFW.GLFW_PRESS
                && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS
                && (mc.options.hideGui || !TacticalPanel.active(mc)
                    || TacticalPanel.mouseY(mc) < TacticalPanel.panelTop(mc.getWindow().getGuiScaledHeight()) - 16);
    }

    private static List<CommandableGunner> selection(Minecraft mc) {
        var picked = SelectionHandler.getInstance().getSelectedEntities();
        if (picked.isEmpty()) return List.of();
        var result = new ArrayList<CommandableGunner>(Math.min(picked.size(), CoverLayout.MAX_UNITS));
        var seen = new HashSet<UUID>();
        for (var e : picked) {
            if (!(e instanceof CommandableGunner unit) || unit.level() != mc.level || !CoverOrders.infantry(unit)
                    || TrenchClient.deploying(unit) || GarrisonRoster.isParkedClient(unit.getUUID())) return List.of();
            if (seen.add(unit.getUUID())) result.add(unit);
            if (result.size() > CoverLayout.MAX_UNITS) return List.of();
        }
        result.sort(Comparator.comparingInt(Entity::getId));
        return List.copyOf(result);
    }

    private static void clearAim() {
        aim = calculatedAim = null;
        plan = null;
        ray = null;
        entityUnderCursor = false;
        vehicleUnderCursor = null;
    }

    private static RayKey rayKey(Minecraft mc, FreeCamera camera) {
        return new RayKey(mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), camera.position(), camera.getYRot(), camera.getXRot(),
                mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight(), mc.options.fov().get());
    }

    private static CoverLayout.Aim pickAim(Minecraft mc, FreeCamera camera) {
        var hit = CommandPickSanitizer.sanitizeCommandHitResult(camera.camPick(200, 0, true, false), 200);
        var entityHit = camera.camPickIgnorePuppetIncludingNonLiving(200, 0);
        entityUnderCursor = entityHit instanceof EntityHitResult;
        vehicleUnderCursor = null;
        Vec3 from = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 direction = SelectionHandler.getInstance().screenToWorld(mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), mc);
        Vec3 end = hit != null && hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : from.add(direction.scale(200));
        var relations = ClientRelationHelper.getInstance();
        var vehicle = VehicleCover.pick(mc.level, from, end,
                v -> relations.getRelationWithPlayer(v) != RelationSystem.RelationType.HOSTILE
                        && v.getPassengers().stream().noneMatch(p -> relations.getRelationWithPlayer(p) == RelationSystem.RelationType.HOSTILE));
        if (vehicle != null && (!(entityHit instanceof EntityHitResult other) || other.getEntity() == vehicle.vehicle()
                || other.getEntity().getVehicle() == vehicle.vehicle()
                || from.distanceToSqr(vehicle.location()) < from.distanceToSqr(other.getLocation()))) {
            entityUnderCursor = false;
            vehicleUnderCursor = vehicle.vehicle();
            cursor = vehicle.location();
            return vehicle.aim();
        }
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return null;
        var loc = SableEntityRotationCompat.projectCommandPositionToWorld(mc.level, block.getLocation());
        var dir = block.getDirection();
        BlockPos pos = loc.distanceToSqr(block.getLocation()) < 1e-6 ? block.getBlockPos() : BlockPos.containing(
                loc.add(-dir.getStepX() * .022, -dir.getStepY() * .022, -dir.getStepZ() * .022));
        cursor = new Vec3(pos.getX() + (loc.x < pos.getX() + .5 ? .25 : .75), pos.getY(),
                pos.getZ() + (loc.z < pos.getZ() + .5 ? .25 : .75));
        double dx = loc.x - pos.getX() - .5, dz = loc.z - pos.getZ() - .5;
        boolean top = dir.getAxis().isVertical();
        return new CoverLayout.Aim(pos, dir,
                top && (Math.abs(dx) < .025 ? camera.getX() >= pos.getX() + .5 : dx > 0),
                top && (Math.abs(dz) < .025 ? camera.getZ() >= pos.getZ() + .5 : dz > 0));
    }

    private static void refresh(Minecraft mc) {
        if (mc.level != world) {
            world = mc.level;
            units = List.of(); clearAim();
        }
        if (!enabled(mc)) { clearAim(); return; }
        var selected = selection(mc);
        if (!units.equals(selected)) {
            units = selected; clearAim();
        }
        var camera = Freecam.getFreeCamera();
        if (units.isEmpty() || camera == null) { clearAim(); return; }
        var key = rayKey(mc, camera);
        boolean newRay = tick != pickedAt || !Objects.equals(ray, key);
        boolean wasEntityUnderCursor = entityUnderCursor;
        if (newRay) {
            ray = key; pickedAt = tick;
            entityUnderCursor = false;
            aim = pickAim(mc, camera);
        }
        if (aim == null) { calculatedAim = null; plan = null; return; }
        var cfg = CoverConfig.get();
        if (!sameStrip(cfg) || newRay && plan == null && wasEntityUnderCursor
                || tick - checkedAt >= Math.min(10, cfg.interval())) {
            calculatedAim = aim; calculatedCursor = cursor; checkedAt = tick;
            var line = vehicleUnderCursor == null ? CoverLayout.findLine(mc.level, aim, cfg)
                    : VehicleCover.line(vehicleUnderCursor, aim.face(), cfg);
            if (line == null || entityUnderCursor) { plan = null; return; }
            var relations = ClientRelationHelper.getInstance();
            var enemy = vehicleUnderCursor == null ? CoverLayout.threat(mc.level, aim.block(),
                    e -> relations.getRelationWithPlayer(e) == RelationSystem.RelationType.HOSTILE) : null;
            var reserved = new ArrayList<AABB>();
            var nearby = AABB.ofSize(line.center(), 2 * (cfg.range() + cfg.length() + 5), 2 * (cfg.range() + 6),
                    2 * (cfg.range() + cfg.length() + 5));
            var selectedSet = new HashSet<>(units);
            for (var other : mc.level.getEntitiesOfClass(CommandableGunner.class, nearby, u -> u.isAlive() && !selectedSet.contains(u))) {
                var space = other.reservedCoverSpace();
                if (space != null) reserved.add(space);
            }
            // 连续悬停时即使定期复测掩体，也保留每个墙角原先的随机选择。
            if (plan == null) poseSeed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
            plan = CoverLayout.plan(mc.level, line, enemy, cursor, units, cfg, poseSeed,
                    box -> reserved.stream().anyMatch(box::intersects));
        }
    }

    private static boolean sameStrip(CoverConfig.Settings cfg) {
        if (aim.vehicle() != null || calculatedAim != null && calculatedAim.vehicle() != null) return aim.equals(calculatedAim);
        if (plan != null && !cursor.equals(calculatedCursor) && (plan.slots().stream().anyMatch(p -> p.slot().fixedSight())
                || plan.line().samples().stream().anyMatch(s -> s.bottomGap() || Math.abs(s.height() - 1.5) < 1e-4))) return false;
        if (aim.equals(calculatedAim)) return true;
        if (plan == null || calculatedAim == null) return false;
        var line = plan.line();
        // 只有全员都在主墙前排时，沿墙移动鼠标才不影响附近五格的搜索结果。
        return plan.slots().stream().allMatch(p -> p.line() == line && p.slot().row() == 0)
                && line.to() - line.from() < cfg.length() && aim.face() == calculatedAim.face() && line.contains(aim.block())
                && (line.alongX() ? aim.south() == calculatedAim.south() : aim.east() == calculatedAim.east());
    }

    public static boolean mouse(Minecraft mc, int action) {
        if (action == GLFW.GLFW_RELEASE) {
            if (!claimed) return false;
            claimed = false;
            // 即使期间移开鼠标、换选区或打开了界面，也绝不能把松开变成第二条命令。
            FormationDragHandler.cancel();
            HywInputRouter.trackPhysicalEvent(RIGHT, action);
            HywInputRouter.clear(HotKeyManager.getMoveCommandKey());
            return true;
        }
        if (action != GLFW.GLFW_PRESS) return false;
        claimed = false;
        if (plan == null || entityUnderCursor || mc.level != world || !enabled(mc)) return false;
        // 使用最后实际绘出的整份方案，不在按键时重新投射、排序或按方块中心生成目标。
        claimed = true;
        FormationDragHandler.cancel();
        HywInputRouter.consumePhysicalClick(HotKeyManager.getMoveCommandKey());
        HywInputRouter.clear(HotKeyManager.getMoveCommandKey());
        if (!units.equals(selection(mc))) {
            clearAim();
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("选中的士兵已变化，请按新蓝标重新下令"), true);
        } else if (plan.usable()) {
            CoverOrders.send(calculatedAim, units, plan);
            // 只清除这次有站位的士兵原来的绿色终点，不影响未分配到站位的人。
            var selection = SelectionHandler.getInstance();
            for (var placement : plan.slots()) if (placement.valid()) selection.clearAllTargetPos(placement.unit());
            // 下一次下令重新选姿，已发送的站位不再重抽。
            clearAim();
        } else {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("掩体站位不可达，请换一段掩体"), true);
        }
        return true;
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.END) tick++;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        refresh(Minecraft.getInstance());
        if (plan != null && !entityUnderCursor) CoverPreviewRenderer.draw(event, plan);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        claimed = false; world = null; units = List.of(); clearAim();
    }
}

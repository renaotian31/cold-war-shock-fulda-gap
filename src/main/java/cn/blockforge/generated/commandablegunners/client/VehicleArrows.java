package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.VehicleFormation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;
import ydmsama.hundred_years_war.client.freecam.Freecam;
import ydmsama.hundred_years_war.client.freecam.config.keys.HotKeyManager;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.utils.CommandPickSanitizer;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.BlockTargetingHelper;
import ydmsama.hundred_years_war.main.utils.SableEntityRotationCompat;

import java.util.List;
import java.util.Set;

/** 按住移动键锁定落点，鼠标在地面上的拖动只改变停车朝向。 */
public final class VehicleArrows {
    private static final long HOLD_NANOS = 240_000_000L;
    private static ClientLevel world;
    private static BlockPos anchor;
    private static Vec3 start;
    private static long pressedAt;
    private static Set<Entity> selected = Set.of();
    private static List<BaseCombatEntity> drivers = List.of();
    private static List<BaseCombatEntity> units = List.of();
    private static VehicleFormation preview, layoutCommand;
    private static VehicleFormation.Layout layout;
    private static long layoutTick;
    private static int usableSlots = -1, usableFoot, totalFoot;

    private VehicleArrows() {}

    public static boolean begin() {
        clear();
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || TacticalPanel.hasBlockingInterface(mc)
                || !Freecam.isEnabled() || Freecam.isPlayerControlEnabled() || Freecam.isCameraControlActive()
                || HotKeyManager.hasBuildingFocus() || HotKeyManager.isPatrolMode() || !rightDown(mc)) return false;
        var selection = Set.copyOf(SelectionHandler.getInstance().getSelectedEntities());
        var groundDrivers = selection.stream().filter(VehicleFormation::groundDriver)
                .map(BaseCombatEntity.class::cast).toList();
        if (groundDrivers.isEmpty()) return false;
        var hit = ground();
        if (hit == null) return false;
        BlockPos point = BlockTargetingHelper.resolveCommandTargetPos(mc.level, hit);
        if (point == null || !mc.level.hasChunkAt(point) || !mc.level.isInWorldBounds(point)
                || !mc.level.getWorldBorder().isWithinBounds(point)) return false;
        world = mc.level;
        anchor = point;
        start = hit.getLocation();
        selected = selection;
        drivers = groundDrivers;
        units = selection.stream().filter(BaseCombatEntity.class::isInstance).map(BaseCombatEntity.class::cast).toList();
        pressedAt = System.nanoTime();
        return true;
    }

    public static boolean active() { return anchor != null; }

    public static void clear() {
        anchor = null;
        world = null;
        start = null;
        preview = layoutCommand = null;
        layout = null;
        usableSlots = -1;
        selected = Set.of();
        drivers = units = List.of();
    }

    private static BlockHitResult ground() {
        var camera = Freecam.getFreeCamera();
        if (camera == null) return null;
        var hit = CommandPickSanitizer.sanitizeCommandHitResult(camera.camPick(200, 0, true, false), 200);
        return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block : null;
    }

    private static boolean valid(Minecraft mc) {
        return active() && mc.level == world && mc.player != null && mc.player.isAlive()
                && Freecam.isEnabled() && !Freecam.isPlayerControlEnabled() && !Freecam.isCameraControlActive()
                && !TacticalPanel.hasBlockingInterface(mc) && !HotKeyManager.hasBuildingFocus() && !HotKeyManager.isPatrolMode()
                && "".equals(HotKeyManager.getCurrentActive())
                && selected.equals(Set.copyOf(SelectionHandler.getInstance().getSelectedEntities()))
                && drivers.stream().allMatch(VehicleFormation::groundDriver);
    }

    private static boolean rightDown(Minecraft mc) {
        return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    private static boolean held() { return active() && System.nanoTime() - pressedAt >= HOLD_NANOS; }

    private static VehicleFormation command() {
        boolean queue = HotKeyManager.isQueueMode();
        var hit = ground();
        Vec3 offset = hit == null ? Vec3.ZERO : SableEntityRotationCompat.projectCommandPositionToWorld(world, hit.getLocation())
                .subtract(SableEntityRotationCompat.projectCommandPositionToWorld(world, start));
        float yaw = offset.horizontalDistanceSqr() >= 0.09 ? SableEntityRotationCompat.horizontalDirectionToYaw(offset)
                : preview != null ? preview.yaw() : VehicleFormation.defaultYaw(drivers, world, anchor, queue);
        return new VehicleFormation(anchor, yaw, queue);
    }

    public static boolean finish() {
        try {
            if (preview == null && !held()) return false; // 轻点交回原移动或跟随指令。
            if (!valid(Minecraft.getInstance())) return true;
            var order = preview == null ? command() : preview;
            var selection = SelectionHandler.getInstance();
            SelectionHandler.ClearAllRendering();
            order.send();
            selection.awaitCommandMarkers(selection.getSelectedEntities());
            selection.flushMarkerChanges();
            return true;
        } finally {
            clear();
        }
    }

    static void renderGround(RenderLevelStageEvent event) {
        usableSlots = -1;
        var mc = Minecraft.getInstance();
        if (!valid(mc) || !rightDown(mc)) {
            clear();
            return;
        }
        if (!held() || mc.options.hideGui) return;
        preview = command();
        long now = world.getGameTime();
        if (!preview.equals(layoutCommand) || now != layoutTick) {
            layoutCommand = preview;
            layoutTick = now;
            layout = VehicleFormation.layout(units, world, anchor, preview.yaw(), preview.queue());
        }
        var slots = layout.slots();
        usableSlots = slots.size();
        if (!slots.isEmpty()) GroundArrowRenderer.draw(event, world,
                slots.values().stream().map(VehicleFormation.Slot::marker).toList(), preview.yaw());
        totalFoot = layout.infantry().size();
        usableFoot = (int) layout.infantry().values().stream().filter(VehicleFormation.FootSlot::usable).count();
        if (totalFoot != 0) CoverPreviewRenderer.drawMixed(event, world, layout.infantry(), preview.yaw());
    }

    static void draw(GuiGraphics gui) {
        if (usableSlots < 0) return;
        var text = usableSlots < drivers.size()
                ? Component.translatable("message.commandable_gunners.formation.no_ground", drivers.size() - usableSlots)
                : totalFoot > 0 ? Component.translatable("message.commandable_gunners.formation.mixed", usableSlots, usableFoot, totalFoot)
                : Component.translatable("message.commandable_gunners.formation.hud", drivers.size(), VehicleFormation.SPACING);
        var font = Minecraft.getInstance().font;
        int right = gui.guiWidth() / 2, top = RouteOverlay.recording() ? 28 : 8;
        int width = font.width(text);
        int left = right - width / 2 - 6;
        TacticalPanel.background(gui, left, top, width + 12, 16);
        gui.renderOutline(left, top, width + 12, 16, TacticalPanel.BORDER);
        gui.drawString(font, text, left + 6, top + 4, TacticalPanel.TEXT, false);
    }
}

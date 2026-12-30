package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.NatoBuildingProgress;
import cn.blockforge.generated.commandablegunners.ResourceGenerator;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.RtsFaction;
import net.minecraft.network.chat.Component;
import cn.blockforge.generated.commandablegunners.WarsawBuildingItem;
import java.util.LinkedHashSet;
import cn.blockforge.generated.entity_walls.CapitalFaction;
import cn.blockforge.generated.entity_walls.FactionProgress;
import cn.blockforge.generated.entity_walls.RtsBuildEntry;
import cn.blockforge.generated.entity_walls.WallItem;
import cn.blockforge.generated.entity_walls.client.BuildMaterialsClient;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** 只过滤建造入口，不改变阵营编号、存档或已建建筑的管理菜单。 */
public final class NatoBuildOptions {
    private static final EnumSet<CapitalFaction> HIDDEN = EnumSet.of(CapitalFaction.ENGLAND,
            CapitalFaction.FRANCE, CapitalFaction.LYEN, CapitalFaction.UNDEAD);
    private static final EnumSet<RtsBuildEntry> EXCLUSIVE = EnumSet.noneOf(RtsBuildEntry.class);
    private static final RtsBuildEntry[] ALL = RtsBuildEntry.values();
    private static final int[] SLOTS = new int[CapitalFaction.values().length];

    static {
        int next = 0;
        for (CapitalFaction faction : CapitalFaction.values()) {
            if (!HIDDEN.contains(faction)) SLOTS[faction.ordinal()] = next++;
        }
        for (RtsBuildEntry entry : ALL) {
            var owners = FactionProgress.ownersOf(entry);
            if (entry.name().startsWith("RESEARCH_CENTER_") || !owners.isEmpty() && HIDDEN.containsAll(owners)) EXCLUSIVE.add(entry);
        }
    }

    private NatoBuildOptions() {}

    public static List<CapitalFaction> capitals(List<CapitalFaction> choices) {
        return choices.stream().filter(faction -> !HIDDEN.contains(faction)).toList();
    }

    public static List<RtsBuildEntry> buildings(RtsBuildEntry.Category category, List<RtsBuildEntry> entries) {
        var visible = new LinkedHashSet<RtsBuildEntry>();
        for (var entry : entries) if (entry != RtsBuildEntry.SIEGE_WORKSHOP && !EXCLUSIVE.contains(entry)) visible.add(entry);
        boolean creative = creative();
        RtsFaction choice = RtsFactionClient.choice();
        if (category == RtsBuildEntry.Category.PRODUCTION) {
            int mask = BuildMaterialsClient.factionMask();
            boolean canStart = !FactionProgress.hasCapitalBuilt(mask) && !FactionProgress.foundationPlaced(mask);
            for (var entry : RtsBuildEntry.inCategory(category)) {
                if (EXCLUSIVE.contains(entry) || RtsFaction.buildingSide(entry) == RtsFaction.NONE) continue;
                if (entry.isTownCenter()) {
                    if (creative || canStart) visible.add(entry);
                    else visible.remove(entry);
                } else if (creative || FactionProgress.hasCapitalBuilt(mask)) visible.add(entry);
            }
        }
        if (!creative) visible.removeIf(entry -> !RtsFaction.allows(choice, entry));
        return List.copyOf(visible);
    }

    private static boolean creative() {
        var player = Minecraft.getInstance().player;
        return player != null && player.isCreative();
    }

    private static int missing(RtsBuildEntry entry) {
        if (creative()) return 0;
        int required = NatoBuildingProgress.required(entry);
        int side = NatoBuildingProgress.forSide(required, WarsawBuildingItem.isMenuEntry(entry));
        return NatoBuildingProgress.locked(side, BuildMaterialsClient.factionMask()) ? required : 0;
    }

    private static boolean powerLocked(RtsBuildEntry entry, RtsCapacity.Status capacity) {
        return capacity != null && capacity.full()
                && entry.item() instanceof WallItem item && RtsCapacity.consumesPower(item);
    }

    private static boolean missingGeneratorPower(RtsBuildEntry entry, RtsCapacity.Status capacity) {
        return ResourceGenerator.entry(entry) && (capacity == null || !capacity.hasPower(RtsFaction.buildingSide(entry)));
    }

    public static boolean preventPlacement(RtsBuildEntry entry) {
        if (NatoBuildingProgress.airportConstructionLocked(entry)) {
            var player = Minecraft.getInstance().player;
            if (player != null) player.displayClientMessage(NatoBuildingProgress.airportConstructionNotice(), true);
            return true;
        }
        if (EXCLUSIVE.contains(entry)) return true;
        if (!creative() && !RtsFaction.allows(RtsFactionClient.choice(), entry)) {
            var player = Minecraft.getInstance().player;
            if (player != null) player.displayClientMessage(Component.translatable(RtsFactionClient.choice() == RtsFaction.NONE
                    ? "message.commandable_gunners.faction.choose_first" : "message.commandable_gunners.faction.other_side"), true);
            return true;
        }
        var player = Minecraft.getInstance().player;
        var capacity = RtsFactionClient.capacity();
        if (missingGeneratorPower(entry, capacity)) {
            if (player != null) player.displayClientMessage(ResourceGenerator.powerNotice(RtsFaction.buildingSide(entry)), true);
            return true;
        }
        if (powerLocked(entry, capacity)) {
            if (player != null) player.displayClientMessage(capacity.notice(), true);
            return true;
        }
        int required = missing(entry);
        if (required == 0) return false;
        if (player != null) player.displayClientMessage(
                NatoBuildingProgress.notice(required, WarsawBuildingItem.isMenuEntry(entry)), true);
        BuildMaterialsClient.requestRefresh();
        return true;
    }

    public static void drawIcon(GuiGraphics gui, ItemStack stack, int x, int y) {
        var capacity = RtsFactionClient.capacity();
        for (var entry : ALL) {
            if (!stack.is(entry.item()) || (!NatoBuildingProgress.airportConstructionLocked(entry)
                    && missing(entry) == 0 && !missingGeneratorPower(entry, capacity) && !powerLocked(entry, capacity))) continue;
            // 仅调暗图标本身，不影响透明背景、价格或下一格。
            float[] color = RenderSystem.getShaderColor();
            float r = color[0], g = color[1], b = color[2], a = color[3];
            gui.setColor(r * 0.32F, g * 0.32F, b * 0.32F, a);
            try {
                gui.renderItem(stack, x, y);
            } finally {
                gui.setColor(r, g, b, a);
            }
            return;
        }
        gui.renderItem(stack, x, y);
    }

    public static int slot(int ordinal) {
        return SLOTS[ordinal];
    }
}

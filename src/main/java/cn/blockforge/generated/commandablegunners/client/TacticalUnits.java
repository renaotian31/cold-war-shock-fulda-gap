package cn.blockforge.generated.commandablegunners.client;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import ydmsama.hundred_years_war.client.freecam.selection.SelectionHandler;
import ydmsama.hundred_years_war.client.network.ClientPacketHandler;
import ydmsama.hundred_years_war.client.utils.ClientRelationHelper;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.RelationSystem.RelationType;

import java.util.*;

/** 图标、列表和百年战争使用同一份选择，不另存一份下令名单。 */
final class TacticalUnits {
    enum Symbol {
        WILD(0xffe7e3b2), PLAYER(0xffffcc67), ALLY(0xff8ef2a1), HOSTILE(0xffff7066),
        VEHICLE(0xffc4b3ff), SELF(0xffffdd72), UNIT(0xff58e8ff);
        final int color;
        Symbol(int color) { this.color = color; }
    }
    private static final int INK = 0xff091720;
    private final SelectionHandler selection = SelectionHandler.getInstance();
    private final List<Entity> contacts = new ArrayList<>();
    private final Map<Entity, Symbol> symbols = new HashMap<>();
    final List<BaseCombatEntity> roster = new ArrayList<>();
    final Set<Entity> selected = new LinkedHashSet<>();

    static boolean controlled(Entity e) {
        if (!(e instanceof BaseCombatEntity unit) || !unit.isAlive() || unit.isRemoved()
                || unit.isArmyRecallFrozen() || !SelectionHandler.getInstance().hasControl(unit)) return false;
        // SelectionSystem 按自由镜头周围各轴 200 格查询，平移地图不移动实际选兵中心。
        var center = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return e.getBoundingBox().intersects(center.x - 200, center.y - 200, center.z - 200,
                center.x + 200, center.y + 200, center.z + 200);
    }

    private Symbol classify(Entity e) {
        if (e == Minecraft.getInstance().player) return Symbol.SELF;
        if (controlled(e)) return Symbol.UNIT;
        if (e instanceof VehicleEntity) return Symbol.VEHICLE;
        if (e instanceof BaseCombatEntity || e instanceof Player) {
            var relation = ClientRelationHelper.getInstance().getRelationWithPlayer(e);
            if (relation == RelationType.HOSTILE) return Symbol.HOSTILE;
            if (relation == RelationType.FRIENDLY || relation == RelationType.CONTROL) return Symbol.ALLY;
        }
        if (e instanceof Player) return Symbol.PLAYER;
        return e instanceof Enemy ? Symbol.HOSTILE : Symbol.WILD;
    }

    void refresh(ClientLevel world) {
        contacts.clear();
        symbols.clear();
        roster.clear();
        for (var e : world.entitiesForRendering()) {
            if (!(e instanceof LivingEntity || e instanceof VehicleEntity) || !e.isAlive() || e.isSpectator()
                    || e instanceof ArmorStand || e instanceof VehicleEntity hull && hull.isWreck()) continue;
            var symbol = classify(e);
            if (symbol == Symbol.UNIT) roster.add((BaseCombatEntity)e);
            contacts.add(e);
            symbols.put(e, symbol);
        }
        roster.sort(Comparator.comparingInt(Entity::getId));
        contacts.sort(Comparator.comparing(symbols::get));
        selected.clear();
        for (var e : selection.getSelectedEntities()) if (symbols.get(e) == Symbol.UNIT) selected.add(e);
    }

    void choose(Collection<? extends Entity> group, boolean additive, boolean toggle) {
        if (!additive) selected.clear();
        for (Entity e : group) {
            if (!controlled(e)) continue;
            if (additive && toggle && selected.contains(e)) selected.remove(e);
            else selected.add(e);
        }
        sync();
    }

    void sync() {
        selected.removeIf(e -> !controlled(e));
        selection.getSelectedBlockEntities().clear();
        selection.setSelectedEntities(new ArrayList<>(selected));
        ClientPacketHandler.sendSelectionPacket(selected.stream().map(Entity::getUUID).toList());
    }

    Entity nearest(TacticalTerrain map, double mx, double my, boolean onlyUnits) {
        Entity closest = null;
        double distance = 49;
        for (var e : onlyUnits ? roster : contacts) {
            if (!e.isAlive()) continue;
            double dx = map.x(e.getX()) - mx, dy = map.y(e.getZ()) - my;
            double d = dx * dx + dy * dy;
            if (d <= distance) { distance = d; closest = e; }
        }
        return closest;
    }

    void box(TacticalTerrain map, double x0, double y0, double x1, double y1, boolean additive) {
        choose(roster.stream().filter(e -> {
            int x = map.x(e.getX()), y = map.y(e.getZ());
            return x >= Math.min(x0, x1) && x <= Math.max(x0, x1) && y >= Math.min(y0, y1) && y <= Math.max(y0, y1);
        }).toList(), additive, false);
    }

    void draw(GuiGraphics g, TacticalTerrain map, Entity hovered) {
        for (var e : contacts) {
            if (selected.contains(e) || e == hovered) continue;
            drawOne(g, map, e, false);
        }
        for (Entity e : selected) if (e != hovered) drawOne(g, map, e, true);
        if (hovered != null && symbols.containsKey(hovered)) drawOne(g, map, hovered, true);
    }

    private void drawOne(GuiGraphics g, TacticalTerrain map, Entity e, boolean highlight) {
        int x = map.x(e.getX()), y = map.y(e.getZ());
        if (x < -8 || y < -8 || x > map.width + 8 || y > map.height + 8 || !e.isAlive()) return;
        Symbol type = symbols.get(e);
        if (highlight) {
            g.renderOutline(x - 6, y - 6, 13, 13, INK);
            g.renderOutline(x - 5, y - 5, 11, 11, selected.contains(e) ? 0xffffffff : type.color);
            if (e instanceof LivingEntity living) bar(g, living, x - 6, y - 10, 13, 3);
        }
        if (map.zoom < 1.6 && !highlight && type != Symbol.SELF) {
            g.fill(x - 2, y - 2, x + 3, y + 3, INK);
            g.fill(x - 1, y - 1, x + 2, y + 2, type.color);
        } else icon(g, type, x, y);
    }

    static void icon(GuiGraphics g, Symbol type, int x, int y) {
        int c = type.color;
        switch (type) {
            case UNIT, ALLY -> {
                g.fill(x - 4, y - 4, x + 5, y + 5, INK);
                g.fill(x - 3, y - 3, x + 4, y + 4, c);
                for (int i = -2; i <= 2; i++) g.fill(x + i, y - 2 + Math.abs(i), x + i + 1, y + Math.abs(i), INK);
            }
            case HOSTILE -> {
                for (int i = -4; i <= 4; i++) {
                    int w = 4 - Math.abs(i);
                    g.fill(x - w, y + i, x + w + 1, y + i + 1, INK);
                    if (w > 0) g.fill(x - w + 1, y + i, x + w, y + i + 1, c);
                }
            }
            case SELF, PLAYER -> {
                for (int i = 0; i <= 8; i++) {
                    int w = i / 2;
                    g.fill(x - w, y - 4 + i, x + w + 1, y - 3 + i, INK);
                    if (w > 0 && i < 8) g.fill(x - w + 1, y - 4 + i, x + w, y - 3 + i, c);
                }
            }
            case VEHICLE -> {
                g.fill(x - 5, y - 3, x + 6, y + 4, INK);
                g.renderOutline(x - 4, y - 2, 9, 5, c);
                g.fill(x - 1, y - 1, x + 2, y + 2, c);
            }
            case WILD -> {
                g.fill(x - 3, y - 2, x + 4, y + 3, INK);
                g.fill(x - 2, y - 3, x + 3, y + 4, INK);
                g.fill(x - 2, y - 1, x + 3, y + 2, c);
                g.fill(x - 1, y - 2, x + 2, y + 3, c);
            }
        }
    }

    static void bar(GuiGraphics g, LivingEntity unit, int x, int y, int w, int h) {
        float ratio = Mth.clamp(unit.getHealth() / Math.max(1, unit.getMaxHealth()), 0, 1);
        int color = ratio > .6 ? 0xff73e6a1 : ratio > .3 ? 0xffffc65a : 0xffff6864;
        g.fill(x, y, x + w, y + h, 0xff06121a);
        g.fill(x + 1, y + 1, x + 1 + Mth.ceil((w - 2) * ratio), y + h - 1, color);
    }

    static String health(LivingEntity unit) {
        return Mth.ceil(unit.getHealth()) + "/" + Mth.ceil(unit.getMaxHealth());
    }
}

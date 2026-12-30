package cn.blockforge.generated.commandablegunners;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import java.util.UUID;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.utils.ServerRelationHelper;

import java.util.List;

/** 不借用潜行键或游泳标记，避免触发离座、游泳和百年战争的停止指令。 */
@Mod.EventBusSubscriber(modid = GeneratedMod.MOD_ID)
public final class UnitStance {
    public static final byte STAND = 0, CROUCH = 1, CRAWL = 2;
    // 3–6 是 CoverLean 的侧探姿势；正面射孔沿用普通蹲姿，不横移视点。
    static final byte SLIT_CROUCH = 7;
    static final float CRAWL_EYE = .42F, CROUCH_EYE = 1.33F;
    private static final UUID LOW_SPEED = UUID.fromString("09c5dc3a-d216-443b-b9c1-d4c33cbd5db1");
    private final EntityDataAccessor<Byte> key;
    private byte active;
    private float previous, blend;
    private int leanSide;
    private float previousLean, lean;

    // 侧倾只控制上半身；尺寸、移速、腿部动画仍按站或蹲计算。
    public static byte base(byte posture) {
        if (posture == SLIT_CROUCH || CoverLean.crouched(posture)) return CROUCH;
        return CoverLean.sign(posture) == 0 ? posture : STAND;
    }

    public static float leanAngle(Entity unit, float partial) {
        UnitStance stance = state(unit);
        if (stance == null || !unit.isAlive() || unit.isPassenger() || unit.isInWater()) return 0;
        float t = Mth.lerp(Mth.clamp(partial, 0, 1), stance.previousLean, stance.lean);
        float amount = t * Math.abs(t) * (3 - 2 * Math.abs(t));
        return CoverLean.angle(amount, Math.min(1, animation(unit, partial)));
    }

    boolean leaning() { return leanSide != 0; }
    boolean extended() { return leaning() && lean == leanSide; }

    // 每个单位独立记录。一个完整的左右交替周期前进 12 个模型像素。
    public static final float CRAWL_CYCLE_BLOCKS = 12F / 16F;
    private float crawlCycleStart, crawlCycleDelta;
    private float previousCrawlWeight, crawlWeight;

    UnitStance(EntityDataAccessor<Byte> key) { this.key = key; }

    private static UnitStance state(Entity e) {
        if (e instanceof CommandableGunner gunner) return gunner.stance;
        if (e instanceof VehicleDriver driver) return driver.stance;
        return null;
    }

    public static byte of(Entity e) {
        UnitStance state = state(e);
        return state == null ? STAND : state.active;
    }

    public static float animation(Entity e, float partial) {
        UnitStance state = state(e);
        return state == null ? 0 : Mth.lerp(Mth.clamp(partial, 0, 1), state.previous, state.blend);
    }

    // 在原版完成本刻移动后取样，和画面中实体位置的插值使用同一对端点。
    void afterMovement(LivingEntity unit) {
        if (!unit.level().isClientSide) return;
        if (!usesCrawlPose(unit)) {
            crawlCycleStart = crawlCycleDelta = previousCrawlWeight = crawlWeight = 0;
            return;
        }
        double dx = unit.getX() - unit.xOld;
        double dz = unit.getZ() - unit.zOld;
        double distance = Math.sqrt(dx * dx + dz * dz);
        // 忽略原地抖动和瞬移；上台阶时的高度变化不算步程。
        boolean moving = distance > .0005 && distance < .5;
        float yaw = unit.yBodyRot * Mth.DEG_TO_RAD;
        boolean backwards = dz * Mth.cos(yaw) - dx * Mth.sin(yaw) < -.5 * distance;
        crawlCycleStart = Mth.frac(crawlCycleStart + crawlCycleDelta);
        crawlCycleDelta = moving ? (float)(backwards ? -distance : distance) / CRAWL_CYCLE_BLOCKS : 0;
        // 停下立即停止换手，短暂收回中位；慢爬不缩短每次伸手的距离。
        previousCrawlWeight = crawlWeight;
        crawlWeight = Mth.approach(crawlWeight, moving ? 1F : 0F, .34F);
    }

    public static float crawlCycle(Entity unit, float partial) {
        UnitStance state = state(unit);
        return Mth.frac(state.crawlCycleStart + partial * state.crawlCycleDelta);
    }

    public static float crawlWeight(Entity unit, float partial) {
        UnitStance state = state(unit);
        return Mth.lerp(partial, state.previousCrawlWeight, state.crawlWeight);
    }

    // 同一个游戏刻内，模型、躯干整体旋转和手持层必须始终由同一套动画接管。
    public static boolean usesCrawlPose(LivingEntity unit) {
        UnitStance state = state(unit);
        return state != null && (state.previous > CROUCH || state.blend > CROUCH)
                && unit.isAlive() && !unit.isPassenger() && !unit.isSleeping() && !unit.isInWater();
    }

    static void cycle(ServerPlayer player, List<BaseCombatEntity> units) {
        byte next = -1;
        boolean blocked = false;
        for (var unit : units) {
            UnitStance stance = state(unit);
            if (stance == null || !unit.isAlive() || unit.level() != player.level() || unit.isPassenger()
                    || unit.isArmyRecallFrozen() || !ServerRelationHelper.hasControlOver(player, unit)) continue;
            if (next == -1) next = (byte)((base(unit.getEntityData().get(stance.key)) + 1) % 3);
            if (unit instanceof CommandableGunner gunner) gunner.coverStandPending = false;
            if (!stance.change(unit, next)) blocked = true;
        }
        String name = blocked ? "no_space" : switch (next) {
            case STAND -> "stand";
            case CROUCH -> "crouch";
            case CRAWL -> "crawl";
            default -> "route.select";
        };
        player.displayClientMessage(Component.translatable("message.commandable_gunners." + name), true);
    }

    static void standToRun(BaseCombatEntity unit) {
        UnitStance stance = state(unit);
        if (stance != null && stance.active != STAND) stance.change(unit, STAND);
    }

    boolean change(BaseCombatEntity unit, byte next) {
        if (base(next) < active) {
            float height = base(next) == STAND ? unit.getDimensions(Pose.STANDING).height : 1.6F;
            var box = unit.getBoundingBox();
            if (!unit.level().noCollision(unit, box.expandTowards(0, Math.max(0, height - box.getYsize()), 0)))
                return false;
        }
        unit.getEntityData().set(key, next);
        updateSize(unit);
        return true;
    }

    private void updateSize(BaseCombatEntity unit) {
        byte target = unit.isPassenger() || unit.isInWater() || unit.onClimbable() || unit.isSleeping()
                ? STAND : unit.getEntityData().get(key);
        leanSide = CoverLean.sign(target);
        target = base(target);
        if (target != active) {
            active = target;
            unit.refreshDimensions();
            if (!unit.level().isClientSide) {
                var speed = unit.getAttribute(Attributes.MOVEMENT_SPEED);
                if (speed != null) {
                    speed.removeModifier(LOW_SPEED);
                    if (target != STAND) speed.addTransientModifier(new AttributeModifier(LOW_SPEED,
                            "Soldier stance", target == CRAWL ? -.60 : -.32, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
        }
    }

    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof BaseCombatEntity unit)) return;
        var stance = state(unit);
        if (stance == null || !unit.isAlive()) return;
        stance.updateSize(unit);
        stance.previous = stance.blend;
        stance.blend = Mth.approach(stance.blend, stance.active, .18F);
        stance.previousLean = stance.lean;
        boolean settled = stance.leaning() && stance.blend == stance.active && unit instanceof CommandableGunner gunner
                && gunner.atCoverDestination();
        stance.lean = Mth.approach(stance.lean, settled ? stance.leanSide : 0, .20F);
    }

    @SubscribeEvent public static void size(EntityEvent.Size event) {
        byte stance = of(event.getEntity());
        if (stance == STAND || event.getPose() != Pose.STANDING) return;
        var old = event.getNewSize();
        float height = Math.min(old.height, stance == CRAWL ? .70F : 1.60F);
        event.setNewSize(EntityDimensions.scalable(old.width, height), false);
        event.setNewEyeHeight(Math.min(height * .9F, stance == CRAWL ? CRAWL_EYE : CROUCH_EYE));
    }
}

package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.commandablegunners.BarracksRoster;
import cn.blockforge.generated.commandablegunners.HelipadBindings;
import cn.blockforge.generated.commandablegunners.HelipadRoster;
import cn.blockforge.generated.commandablegunners.FacilityUpgrade;
import cn.blockforge.generated.commandablegunners.WarsawBuilding;
import cn.blockforge.generated.commandablegunners.NatoAirport;
import cn.blockforge.generated.commandablegunners.NatoBarracks;
import cn.blockforge.generated.commandablegunners.NatoBuildingCollision;
import cn.blockforge.generated.commandablegunners.NatoFactory;
import cn.blockforge.generated.commandablegunners.NatoFactoryRoster;
import cn.blockforge.generated.commandablegunners.RtsCapacity;
import cn.blockforge.generated.commandablegunners.RtsResearch;
import cn.blockforge.generated.entity_walls.LyenHeroEvents;
import cn.blockforge.generated.entity_walls.SharedWorkQueue;
import cn.blockforge.generated.entity_walls.UnitProduction;
import cn.blockforge.generated.entity_walls.UnitProductionQueue;
import cn.blockforge.generated.entity_walls.WallConfig;
import cn.blockforge.generated.entity_walls.WallEntity;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 沿用原队列的扣费和取消；兵营有几个空缺就最多并行几单，最多三单。 */
@Mixin(value = UnitProductionQueue.class, remap = false)
abstract class NatoBarracksQueueMixin {
    @Shadow @Final private WallEntity building;
    @Shadow @Final private Deque<UnitProduction> pending;
    @Shadow @Final private Deque<Integer> pendingJobIds;
    @Shadow private UnitProduction current;
    @Shadow private int currentJobId;
    @Shadow private int remainingTicks;
    @Shadow private boolean dirty;
    @Shadow private boolean spawn(UnitProduction entry, int retries) { throw new AssertionError(); }
    @Shadow private int durationTicksFor(UnitProduction entry) { throw new AssertionError(); }

    @Unique private static final String cg$tag = "CGTraining";
    @Unique private Map<Integer, Integer> cg$times;
    @Unique private int cg$clock;
    @Unique private int cg$lane;
    @Unique private int cg$limit = NatoBarracks.CAPACITY;

    @Unique private static int cg$availableLanes(int vacancies) {
        // 满员时保留队首的进度和图标，tick 会冻结倒计时。
        return Math.max(1, Math.min(NatoBarracks.CAPACITY, vacancies));
    }

    // 只在队列变动或存档时结算时间。进度跟随订单号，取消一个兵不会重置另外两个。
    @Unique private void cg$settle() {
        if (cg$times == null) return;
        if (WallConfig.isFrozenTicks(cg$clock) && !WallConfig.isFrozenTicks(remainingTicks)) {
            cg$times.clear();
        } else {
            int elapsed = Math.max(0, cg$clock - remainingTicks);
            for (var entry : cg$times.entrySet()) entry.setValue(Math.max(0, entry.getValue() - elapsed));
        }
        cg$clock = remainingTicks;
    }

    @Unique private void cg$rebuild() {
        if (current == null) {
            cg$times = null;
            return;
        }
        Map<Integer, Integer> slots = new LinkedHashMap<>();
        int ticks = cg$time(currentJobId, current);
        slots.put(currentJobId, ticks);
        var ids = pendingJobIds.iterator();
        var units = pending.iterator();
        while (slots.size() < cg$limit && ids.hasNext() && units.hasNext()) {
            int id = ids.next();
            // 已完工但暂时无法放置的兵优先重试，不带上下一批还没训练的订单。
            if (ticks == 0 && (cg$times == null || !cg$times.containsKey(id))) break;
            int time = cg$time(id, units.next());
            slots.put(id, time);
            ticks = Math.max(ticks, time);
        }
        cg$times = slots;
        remainingTicks = cg$clock = ticks == 0 ? 20 : ticks;
        dirty = true;
    }

    @Unique private int cg$time(int id, UnitProduction unit) {
        Integer old = cg$times == null ? null : cg$times.get(id);
        return old == null ? durationTicksFor(unit) : old;
    }

    // 只有通过该设施菜单校验的升级订单不需要实体类型。自动基地不能代替玩家升级。
    @Redirect(method = "requestEnqueue(Lnet/minecraft/server/level/ServerPlayer;ILjava/lang/String;)Lcn/blockforge/generated/entity_walls/UnitProductionQueue$Result;",
            at = @At(value = "INVOKE", target = "Ljava/util/Optional;isEmpty()Z"))
    private boolean cg$needsEntity(java.util.Optional<?> type) {
        return !RtsResearch.isCenter(building) && FacilityUpgrade.order(building) == null && type.isEmpty();
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/LyenHeroEvents;rollAfterSpawn(Lcn/blockforge/generated/entity_walls/WallEntity;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void cg$afterDelivery(WallEntity site, ServerLevel level) {
        if (!FacilityUpgrade.isEntry(current) && RtsResearch.levelOf(current) == 0) LyenHeroEvents.rollAfterSpawn(site, level);
    }

    @Inject(method = "startNext", at = @At("HEAD"))
    private void cg$beforeNext(CallbackInfo ci) { cg$settle(); }

    @Inject(method = "startNext", at = @At("RETURN"))
    private void cg$afterNext(CallbackInfo ci) {
        if (NatoBuildingCollision.isNatoBarracks(building)) {
            cg$limit = cg$availableLanes(RtsCapacity.vacancies(building));
            cg$rebuild();
        }
    }

    @Inject(method = "enqueuePaid", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProductionQueue;syncIfDue()V"))
    private void cg$addSlot(UnitProduction unit, CallbackInfoReturnable<UnitProductionQueue.Result> cir) {
        int tech = RtsResearch.levelOf(unit);
        if (tech > 0) RtsCapacity.startResearch(building, tech);
        if (cg$times != null && pending.size() < cg$limit) {
            cg$settle();
            cg$rebuild();
        }
    }

    @Inject(method = "removeOne", at = @At("RETURN"))
    private void cg$cancelSlot(UnitProduction unit, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        if (RtsResearch.levelOf(unit) > 0) RtsCapacity.cancelResearch(building);
        if (cg$times != null) {
            cg$settle();
            cg$rebuild();
        }
    }

    @Inject(method = "rescaleCurrent", at = @At("HEAD"))
    private void cg$beforeSpeedChange(CallbackInfo ci) { cg$settle(); }

    @Inject(method = "rescaleCurrent", at = @At("RETURN"))
    private void cg$afterSpeedChange(CallbackInfo ci) {
        if (cg$times == null || cg$clock <= 0 || remainingTicks == cg$clock) return;
        for (var entry : cg$times.entrySet()) {
            if (entry.getValue() > 0) entry.setValue(Math.max(1,
                    (int)Math.round((double)entry.getValue() * remainingTicks / cg$clock)));
        }
        cg$clock = remainingTicks;
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void cg$save(CallbackInfoReturnable<CompoundTag> cir) {
        if (cg$times == null) return;
        cg$settle();
        CompoundTag slots = new CompoundTag();
        for (var entry : cg$times.entrySet()) slots.putInt(entry.getKey().toString(), entry.getValue());
        cir.getReturnValue().put(cg$tag, slots);
    }

    @ModifyArg(method = "load", index = 0, at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProductionQueue;decode(Ljava/lang/String;)Lcn/blockforge/generated/entity_walls/UnitProduction;"))
    private String cg$migrateOrder(String key) {
        return WarsawBuilding.isWarsaw(building) && NatoBuildingCollision.isNatoBarracks(building)
                ? BarracksRoster.warsawOrder(key) : key;
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void cg$load(CompoundTag tag, CallbackInfo ci) {
        if (!NatoBuildingCollision.isNatoBarracks(building) || current == null) return;
        // 读档时只恢复这批已有进度的订单，不把等待补员的后续订单带入训练。
        cg$times = new LinkedHashMap<>();
        cg$times.put(currentJobId, remainingTicks);
        CompoundTag slots = tag.getCompound(cg$tag);
        for (String key : slots.getAllKeys()) {
            try { cg$times.put(Integer.parseInt(key), Math.max(0, slots.getInt(key))); }
            catch (NumberFormatException ignored) { }
        }
        cg$limit = Math.min(NatoBarracks.CAPACITY, cg$times.size());
        cg$rebuild();
    }

    @Redirect(method = "writeSync", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProductionQueue;durationTicksFor(Lcn/blockforge/generated/entity_walls/UnitProduction;)I"))
    private int cg$batchDuration(UnitProductionQueue queue, UnitProduction first) {
        int total = durationTicksFor(first);
        if (cg$times != null) {
            int extra = cg$times.size() - 1;
            for (UnitProduction unit : pending) {
                if (extra-- <= 0) break;
                total = Math.max(total, durationTicksFor(unit));
            }
        }
        return total;
    }

    // 原队列只有一处进度门槛；缺设施或科技时，已有订单暂停，保留进度。
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/SharedWorkQueue;canProgress(Ljava/lang/String;Ljava/lang/String;I)Z"))
    private boolean cg$canProgressProduction(String stream, String job, int id) {
        int vacancies = RtsCapacity.vacancies(building);
        if (vacancies == 0 || HelipadBindings.occupied(building) || RtsCapacity.pilotFacilityMissing(building, current)
                || NatoFactoryRoster.lockHint(building, current) != null || HelipadRoster.lockHint(building, current) != null
                || NatoAirport.lockHint(building, current) != null
                || (RtsCapacity.controlsVehicle(building, current) && RtsCapacity.vehicleLocked(building))) {
            SharedWorkQueue.endJob(stream, job);
            return false; // 原队列同步暂停标记，不扣减时间，也不丢订单。
        }
        int limit = cg$availableLanes(vacancies);
        if (cg$times != null && cg$limit != limit) {
            cg$settle();
            cg$limit = limit;
            cg$rebuild();
        }
        return SharedWorkQueue.canProgress(stream, job, id);
    }

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitProductionQueue;syncIfDue()V"))
    private void cg$unfreeze(CallbackInfo ci) {
        if (cg$times != null && WallConfig.isFrozenTicks(cg$clock) && !WallConfig.isFrozenTicks(remainingTicks)) {
            cg$times = null;
            cg$rebuild();
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/RuralPopulation;allows(Lcn/blockforge/generated/entity_walls/WallEntity;Lcn/blockforge/generated/entity_walls/UnitProduction;Z)Z"))
    private void cg$trained(CallbackInfo ci) { cg$settle(); }

    @Inject(method = "spawn", at = @At("HEAD"), cancellable = true)
    private void cg$checkRooms(UnitProduction unit, int retries, CallbackInfoReturnable<Boolean> cir) {
        // 包括生产补投和同一刻出场的后一名，逐个确认空位和飞行员所需设施。
        if (RtsCapacity.vacancies(building) == 0 || RtsCapacity.pilotFacilityMissing(building, unit)) {
            cir.setReturnValue(false);
            return;
        }
        if (cg$lane != 0 || cg$times == null || remainingTicks > 0) return;
        for (int lane = 0; lane < cg$times.size(); lane++) {
            if (!NatoBarracks.free(building, lane)) {
                cir.setReturnValue(false);
                return;
            }
        }
    }

    // 只有第一名确实加入世界后才会走到第二处 startNext。成功一名才移除对应订单。
    @Inject(method = "tick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcn/blockforge/generated/entity_walls/UnitProductionQueue;startNext()V"))
    private void cg$finishBatch(CallbackInfo ci) {
        if (cg$times == null || !(building.level() instanceof ServerLevel level)) return;
        try {
            for (cg$lane = 1; cg$lane < cg$times.size() && !pending.isEmpty(); cg$lane++) {
                UnitProduction unit = pending.peek();
                if (!cg$times.containsKey(pendingJobIds.peek()) || !spawn(unit, 2)) break;
                pending.remove();
                pendingJobIds.remove();
                LyenHeroEvents.rollAfterSpawn(building, level);
            }
        } finally {
            cg$lane = 0;
        }
    }

    @Redirect(method = "spawn", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcn/blockforge/generated/entity_walls/WallEntity;spawnPosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 cg$trainingRoom(WallEntity site) {
        return NatoBuildingCollision.isNatoBarracks(site) ? NatoBarracks.spawn(site, cg$lane) : site.spawnPosition();
    }

    @Redirect(method = "spawn", at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitRallyGoal;setTarget(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/core/BlockPos;Z)V"))
    private void cg$depart(Mob mob, BlockPos rally, boolean hold) {
        if (NatoBarracks.depart(mob, rally) || NatoFactory.depart(building, mob, rally, hold)) return;
        cn.blockforge.generated.entity_walls.UnitRallyGoal.setTarget(mob, rally, hold);
    }

    @ModifyArg(method = "spawn", index = 1, at = @At(value = "INVOKE",
            target = "Lcn/blockforge/generated/entity_walls/UnitBirthPipeline;commit(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Ljava/lang/String;Ljava/util/UUID;ILcn/blockforge/generated/entity_walls/ProductionBirthGuard$Recovery;)Lnet/minecraft/world/entity/Entity;"))
    private Entity cg$markSource(Entity unit) {
        return RtsCapacity.markTrainee(building, unit);
    }

    @Mixin(targets = "cn.blockforge.generated.entity_walls.UnitBirthPipeline", remap = false)
    abstract static class Birth {
        @Inject(method = "commit", at = @At("RETURN"))
        private static void cg$recordBirth(CallbackInfoReturnable<Entity> cir) {
            RtsCapacity.registerTrainee(cir.getReturnValue());
        }
    }
}

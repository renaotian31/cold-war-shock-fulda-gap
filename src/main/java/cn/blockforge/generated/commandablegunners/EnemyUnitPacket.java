package cn.blockforge.generated.commandablegunners;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;
import ydmsama.hundred_years_war.main.entity.utils.AttackStrategy;
import ydmsama.hundred_years_war.main.utils.SpecialRelationSubjects;

import java.util.function.Supplier;

public record EnemyUnitPacket(int entityId) {
    private static final String VERSION = "18";
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GeneratedMod.MOD_ID, "unit_actions"), () -> VERSION, VERSION::equals, VERSION::equals);

    static void register() {
        CHANNEL.messageBuilder(EnemyUnitPacket.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((packet, buf) -> buf.writeVarInt(packet.entityId()))
                .decoder(EnemyUnitPacket::decode).consumerMainThread(EnemyUnitPacket::handle).add();
        TurretPosePacket.register(CHANNEL);
        VehicleAttackCommandPacket.register(CHANNEL);
        RtsOrders.register(CHANNEL);
        VehicleFormation.register(CHANNEL);
        RoutePreview.register(CHANNEL);
        RtsFactionData.register(CHANNEL);
        RtsCapacity.register(CHANNEL);
        TrenchPacket.register(CHANNEL);
        SandbagWallPacket.register(CHANNEL);
        BarbedWirePacket.register(CHANNEL);
    }

    private static EnemyUnitPacket decode(FriendlyByteBuf buf) { return new EnemyUnitPacket(buf.readVarInt()); }

    public static boolean supports(Entity entity) {
        return entity instanceof CommandableGunner || entity instanceof VehicleDriver;
    }

    public static void send(Entity entity) { CHANNEL.sendToServer(new EnemyUnitPacket(entity.getId())); }

    private static void handle(EnemyUnitPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player == null || !player.isCreative() || !player.isAlive() || !player.getMainHandItem().isEmpty()) return;
        Entity entity = player.level().getEntity(packet.entityId());
        if (!supports(entity) || !(entity instanceof BaseCombatEntity unit) || !unit.isAlive()
                || unit.isArmyRecallFrozen() || SpecialRelationSubjects.isHostile(unit.getOwnerUUID())) return;
        var hit = ProjectileUtil.getHitResultOnViewVector(player, e -> e.isPickable() && !e.isSpectator(), 6.0D);
        if (!(hit instanceof EntityHitResult entityHit) || entityHit.getEntity() != unit) return;

        unit.clearCommandedGoals();
        unit.clearFollowTargets();
        unit.stopActiveMovementIntent();
        unit.clearFormationGroup();
        unit.setCommandHold(false);
        unit.setFormationHold(false);
        unit.setHolding(false);
        unit.setForceAttackTarget(false);
        unit.setForceMoveOnly(false);
        unit.setHywTarget(null);
        unit.setTarget(null);
        unit.m_30586_(SpecialRelationSubjects.HOSTILE);
        unit.setHomePosition(unit.blockPosition());
        unit.setAttackStrategy(AttackStrategy.DEFAULT);
        player.displayClientMessage(Component.translatable("message.commandable_gunners.enemy_unit", unit.getDisplayName()), true);
    }
}

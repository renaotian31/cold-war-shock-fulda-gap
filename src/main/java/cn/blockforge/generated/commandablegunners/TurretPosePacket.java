package cn.blockforge.generated.commandablegunners;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import ydmsama.hundred_years_war.main.entity.entities.BaseCombatEntity;

/** 空炮手位不会执行卓越前线的乘员瞄准动画，直接同步服务端实际炮管角度。 */
record TurretPosePacket(int vehicleId, int driverId, boolean turret, boolean station,
                        float yaw, float pitch, float gunYaw, float gunPitch) {
    static void register(SimpleChannel channel) {
        channel.messageBuilder(TurretPosePacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TurretPosePacket::encode).decoder(TurretPosePacket::decode)
                .consumerMainThread((packet, context) -> Client.apply(packet)).add();
    }

    static void send(VehicleEntity vehicle, BaseCombatEntity driver, boolean turret, boolean station) {
        if (!turret && !station) return;
        EnemyUnitPacket.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> vehicle),
                new TurretPosePacket(vehicle.getId(), driver.getId(), turret, station,
                        vehicle.getTurretYRot(), vehicle.getTurretXRot(), vehicle.getGunYRot(), vehicle.getGunXRot()));
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(vehicleId).writeVarInt(driverId);
        buf.writeBoolean(turret).writeBoolean(station);
        buf.writeFloat(yaw).writeFloat(pitch).writeFloat(gunYaw).writeFloat(gunPitch);
    }

    private static TurretPosePacket decode(FriendlyByteBuf buf) {
        return new TurretPosePacket(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    private static final class Client {
        static void apply(TurretPosePacket packet) {
            var level = Minecraft.getInstance().level;
            if (level == null || !(level.getEntity(packet.vehicleId) instanceof VehicleEntity vehicle)
                    || !(level.getEntity(packet.driverId) instanceof BaseCombatEntity driver) || driver.getVehicle() != vehicle) return;
            if (packet.turret && available(vehicle, vehicle.getTurretControllerIndex(), driver)) {
                vehicle.setTurretYRotO(packet.yaw - Mth.wrapDegrees(packet.yaw - vehicle.getTurretYRot()));
                vehicle.setTurretXRotO(vehicle.getTurretXRot());
                vehicle.setTurretYRot(packet.yaw);
                vehicle.setTurretXRot(packet.pitch);
            }
            if (packet.station && available(vehicle, vehicle.getPassengerWeaponStationControllerIndex(), driver)) {
                vehicle.setGunYRotO(packet.gunYaw - Mth.wrapDegrees(packet.gunYaw - vehicle.getGunYRot()));
                vehicle.setGunXRotO(vehicle.getGunXRot());
                vehicle.setGunYRot(packet.gunYaw);
                vehicle.setGunXRot(packet.gunPitch);
            }
        }

        private static boolean available(VehicleEntity vehicle, int seat, BaseCombatEntity driver) {
            return seat >= 0 && seat < vehicle.getMaxPassengers()
                    && (vehicle.getNthEntity(seat) == driver
                        || vehicle.getNthEntity(seat) == null && vehicle.getNthEntity(0) == driver);
        }
    }
}

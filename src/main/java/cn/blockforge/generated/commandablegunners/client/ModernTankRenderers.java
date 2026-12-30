package cn.blockforge.generated.commandablegunners.client;

import cn.blockforge.generated.commandablegunners.GeneratedMod;
import cn.blockforge.generated.commandablegunners.ReplacementVehicles;
import com.atsuishio.superbwarfare.client.renderer.entity.Ah6Renderer;
import com.atsuishio.superbwarfare.client.renderer.entity.BasicVehicleRenderer;
import com.atsuishio.superbwarfare.client.renderer.entity.M1A2Renderer;
import com.atsuishio.superbwarfare.client.renderer.entity.Mi28Renderer;
import com.atsuishio.superbwarfare.client.renderer.entity.TruckRenderer;
import net.minecraftforge.client.event.EntityRenderersEvent;

/** 只在《卓越前线》0.8.9.2 上加载这里的新版渲染器。 */
final class ModernTankRenderers {
    private ModernTankRenderers() {}

    static void register(EntityRenderersEvent.RegisterRenderers event) {
        for (var entry : GeneratedMod.WARSAW_GROUND_VEHICLES) {
            event.registerEntityRenderer(entry.get(), BasicVehicleRenderer::new);
        }
        for (var entry : GeneratedMod.REPLACEMENT_VEHICLES) {
            var model = ReplacementVehicles.forPath(entry.getId().getPath());
            if (model == ReplacementVehicles.AAVP) {
                event.registerEntityRenderer(entry.get(), context -> new BasicVehicleRenderer(context) {
                    private final AavpTrack track = new AavpTrack();

                    @Override public float getTrackDistance() { return AavpTrack.DISTANCE; }
                    @Override public float getBoneMoveY(float phase) { return track.moveY(phase); }
                    @Override public float getBoneMoveZ(float phase) { return track.moveZ(phase); }
                    @Override public float getBoneRotX(float phase) { return track.rotateX(phase); }
                });
            } else if (model.truck()) event.registerEntityRenderer(entry.get(), TruckRenderer::new);
            else if (!model.helicopter()) event.registerEntityRenderer(entry.get(), BasicVehicleRenderer::new);
            else if (model.warsawRotor()) event.registerEntityRenderer(entry.get(), Mi28Renderer::new);
            else event.registerEntityRenderer(entry.get(), Ah6Renderer::new);
        }
        event.registerEntityRenderer(GeneratedMod.M60A3.get(), M60A3Renderer::new);
        event.registerEntityRenderer(GeneratedMod.NATO_M1A2.get(), M1A2Renderer::new);
        event.registerEntityRenderer(GeneratedMod.WARSAW_T80BVM.get(), context -> new BasicVehicleRenderer(context) {
            @Override public boolean hideForTurretControllerWhileZooming() { return false; }
        });
        event.registerEntityRenderer(GeneratedMod.M113.get(), context -> new BasicVehicleRenderer(context) {
            private final M113Track track = new M113Track();

            @Override public float getTrackDistance() { return M113Track.DISTANCE; }
            @Override public float getBoneMoveY(float phase) { return track.moveY(phase); }
            @Override public float getBoneMoveZ(float phase) { return track.moveZ(phase); }
            @Override public float getBoneRotX(float phase) { return track.rotateX(phase); }
        });
    }
}

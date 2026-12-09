package dev.portalix.test.neoforge;

import dev.portalix.test.client.CameraRollProbe;
import dev.portalix.test.client.ClientRegressionRunner;
import net.minecraft.client.Camera;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "portalix_regression", dist = Dist.CLIENT)
public final class RegressionClient {
  public RegressionClient() {
    CameraRollProbe.register(Camera::getRoll);
    NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) ->
        event.setRoll(CameraRollProbe.eventRoll(event.getRoll())));
    NeoForge.EVENT_BUS.addListener((CalculateDetachedCameraDistanceEvent event) ->
        event.setDistance(ClientRegressionRunner.detachedCameraDistance(event.getDistance())));
  }
}

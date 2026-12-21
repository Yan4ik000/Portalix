package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.client.particle.GunIndicatorRenderer;
import dev.portalix.client.portal.ClientPortalRegistry;
import dev.portalix.client.portal.audio.PortalAudioRouter;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import dev.portalix.client.portal.render.PortalMarker;
import dev.portalix.client.portal.render.PortalSurfaceMesh;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.portal.terrain.PortalTerrainDemand;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.audio.PortalSoundPropagation;
import dev.portalix.portal.camera.PortalCameraCorrections;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalCollisionOpening;
import dev.portalix.portal.physics.PortalBallistics;
import dev.portalix.portal.physics.PortalExitVelocity;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.PortalCollisionWorld;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Resolve the first linked view on the reload worker without touching a level or the GPU. */
public final class PortalSceneWarmup {
  private PortalSceneWarmup() {}

  public static void prepare() {
    // Mod loaders transform each nested render submission and collision record
    // on first use. Resolve their types here without running GPU initializers.
    for (var type : new Class<?>[] {
        ClientPortalRegistry.class, PortalAudioRouter.class, PortalSoundPropagation.class,
        GunIndicatorRenderer.class, LinearParticleRenderer.class, PortalMarker.class,
        PortalSurfaceRenderer.class, PortalSurfaceTransitions.class, PortalParticleViews.class,
        PortalSceneManager.class, PortalSceneViewport.class, DeltaTracker.class,
        PortalTerrainWindow.class, PortalTerrainDemand.class, PortalTerrainViewArea.class,
        PortalAperture.class, PortalRaycast.class,
        PortalEntitySlice.class, PortalEntityClipMask.class, PortalEntityCollisions.class,
        PortalCollisionWorld.class, PortalCameraCorrections.class, PortalPassengerGroup.class,
        ProjectilePortalMovement.class, PortalExitVelocity.class, PortalBallistics.class
    }) type.getNestMembers();

    var up = new Vec3(0, 1, 0);
    var entrance = new PortalEndpoint(Level.OVERWORLD, new Vec3(0, 0, -2), new Vec3(0, 0, 1), up, 1, 2);
    var exit = new PortalEndpoint(Level.OVERWORLD, new Vec3(16, 0, 0), new Vec3(1, 0, 0), up, 1, 2);
    var links = PortalTopology.linkPair(new UUID(0, 0),
        new PortalInstance(entrance, 0, 1, PortalGunVariant.STANDARD),
        new PortalInstance(exit, 0, 2, PortalGunVariant.STANDARD));
    PortalSurface.placementFootprint(entrance);
    PortalCollisionOpening.boundary(entrance);
    PortalSoundPropagation.prepare(links).findPath(Vec3.ZERO, exit.center().add(exit.normal()),
        distance -> 1 / (1 + distance), 0, (a, b, radius) -> 1);
    var projection = new Matrix4f().perspective((float) Math.toRadians(70), 1, .05F, 128);
    PortalScenePlanner.plan(new PortalScreenVisibility(), Level.OVERWORLD, Vec3.ZERO,
        new Quaternionf(), projection, new Matrix4f(), (origin, range) -> links, 128,
        portal -> true, PortalViewLimits.DEFAULT_RECURSION_DEPTH, Vec3.ZERO, null,
        link -> PortalViewLimits.DEFAULT_PREVIEW_RADIUS, 1280, 720);
    PortalSurfaceMesh.warmup(entrance, projection);
  }
}

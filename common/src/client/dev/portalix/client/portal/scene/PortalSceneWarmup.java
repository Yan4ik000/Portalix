package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.minecraft.EntityRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.gun.render.PortalGunHud;
import dev.portalix.client.gun.sound.GunSoundPlayer;
import dev.portalix.client.gun.sound.SoundVoiceLimiter;
import dev.portalix.client.portal.ClientPortalRegistry;
import dev.portalix.client.portal.PortalEffectWarmup;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.client.portal.audio.PortalAudioRouter;
import dev.portalix.client.portal.audio.PortalEffectObservers;
import dev.portalix.client.portal.camera.CameraOrientationAccess;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import dev.portalix.client.portal.render.PortalMarker;
import dev.portalix.client.portal.render.PortalSurfaceMesh;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.client.portal.terrain.PortalRenderSections;
import dev.portalix.client.portal.terrain.PortalTerrainDemand;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.ParticleVisibility;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.audio.PortalSoundPropagation;
import dev.portalix.portal.camera.PortalCameraCorrections;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.physics.PortalBallistics;
import dev.portalix.portal.physics.PortalExitVelocity;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.PortalCollisionWorld;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import dev.portalix.portal.traversal.PortalItemRotation;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import dev.portalix.sound.GunSounds;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class PortalSceneWarmup {
  private static boolean rendered;

  private PortalSceneWarmup() {}

  /** Resolve the first linked view on the reload worker without touching a level or the GPU. */
  public static void prepare() {
    // Mod loaders transform each nested render submission and collision record
    // on first use. Resolve their types here without running GPU initializers.
    for (var type : new Class<?>[] {
        ClientPortalRegistry.class, PortalAudioRouter.class, PortalSoundPropagation.class,
        PortalEffectObservers.class,
        SoundVoiceLimiter.class, GunSoundPlayer.class, ShaderBackend.class,
        PortalViewReadiness.class, CameraOrientationAccess.class, EntityRenderAccess.class,
        ParticleVisibility.class, LinearParticleRenderer.class, PortalMarker.class, IrisEffectTarget.class,
        PortalSurfaceRenderer.class, PortalSurfaceTransitions.class, PortalParticleViews.class,
        PortalSceneManager.class, PortalViewDemand.class, PortalSceneViewport.class, PortalAtmosphere.class,
        DeltaTracker.class, PortalOccluder.class, PortalItemRotation.class, PortalGunHud.class,
        PortalTerrainWindow.class, PortalTerrainDemand.class, PortalTerrainViewArea.class, PortalRenderSections.class,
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
    var topology = new PortalTopology();
    topology.update(links);
    // The first settings lookup parses the entire sound table. Do it before the equip tick.
    GunSounds.DRAW.soundLevel();
    var routes = topology.soundRoutes();
    routes.findPath(Vec3.ZERO, exit.center().add(exit.normal()),
        distance -> 1 / (1 + distance), 0, (a, b, radius) -> 1);
    PortalEffectObservers.warmup(routes);
    var projection = new Matrix4f().perspective((float) Math.toRadians(70), 1, .05F, 128);
    PortalScenePlanner.plan(new PortalScreenVisibility(), Level.OVERWORLD, Vec3.ZERO,
        new Quaternionf(), projection, new Matrix4f(), (origin, range) -> links, 128,
        portal -> true, PortalViewLimits.DEFAULT_RECURSION_DEPTH, Vec3.ZERO, null,
        link -> PortalViewLimits.DEFAULT_PREVIEW_RADIUS, 1280, 720);
    PortalSurfaceMesh.warmup(entrance, projection);
  }

  static void reset() {
    rendered = false;
  }

  @SuppressWarnings("try")
  static void render(ClientLevel level, Camera camera, DeltaTracker delta,
      boolean reservePrimaryTerrain, Collection<PortalRenderScene> scenes) {
    if (rendered || scenes.isEmpty()) return;
    var root = PortalSceneFrame.primaryState();
    var direction = root.orientation.transformPositiveZ(new Vector3f());
    var forward = new Vec3(-direction.x, 0, -direction.z).normalize();
    if (forward.lengthSqr() == 0) forward = new Vec3(0, 0, 1);
    var up = new Vec3(0, 1, 0);
    // Look back at the player through the exit, as in a real pair facing the shooter.
    double distance = 4;
    var eye = root.pos.subtract(forward.scale(distance));
    var exit = new PortalEndpoint(level.dimension(), eye.add(forward), forward, up, 1, 2);
    var entrance = new PortalEndpoint(level.dimension(), root.pos.add(forward.scale(.2)), forward.scale(-1), up, 1, 2);
    var link = PortalTopology.linkPair(new UUID(0, 0),
        new PortalInstance(entrance, 0, 1, PortalGunVariant.STANDARD),
        new PortalInstance(exit, 0, 2, PortalGunVariant.STANDARD)).getFirst();
    if (!PortalRenderScene.destinationLoaded(level, link)) return;

    var client = Minecraft.getInstance();
    // Link the camera and picking queries without visiting blocks or crossing a portal.
    if (client.player != null) {
      PortalRaycast.crossingPath(client.player, eye, Vec3.ZERO);
      PortalRaycast.castInteraction(client.player, eye, Vec3.ZERO);
    }

    // Before the first player tick the camera's FOV multiplier can still be zero.
    // Its projection would clip away the very surfaces we need to draw here.
    var target = MinecraftRenderAccess.mainTarget(client);
    float fov = (float) Math.toRadians(client.options.fov().get());
    boolean reversed = root.projectionMatrix.m32() > 0;
    var projection = new Matrix4f().perspective(fov, (float) target.width / target.height,
        reversed ? root.depthFar : .05F, reversed ? .05F : root.depthFar, MinecraftRenderAccess.zeroToOneDepth());

    // Each level renderer owns its clouds and attachments. Use the actual spare views,
    // but keep the temporary link out of the scene graph and chunk requests.
    // At narrow FOVs keep both spare targets within one screen, including tile rounding.
    double halfWidth = Math.min(.5, Math.abs(projection.m00()) * entrance.width() / (2 * distance));
    double halfHeight = Math.min(.5, Math.abs(projection.m11()) * entrance.height() / (2 * distance));
    var bounds = new PortalScreenVisibility.Bounds(-halfWidth, -halfHeight, halfWidth, halfHeight);
    var orientation = new Quaternionf().rotationY((float) Math.atan2(-forward.x, -forward.z));
    rendered = true;
    PortalFrameTerrainBudget.planViews(scenes.size(), scenes.stream().map(scene -> scene.renderer).toList());
    try {
      if (reservePrimaryTerrain) PortalFrameTerrainBudget.claim(client.levelRenderer);
      // Only the primary view uses hand depth and the hotbar item atlas.
      boolean primaryView = true;
      for (var scene : scenes) {
        scene.bind(List.of(link));
        scene.visible = bounds;
        scene.configure(eye, orientation, projection, root.viewRotationMatrix, root.depthFar, camera, null);
        // No image is published, so the spawn sections need not be fully compiled.
        try (var ignored = new PortalSceneManager.SceneScope(scene)) {
          scene.rendering.attachTerrain();
        }
        scene.drawsImage = true;
        PortalEffectWarmup.render(link, primaryView, () -> {
          scene.extract(delta);
          PortalSceneManager.draw(scene, delta);
        });
        primaryView = false;
      }
    } finally {
      PortalTerrainBackend.restorePrimary();
      // Keep both Iris pipelines checked out until both views have been drawn.
      for (var scene : scenes) if (scene.path != null) scene.release();
      PortalFrameTerrainBudget.planViews(0, List.of());
    }
  }
}

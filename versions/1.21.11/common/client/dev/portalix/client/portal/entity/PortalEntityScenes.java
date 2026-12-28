package dev.portalix.client.portal.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.carry.CarriedBlockRenderState;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.EntityRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import dev.portalix.client.portal.PortalEffectWarmup;
import dev.portalix.client.portal.PortalEntityPlayback;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.PortalItemRotation;
import dev.portalix.portal.traversal.PortalProjectileRotation;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

public final class PortalEntityScenes {
  private static final Map<Entity, List<PortalEntitySlice>> SLICES_BY_ENTITY = new IdentityHashMap<>();
  private static final Set<Entity> VIEW_ENTITIES = new HashSet<>();
  private static volatile Set<Entity> visibleEntities = Set.of();

  private PortalEntityScenes() {}

  public static void warmup() {
    var player = Minecraft.getInstance().player;
    if (player != null) PortalEntityModelBounds.prepareGun(player);
    ItemModelBounds.class.getNestMembers();
    SubmitNodeStorage.class.getNestMembers();
    EntityRenderState.class.getNestMembers();
    PortalEntityShadows.class.getNestMembers();
  }

  public static void renderPreview(PortalLink link, Runnable draw) {
    var player = Minecraft.getInstance().player;
    if (player == null || SLICES_BY_ENTITY.containsKey(player)) {
      draw.run();
      return;
    }
    var bounds = player.getBoundingBox();
    var anchor = PortalEntitySlice.anchor(player, bounds);
    SLICES_BY_ENTITY.put(player, PortalEntitySlice.split(List.of(), link, bounds, anchor));
    try {
      draw.run();
    } finally {
      SLICES_BY_ENTITY.remove(player);
    }
  }

  public static void clear() {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    visibleEntities = Set.of();
    PortalEntityClipping.clear();
    PortalEntityModelBounds.reload();
  }

  public static List<PortalLink> frame(Entity entity) {
    var slices = SLICES_BY_ENTITY.get(entity);
    return slices == null ? List.of() : slices.getFirst().frame();
  }

  public static void beginFrame(ClientLevel level, DeltaTracker delta) {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    PortalEntityClipping.clear();
    PortalEntityFrame.collect(level, delta, SLICES_BY_ENTITY);
  }

  public static EntityRenderState extractWorld(EntityRenderDispatcher dispatcher, Entity entity,
      float partial, Operation<EntityRenderState> original) {
    var state = PortalSceneManager.isPortalView() && entity == Minecraft.getInstance().player
        ? dispatcher.getRenderer(entity).createRenderState(entity, partial)
        : original.call(dispatcher, entity, partial);
    onEntityExtracted(entity, state, partial);
    return state;
  }

  private static void onEntityExtracted(Entity entity, EntityRenderState state, float partial) {
    var pose = PortalEntityPlayback.pose(entity, partial);
    if (pose != null
        && !PortalixClient.carryController().predicted(entity)) {
      var position = pose.feet();
      state.x = position.x;
      state.y = position.y;
      state.z = position.z;
    }
    var view = PortalSceneManager.path();
    if (!view.isEmpty()) {
      PortalEntityShadows.clipFloor(state, view.getLast().exit().endpoint());
      if (!PortalEffectWarmup.active()) VIEW_ENTITIES.add(entity);
    } else if (isManaged(entity)) VIEW_ENTITIES.add(entity);
    var presentation = (PortalEntityRenderStateAccess) state;
    var modelRotation =
        entity instanceof ItemEntity item
            ? PortalItemRotation.modelRotation(item, partial)
            : PortalProjectileRotation.modelRotation(entity, partial);
    if (modelRotation != null && modelRotation.equals(new Quaternionf(), 1e-6f))
      modelRotation = null;
    presentation.portalix$modelRotation(modelRotation);
    Quaternionf cart = null;
    if (state instanceof MinecartRenderState minecart) {
      // The two vanilla cart renderers use opposite yaw conventions.
      float yaw = minecart.isNewRender ? minecart.yRot : 180 - minecart.yRot;
      cart = new Quaternionf().rotationY((float) Math.toRadians(yaw)).rotateZ((float) Math.toRadians(-minecart.xRot));
    }
    presentation.portalix$carryRotation(PortalBodyPose.rotation(entity, partial, cart));
    if (!isManaged(entity) && pose == null
        && presentation.portalix$carryRotation() == null
        && !isFirstPersonEntity(entity)) {
      presentation.portalix$slices(null);
      return;
    }
    var client = Minecraft.getInstance();
    var access = (EntityRendererAccessor) MinecraftRenderAccess.entityDispatcher(client).getRenderer(entity);
    var probe = PortalBodyPose.lightProbe(
        entity, new Vec3(state.x, state.y, state.z), presentation.portalix$carryRotation());
    var camera = MinecraftRenderAccess.camera(client).position();
    boolean projectShadow = !IrisShaders.shadowPass() && IrisShaders.vanillaEntityShadows();
    presentation.portalix$slices(
        slices(entity).stream()
            .map(
                slice -> {
                  if (projectShadow && slice.projectsShadow(entity))
                    slice =
                        slice.withShadow(
                            PortalEntityShadows.extract(
                                access,
                                state,
                                entity.level(),
                                slice.position(new Vec3(state.x, state.y, state.z)),
                                camera, slice.replica() ? slice.portal() : null,
                                view.isEmpty() ? null : view.getLast().exit().endpoint()));
                  if (slice.portal() == null && entity instanceof CarriedBlock) return slice;
                  var position = PortalBodyPose.lightPosition(slice, probe);
                  return slice.withLight(
                      MinecraftRenderAccess.packLight(
                          access.portalix$blockLight(entity, position),
                          access.portalix$skyLight(entity, position)));
                })
            .toList());
    if (state instanceof CarriedBlockRenderState block && entity instanceof CarriedBlock carried)
      for (var slice : presentation.portalix$slices())
        block.extractProjection(carried, slice, presentation.portalix$carryRotation());
  }

  public static boolean isManaged(Entity entity) {
    return SLICES_BY_ENTITY.containsKey(entity);
  }

  public static boolean visibleThroughPortal(Entity entity) {
    return visibleEntities.contains(entity);
  }

  public static void endFrame() {
    visibleEntities = Set.copyOf(VIEW_ENTITIES);
  }

  private static List<PortalEntitySlice> slices(Entity entity) {
    var slices = SLICES_BY_ENTITY.get(entity);
    if (slices == null)
      slices =
          List.of(
              new PortalEntitySlice(
                  List.of(),
                  null,
                  entity.getBoundingBox(),
                  false,
                  PortalEntitySlice.anchor(entity, entity.getBoundingBox()),
                  -1));
    if (!isFirstPersonEntity(entity) || IrisShaders.shadowPass()) return slices;
    return PortalEntityFrame.firstPerson(entity, slices);
  }

  private static boolean isFirstPersonEntity(Entity entity) {
    var client = Minecraft.getInstance();
    return entity == client.getCameraEntity() && client.options.getCameraType().isFirstPerson();
  }

  static void extractParts(
      Frustum frustum, DeltaTracker delta, BiConsumer<Entity, EntityRenderState> add) {
    var client = Minecraft.getInstance();
    var dispatcher = MinecraftRenderAccess.entityDispatcher(client);
    for (var entry : SLICES_BY_ENTITY.entrySet()) {
      var entity = entry.getKey();
      if (IrisShaders.shadowPass() && entity.isSpectator()) continue;
      if (slices(entity).stream().noneMatch(slice -> frustum.isVisible(slice.bounds()))) continue;
      float partial =
          delta.getGameTimeDeltaPartialTick(!client.level.tickRateManager().isEntityFrozen(entity));
      // A projected local player has its own world state, independent of the GUI player.
      var state = entity == client.player ? dispatcher.getRenderer(entity).createRenderState(entity, partial)
          : dispatcher.extractEntity(entity, partial);
      if (entity == client.player && PortalEffectWarmup.active() && !IrisShaders.active()
          && state instanceof ArmedEntityRenderState armed) {
        // Only the detached render state holds the gun. Exercise the player's
        // third-person item layer without changing equipment or playing a sound.
        var gun = ModItems.gun(PortalGunVariant.STANDARD).getDefaultInstance();
        boolean right = armed.mainArm == HumanoidArm.RIGHT;
        if (right) armed.rightHandItemStack = gun;
        else armed.leftHandItemStack = gun;
        var hand = right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        client.getItemModelResolver().updateForLiving(armed.getMainHandItemState(), gun, hand, client.player);
      }
      onEntityExtracted(entity, state, partial);
      var presentation = (PortalEntityRenderStateAccess) state;
      presentation.portalix$slices(
          presentation.portalix$slices().stream()
              .filter(slice -> frustum.isVisible(slice.bounds()))
              .toList());
      add.accept(entity, state);
    }
  }

  @FunctionalInterface
  interface SliceSubmitter {
    void submit(Vec3 cameraPosition, Quaternionf cameraOrientation, float pitch, float yaw);
  }

  static void submitSlices(
      EntityRenderState state,
      List<PortalEntitySlice> slices,
      Vec3 cameraPosition,
      Quaternionfc cameraOrientation,
      PoseStack poses,
      SubmitNodeCollector collector,
      SliceSubmitter submitter) {
    var presentation = (PortalEntityRenderStateAccess) state;
    for (var slice : slices) {
      var carriedRotation = presentation.portalix$carryRotation();
      var feet = new Vec3(state.x, state.y, state.z);
      var origin = PortalBodyPose.origin(feet, state.boundingBoxHeight, carriedRotation);
      var position = slice.position(origin).subtract(cameraPosition);
      var rotation = slice.rotation();
      if (carriedRotation != null) rotation.mul(carriedRotation);
      var display = state instanceof DisplayEntityRenderState value ? value : null;
      float displayX = display == null ? 0 : display.cameraXRot;
      float displayY = display == null ? 0 : display.cameraYRot;
      int originalLight = state.lightCoords;
      var originalShadow = slice.replica() || slice.shadow() != null
          ? List.copyOf(state.shadowPieces) : null;
      poses.pushPose();
      try {
        poses.translate(position.x, position.y, position.z);
        EntityRenderAccess.rotate(poses, rotation);

        var localPosition = cameraPosition;
        Quaternionf localOrientation = null;
        float pitch = 0;
        float yaw = 0;
        if (!slice.frame().isEmpty() || carriedRotation != null) {
          localOrientation = rotation.conjugate().mul(cameraOrientation);
          for (var link : slice.frame().reversed())
            localPosition = link.transform().inverse().point(localPosition);
          if (carriedRotation != null) {
            var relative =
                carriedRotation
                    .conjugate(new Quaternionf())
                    .transform(localPosition.subtract(origin).toVector3f());
            localPosition = feet.add(relative.x, relative.y, relative.z);
          }
          var forward = localOrientation.transform(new Vector3f(0, 0, -1));
          pitch = (float) Math.toDegrees(Math.atan2(-forward.y, Math.hypot(forward.x, forward.z)));
          yaw = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
        }
        PortalEntityClipping.begin(slice);
        if (slice.light() >= 0) state.lightCoords = slice.light();
        if (originalShadow != null) state.shadowPieces.clear();
        submitter.submit(localPosition, localOrientation, pitch, yaw);
      } finally {
        state.lightCoords = originalLight;
        if (originalShadow != null) {
          state.shadowPieces.clear();
          state.shadowPieces.addAll(originalShadow);
        }
        if (display != null) {
          display.cameraXRot = displayX;
          display.cameraYRot = displayY;
        }
        PortalEntityClipping.end();
        poses.popPose();
      }
      try {
        if (slice.shadow() != null && !slice.shadow().pieces().isEmpty()) {
          PortalEntityClipping.beginShadow(slice);
          poses.pushPose();
          try {
            poses.translate(position.x, position.y, position.z);
            collector.submitShadow(poses, slice.shadow().radius(), slice.shadow().pieces());
          } finally {
            poses.popPose();
          }
        }
      } finally {
        PortalEntityClipping.end();
      }
    }
  }
}

package dev.portalix.client.portal.entity;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.portal.PortalEffectWarmup;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.PortalLink;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;

public final class PortalEntityScenes {
  private static final Map<Entity, List<PortalEntitySlice>> SLICES_BY_ENTITY = new IdentityHashMap<>();
  private static final Set<Entity> VIEW_ENTITIES = new HashSet<>();
  private static volatile Set<Entity> visibleEntities = Set.of();

  private PortalEntityScenes() {}

  public static void renderPreview(PortalLink link, Runnable draw) {
    var player = Minecraft.getInstance().player;
    if (player == null || SLICES_BY_ENTITY.containsKey(player)) {
      draw.run();
      return;
    }
    // LevelRenderer replaces the interpolation origin when drawing an unticked entity.
    double xOld = player.xOld, yOld = player.yOld, zOld = player.zOld;
    var bounds = player.getBoundingBox();
    var anchor = PortalEntitySlice.anchor(player, bounds);
    SLICES_BY_ENTITY.put(player, PortalEntitySlice.split(List.of(), link, bounds, anchor));
    try {
      draw.run();
    } finally {
      SLICES_BY_ENTITY.remove(player);
      if (player.tickCount == 0) {
        player.xOld = xOld;
        player.yOld = yOld;
        player.zOld = zOld;
      }
    }
  }

  public static void clear() {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    visibleEntities = Set.of();
    PortalEntityModelBounds.reload();
  }

  public static List<PortalLink> frame(Entity entity) {
    var slices = SLICES_BY_ENTITY.get(entity);
    return slices == null ? List.of() : slices.getFirst().frame();
  }

  public static void beginFrame(ClientLevel level, DeltaTracker delta) {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    PortalEntityFrame.collect(level, delta, SLICES_BY_ENTITY);
  }

  static void seen(Entity entity) {
    if ((PortalSceneManager.isPortalView() || isManaged(entity)) && !PortalEffectWarmup.active())
      VIEW_ENTITIES.add(entity);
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

  static List<PortalEntitySlice> slices(Entity entity) {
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

  public static boolean visibleSlice(Entity entity, Frustum frustum) {
    return slices(entity).stream().anyMatch(slice -> frustum.isVisible(slice.bounds()));
  }
}

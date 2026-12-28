package dev.portalix.client.portal.entity;

import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.traversal.PortalProjectileRotation;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

final class PortalEntityModelBounds {
  private static final Map<BakedModel, double[]> FIXED_RADII = new IdentityHashMap<>();
  private static final int DISPLAY_CONTEXTS = ItemDisplayContext.values().length;

  private PortalEntityModelBounds() {}

  static void reload() {
    FIXED_RADII.clear();
  }

  static boolean isTrident(Entity entity) {
    return entity instanceof ThrownTrident;
  }

  static boolean isArrow(Entity entity) {
    return entity instanceof AbstractArrow;
  }

  // In 1.21.1 the culling box ends at the physical body. TridentModel's
  // pole extends 27 model pixels from the pivot, along the rotated Y axis.
  static AABB tridentShaft(Entity entity, float partial) {
    float yaw = Mth.lerp(partial, entity.yRotO, entity.getYRot());
    float pitch = Mth.lerp(partial, entity.xRotO, entity.getXRot());
    var tail = new Vector3f(0, 27f / 16, 0)
        .rotateZ((float) Math.toRadians(pitch + 90))
        .rotateY((float) Math.toRadians(yaw - 90));
    var rotation = PortalProjectileRotation.modelRotation(entity, partial);
    if (rotation != null) tail.rotate(rotation);
    var carried = PortalixClient.carryController().renderRotation(entity, partial);
    if (carried != null) tail.rotate(carried);
    return AABB.ofSize(entity.position().add(tail.x, tail.y, tail.z), .1, .1, .1);
  }

  static double itemPadding(Entity entity) {
    if (entity instanceof ItemEntity item)
      return 2 * itemRadius(item, item.getItem(), ItemDisplayContext.GROUND);
    if (!(entity instanceof LivingEntity living)) return 0;
    var body = PortalPassagePose.interactionBounds(entity);
    double reach = Math.max(body.getYsize(), Math.max(body.getXsize(), body.getZsize()));
    var main = living.getMainHandItem();
    var off = living.getOffhandItem();
    if (main.isEmpty() && off.isEmpty()) return reach;
    boolean right = living.getMainArm() == HumanoidArm.RIGHT;
    double radius = Math.max(itemRadius(living, main, right), itemRadius(living, off, !right));
    return reach + radius * living.getScale();
  }

  private static double itemRadius(LivingEntity entity, ItemStack item, boolean right) {
    return itemRadius(entity, item, right
        ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
  }

  private static double itemRadius(Entity entity, ItemStack item, ItemDisplayContext context) {
    if (item.isEmpty()) return 0;
    if (PortalixMod.isPortalix(item)) return GunModels.world().bounds().itemRadius();
    var model = Minecraft.getInstance().getItemRenderer().getModel(item, entity.level(),
        entity instanceof LivingEntity living ? living : null, entity.getId());
    // A renderer extension may generate different vertices for each stack using the same model.
    double emitted = ClientPlatform.INSTANCE.emittedItemRadius(model, item, context);
    if (emitted >= 0) return emitted;
    var radii = FIXED_RADII.computeIfAbsent(model, ignored -> {
      var values = new double[DISPLAY_CONTEXTS];
      Arrays.fill(values, -1);
      return values;
    });
    if (radii[context.ordinal()] >= 0) return radii[context.ordinal()];
    var transform = model.getTransforms().getTransform(context);
    // Baked vertices are block-local, before ItemRenderer's half-block translation.
    float radius = 0;
    var random = net.minecraft.util.RandomSource.create(42);
    for (int face = 0; face <= 6; face++) {
      random.setSeed(42);
      var direction = face == 6 ? null : net.minecraft.core.Direction.values()[face];
      for (var quad : model.getQuads(null, direction, random)) {
        int[] data = quad.getVertices();
        for (int i = 0; i < 4; i++) {
          int offset = i * (data.length / 4);
          var point = new org.joml.Vector3f(Float.intBitsToFloat(data[offset]),
              Float.intBitsToFloat(data[offset + 1]), Float.intBitsToFloat(data[offset + 2]));
          radius = Math.max(radius, point.sub(.5f, .5f, .5f).mul(transform.scale).length());
        }
      }
    }
    if (radius == 0) radius = 1;
    return radii[context.ordinal()] = radius + transform.translation.length();
  }
}

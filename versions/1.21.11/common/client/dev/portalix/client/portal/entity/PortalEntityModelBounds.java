package dev.portalix.client.portal.entity;

import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.MinecraftItemRendering;
import dev.portalix.client.gun.model.PortalGunItemModel;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.traversal.PortalProjectileRotation;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

final class PortalEntityModelBounds {
  private static final ItemModelBounds ITEM = new ItemModelBounds();
  private static final Map<ItemModel, double[]> FIXED_RADII = new IdentityHashMap<>();
  private static final int DISPLAY_CONTEXTS = ItemDisplayContext.values().length;

  private PortalEntityModelBounds() {}

  static void reload() {
    ITEM.reload();
    FIXED_RADII.clear();
  }

  static void prepareGun(LivingEntity player) {
    var stack = ModItems.gun(PortalGunVariant.STANDARD).getDefaultInstance();
    itemRadius(player, stack, player.getMainArm() == HumanoidArm.RIGHT);
  }

  static boolean isTrident(Entity entity) {
    return entity instanceof ThrownTrident;
  }

  static boolean isArrow(Entity entity) {
    return entity instanceof AbstractArrow;
  }

  // Some renderers only report the hitbox. TridentModel's pole extends
  // 27 model pixels from the pivot along its rotated Y axis.
  static AABB tridentShaft(Entity entity, float partial) {
    var tail = new Vector3f(0, 27f / 16, 0)
        .rotateZ((float) Math.toRadians(entity.getXRot(partial) + 90))
        .rotateY((float) Math.toRadians(entity.getYRot(partial) - 90));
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
    var id = item.get(DataComponents.ITEM_MODEL);
    if (id == null) return 0;
    var client = Minecraft.getInstance();
    var model = client.getModelManager().getItemModel(id);
    double[] radii = null;
    if (MinecraftItemRendering.hasFixedBounds(model)
        || model instanceof PortalGunItemModel && PortalixMod.isPortalix(item)) {
      radii = FIXED_RADII.computeIfAbsent(model, ignored -> {
        var values = new double[DISPLAY_CONTEXTS];
        Arrays.fill(values, -1);
        return values;
      });
      double cached = radii[context.ordinal()];
      if (cached >= 0) return cached;
    }

    var resolver = client.getItemModelResolver();
    if (entity instanceof LivingEntity living) resolver.updateForLiving(ITEM, item, context, living);
    else resolver.updateForNonLiving(ITEM, item, context, entity);
    var bounds = ITEM.bounds(context);
    double x = Math.max(Math.abs(bounds.minX), Math.abs(bounds.maxX));
    double y = Math.max(Math.abs(bounds.minY), Math.abs(bounds.maxY));
    double z = Math.max(Math.abs(bounds.minZ), Math.abs(bounds.maxZ));
    double radius = Math.sqrt(x * x + y * y + z * z);
    if (radii != null) radii[context.ordinal()] = radius;
    return radius;
  }
}

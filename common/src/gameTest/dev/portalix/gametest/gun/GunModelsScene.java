package dev.portalix.gametest.gun;

import static dev.portalix.gametest.gun.GunScenes.*;

import dev.portalix.client.PortalixClient;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.item.PotatOS;
import dev.portalix.gametest.Course;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class GunModelsScene {
  private GunModelsScene() {}

  static void run(Course c, GunProbe probe) {
    platform(c, 7, 7, Blocks.SMOOTH_STONE);
    c.server(p -> box(p.level(), Blocks.LIGHT, X, Y, Z + 2, X, Y + 1, Z + 2));
    c.await("Dropped model lit", 100, () -> c.readClient(mc ->
        mc.level.getBrightness(LightLayer.BLOCK, new BlockPos(X, Y, Z + 2)) == 15));
    var variant = c.variant();
    c.label("Hotbar and first person");
    Rectangle slot = c.readClient(mc -> {
      var w = mc.getWindow();
      int scale = (int) w.getGuiScale();
      return new Rectangle((w.getGuiScaledWidth() / 2 - 90) * scale,
          (w.getGuiScaledHeight() - 21) * scale, 20 * scale, 20 * scale);
    });
    c.await("Platform rendered below the model", 100, () -> GunPixels.platformVisible(c.frame()));
    var emptySlot = c.frame();
    probe.hideHud = true;
    var empty = c.frame();
    probe.hideHud = false;
    equip(c, variant);
    var failures = new ArrayList<AssertionError>();
    var hotbar = c.frame();
    verify(failures, () -> GunPixels.model(c, "hotbar", emptySlot, hotbar, slot));
    probe.hideHud = true;
    c.ticks(4);
    var hand = c.frame();
    var region = new Rectangle(hand.getWidth() / 2, 0, hand.getWidth() / 2, hand.getHeight());
    var box = silhouette(empty, hand, region, "first-person", failures);
    int width = Math.min(hand.getWidth(), (int) Math.ceil(box.width / .65));
    int height = Math.min(hand.getHeight(), (int) Math.ceil(box.height / .65));
    var crop = GunPixels.padded(box, width, height, hand);
    verify(failures, () -> GunPixels.model(c, "first-person", empty, hand, crop));
    // The barrel extends towards the crosshair. A hand holding the small item model
    // can still cover plenty of pixels in the bottom right corner.
    int h = hand.getHeight();
    var barrel = new Rectangle(hand.getWidth() / 2, h * 3 / 4, h / 3, h / 6);
    verify(failures, () -> c.check(GunPixels.changes(empty, hand, barrel) > barrel.width * barrel.height / 10,
        "First person barrel extends towards the crosshair"));

    c.label("Dropped model");
    var held = c.readServer(p -> {
      var stack = p.getMainHandItem();
      p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      return stack;
    });
    c.await("Empty hand", 60, () -> c.readClient(mc -> PortalixClient.displayedGun().isEmpty()));
    boolean shadows = c.readClient(mc -> mc.options.entityShadows().get());
    c.client(mc -> {
      mc.options.entityShadows().set(false);
      mc.gameRenderer.setRenderBlockOutline(false);
    });
    try {
      dropped(c, held, failures);
    } finally {
      c.client(mc -> {
        mc.options.entityShadows().set(shadows);
        mc.gameRenderer.setRenderBlockOutline(true);
      });
    }
    if (!failures.isEmpty()) {
      var failure = new AssertionError("Failed gun model checks: " + failures.size());
      failures.forEach(failure::addSuppressed);
      throw failure;
    }
  }

  private static void verify(List<AssertionError> failures, Runnable check) {
    try {
      check.run();
    } catch (AssertionError invalid) {
      failures.add(invalid);
    }
  }

  private static Rectangle silhouette(BufferedImage before, BufferedImage image, Rectangle region,
      String name, List<AssertionError> failures) {
    try {
      return GunPixels.bounds(before, image, region);
    } catch (AssertionError missing) {
      failures.add(new AssertionError(name + ": " + missing.getMessage(), missing));
      return region;
    }
  }

  private static void dropped(Course c, ItemStack gun, List<AssertionError> failures) {
    var variant = PortalGunVariant.of(gun);
    boolean potatos = PotatOS.attached(gun);
    c.aim(new Vec3(X + .5, Y + .32, Z + 2.45), 9);
    var background = c.frame();
    int item = c.readServer(p -> {
      var entity = new ItemEntity(p.level(), X + .5, Y + .04, Z + 2.45, gun);
      entity.setDeltaMovement(Vec3.ZERO);
      entity.setPickUpDelay(200);
      if (!p.level().addFreshEntity(entity)) throw new AssertionError("Failed to drop " + variant);
      return entity.getId();
    });
    try {
      c.await("Dropped model tracked", 40, () -> c.readClient(mc ->
          mc.level.getEntity(item) instanceof ItemEntity drop && !drop.getItem().isEmpty()
              && PortalGunVariant.of(drop.getItem()) == variant && PotatOS.attached(drop.getItem()) == potatos));
      var images = new BufferedImage[5];
      var bounds = new Rectangle[images.length];
      var region = new Rectangle(background.getWidth() / 2 - 300, background.getHeight() / 2 - 290, 600, 580);
      int size = 0;
      for (int i = 0; i < images.length; i++) {
        c.ticks(i == 0 ? 5 : 13);
        var image = images[i] = c.frame();
        double height = c.readClient(mc -> mc.level.getEntity(item).getY() - Y);
        c.metric("dropped-" + (i + 1), Map.of("heightOverFloor", height,
            "changedPixels", GunPixels.changes(background, image, region)));
        var box = bounds[i] = silhouette(background, image, region, "dropped-" + (i + 1), failures);
        if (box != region) size = Math.max(size, Math.max(box.width, box.height));
      }
      int side = size == 0 ? region.width : (int) Math.ceil(size / .65);
      // A disappearing pose should not cost the remaining views.
      for (int i = 0; i < images.length; i++) {
        String name = "dropped-" + (i + 1);
        var crop = GunPixels.padded(bounds[i], side, side, images[i]);
        if (bounds[i] == region) {
          c.save(name, images[i].getSubimage(crop.x, crop.y, side, side));
          continue;
        }
        var image = images[i];
        verify(failures, () -> GunPixels.model(c, name, background, image, crop));
      }
      c.metric("droppedCropPixels", side);
      boolean fits = size > 35 && size < region.height - 10;
      verify(failures, () -> c.check(fits, "Dropped model fits in the camera"));
      verify(failures, () -> c.check(GunPixels.changes(images[0], images[2], region) > 100,
          "Dropped model turns in view"));
    } finally {
      c.server(p -> {
        var drop = p.level().getEntity(item);
        if (drop != null) drop.discard();
      });
    }
  }
}

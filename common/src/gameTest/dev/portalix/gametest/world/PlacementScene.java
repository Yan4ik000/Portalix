package dev.portalix.gametest.world;

import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.compat.minecraft.StoredItems;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.gametest.world.mixin.MouseAccess;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class PlacementScene {
  private final Arena arena;
  private final Course c;

  PlacementScene(Arena arena) {
    this.arena = arena;
    c = arena.c;
  }

  void bump() {
    c.label("Overlapping shots");
    c.server(player -> Arena.fill(player.level(), 20, 80, 5, 28, 85, 5, Blocks.IRON_BLOCK));
    c.await("Placement wall", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(new BlockPos(24, 82, 5)).is(Blocks.IRON_BLOCK)));
    var aim = new Vec3(Arena.IN, 82.5, 5);
    fireBlue(aim);
    var blue = c.readServer(player -> Portals.registry().unlinkedEndpoint(player));
    c.check(blue != null && blue.center().distanceTo(aim) < .03, "First shot lands at crosshair");
    shiftedShot(blue, aim, "center");
    shiftedShot(blue, aim.add(.34, .45, 0), "upper-right");
    shiftedShot(blue, aim.add(-.38, -.6, 0), "lower-left");

    c.label("Wall edge and obstruction");
    c.server(p -> Arena.fill(p.level(), 26, 80, 4, 26, 85, 4, Blocks.GOLD_BLOCK));
    c.await("Obstacle delivered", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(new BlockPos(26, 82, 4)).is(Blocks.GOLD_BLOCK)));
    var nearBlock = shiftedShot(blue, new Vec3(25.77, 82.5, 5), "obstacle");
    c.check(nearBlock.center().x <= 25.5001, "Opening clears the protruding block");
    var edge = shiftedShot(blue, new Vec3(20.12, 82.5, 5), "edge");
    c.check(edge.center().x >= 20.4999, "Opening stays on the wall at the outer edge");
    c.label("Choose a portal to close");
    c.aim(aim.add(-1.6, 0, 0), 6);
    resetSelection(40, true, "cancel-orange");
    arena.mask(3);
    resetSelection(-40, false, "close-blue");
    arena.mask(2);
    c.check(c.readServer(p -> edge.equals(Portals.registry().unlinkedEndpoint(p))),
        "Closing blue leaves the original orange opening in place");
    c.photo("orange-only");

    c.aim(aim, 6);
    c.command(GunCommand.FIRE_BLUE);
    arena.mask(3);
    var replacement = link().exit().endpoint();
    c.aim(aim.add(-1.6, 0, 0), 6);
    resetSelection(40, false, "close-orange");
    arena.mask(1);
    c.check(c.readServer(p -> replacement.equals(Portals.registry().unlinkedEndpoint(p))),
        "Closing orange leaves the new blue opening in place");
    c.photo("blue-only");

    c.client(mc -> {
      var key = InputConstants.getKey("key.keyboard.r");
      KeyMapping.set(key, true);
      KeyMapping.click(key);
      KeyMapping.set(key, false);
    });
    arena.mask(0);
    checkSharedKeys(true);
    hotbarShot(aim);
    arena.hand(ItemStack.EMPTY);
    checkSharedKeys(false);
    SettingsPage.check(c);
  }

  private void checkSharedKeys(boolean armed) {
    c.client(mc -> {
      var keys = mc.options.keyMappings;
      var spare = IntStream.rangeClosed(13, 24).mapToObj(index -> "key.keyboard.f" + index)
          .filter(name -> Arrays.stream(keys).noneMatch(key -> name.equals(key.saveString())))
          .limit(2).map(InputConstants::getKey).toList();
      c.check(spare.size() == 2, "Two unused bindings for the shared controls check");
      var grab = Arrays.stream(keys).filter(key -> key.getName().equals("key.portalix.grab"))
          .findFirst().orElseThrow();
      var reset = Arrays.stream(keys).filter(key -> key.getName().equals("key.portalix.reset"))
          .findFirst().orElseThrow();
      checkBinding(grab, mc.options.keySwapOffhand, armed, spare.getFirst(), spare.getLast());
      for (var key : keys)
        if (key.getName().equals("iris.keybind.reload"))
          checkBinding(reset, key, armed, spare.getFirst(), spare.getLast());
    });
  }

  private void checkBinding(KeyMapping gun, KeyMapping other, boolean armed,
      InputConstants.Key shared, InputConstants.Key separate) {
    var gunKey = InputConstants.getKey(gun.saveString());
    var otherKey = InputConstants.getKey(other.saveString());
    try {
      gun.setKey(shared);
      other.setKey(shared);
      KeyMapping.resetMapping();
      KeyMapping.click(shared);
      boolean gunClicked = gun.consumeClick();
      boolean otherClicked = other.consumeClick();
      c.check(gunClicked == armed && otherClicked != armed,
          gun.getName() + " takes priority over " + other.getName() + " only while holding the gun");

      other.setKey(separate);
      KeyMapping.resetMapping();
      KeyMapping.click(separate);
      c.check(other.consumeClick() && !gun.consumeClick(), other.getName() + " works immediately after rebinding");
    } finally {
      gun.setKey(gunKey);
      other.setKey(otherKey);
      KeyMapping.resetMapping();
    }
  }

  private ItemStack loadHotbarGun() {
    return c.readClient(mc -> {
      var hotbar = new Hotbar();
      var inventory = mc.player.getInventory();
      var original = inventory.getItem(0);
      var other = inventory.getItem(1);
      var drying = original.copy();
      long later = mc.level.getGameTime() + 1000;
      GunMoisture.update(drying, true, later - 1);
      GunMoisture.update(drying, false, later);
      var bundle = new ItemStack(Items.BUNDLE);
      bundle.set(DataComponents.BUNDLE_CONTENTS, StoredItems.bundle(List.of(drying)));
      var box = new ItemStack(Blocks.SHULKER_BOX);
      box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
          List.of(drying, ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 3), bundle)));
      try {
        inventory.setItem(0, drying);
        inventory.setItem(1, box);
        hotbar.storeFrom(inventory, mc.level.registryAccess());
      } finally {
        inventory.setItem(0, original);
        inventory.setItem(1, other);
      }
      var loaded = hotbar.load(mc.level.registryAccess());
      var items = StoredItems.copies(loaded.get(1).get(DataComponents.CONTAINER));
      c.check(items.size() == 4 && items.get(1).isEmpty()
          && items.get(2).is(Items.DIAMOND) && items.get(2).getCount() == 3,
          "Loading guns preserves other items and empty slots");
      var bundled = StoredItems.copies(items.get(3).get(DataComponents.BUNDLE_CONTENTS)).getFirst();
      for (var gun : List.of(loaded.getFirst(), items.getFirst(), bundled)) {
        c.check(gun.is(original.getItem()) && PortalGunIdentity.get(gun) == null
            && GunMoisture.dryingSince(gun) == GunMoisture.DRY,
            "Hotbar guns start independently of the original gun and world clock");
      }
      c.check(arena.gun.equals(PortalGunIdentity.get(drying)) && GunMoisture.dryingSince(drying) == later,
          "Saving and loading leave the original gun untouched");
      return loaded.getFirst();
    });
  }

  private void hotbarShot(Vec3 aim) {
    c.label("Saved hotbar and same-tick gun switch");
    c.aim(aim, 6);
    var loaded = loadHotbarGun();
    // Keep the original outside the inventory while the server accepts the hotbar copy.
    var original = c.readServer(p -> p.getInventory().removeItemNoUpdate(0));
    try {
      c.client(mc -> {
        mc.player.getInventory().setItem(0, loaded);
        mc.gameMode.handleCreativeModeItemAdd(loaded, InventoryMenu.USE_ROW_SLOT_START);
      });
      c.await("Hotbar copy received its own identity", 60, () -> c.readServer(p -> {
        var id = PortalGunIdentity.get(p.getMainHandItem());
        return id != null && !id.equals(arena.gun)
            && GunMoisture.dryingSince(p.getMainHandItem()) == GunMoisture.DRY;
      }));
      var copy = c.readServer(p -> {
        p.getInventory().setItem(1, original);
        p.inventoryMenu.broadcastChanges();
        return PortalGunIdentity.get(p.getMainHandItem());
      });
      c.await("Both guns ready", 80, () -> c.readClient(mc ->
          arena.gun.equals(PortalGunIdentity.get(mc.player.getInventory().getItem(1)))
              && copy.equals(PortalGunIdentity.get(PortalixClient.displayedGun()))
              && !PortalixClient.localAnimation().isDrawing() && !PortalixClient.localAnimation().isHolstering()));
      c.client(mc -> {
        KeyMapping.click(InputConstants.getKey("key.keyboard.2"));
        KeyMapping.click(InputConstants.getKey("key.mouse.left"));
      });
      arena.mask(1);
      c.check(c.readServer(p -> Portals.registry().hudMask(copy) == 0),
          "The shot belongs to the selected gun only");
      c.client(mc -> {
        var inventory = mc.player.getInventory();
        var first = inventory.getItem(0);
        var second = inventory.getItem(1);
        inventory.setItem(0, second);
        inventory.setItem(1, first);
        mc.gameMode.handleCreativeModeItemAdd(second, InventoryMenu.USE_ROW_SLOT_START);
        mc.gameMode.handleCreativeModeItemAdd(first, InventoryMenu.USE_ROW_SLOT_START + 1);
      });
      c.await("A creative swap preserves both gun identities", 60, () -> c.readServer(p ->
          arena.gun.equals(PortalGunIdentity.get(p.getInventory().getItem(0)))
              && copy.equals(PortalGunIdentity.get(p.getInventory().getItem(1)))));
      arena.mask(1);
    } finally {
      c.client(mc -> KeyMapping.click(InputConstants.getKey("key.keyboard.1")));
      c.server(p -> {
        for (int slot = 0; slot < 2; slot++) {
          var gun = PortalGunIdentity.get(p.getInventory().getItem(slot));
          if (gun != null && !gun.equals(arena.gun)) Portals.registry().clear(gun);
        }
        p.getInventory().setItem(1, ItemStack.EMPTY);
        p.getInventory().setItem(0, original);
        p.inventoryMenu.broadcastChanges();
      });
      c.await("Original gun selected again", 80, () ->
          c.readServer(p -> arena.gun.equals(PortalGunIdentity.get(p.getMainHandItem())))
              && c.readClient(mc -> arena.gun.equals(PortalGunIdentity.get(mc.player.getMainHandItem()))
                  && arena.gun.equals(PortalGunIdentity.get(PortalixClient.displayedGun()))
                  && !PortalixClient.localAnimation().isDrawing() && !PortalixClient.localAnimation().isHolstering()));
    }
  }

  private void resetSelection(int horizontal, boolean cancel, String photo) {
    var key = InputConstants.getKey("key.keyboard.r");
    c.client(mc -> {
      KeyMapping.set(key, true);
      KeyMapping.click(key);
    });
    try {
      c.await("Holding reset opens the selector", 60,
          () -> c.readClient(mc -> PortalixClient.input().reset.openness() == 1));
      if (cancel) c.photo("choose-portal");
      moveMouse(horizontal);
      c.photo(photo);
      if (cancel) {
        // A single mouse update can cross the center without reaching the other selection.
        moveMouse(-horizontal - 14);
        c.check(c.readClient(mc -> PortalixClient.input().reset.selection() == null),
            "Overshooting the center slightly cancels the selection");
      }
      arena.mask(3);
    } finally {
      c.client(mc -> KeyMapping.set(key, false));
    }
    c.await("Reticle folds back", 40, () -> c.readClient(mc -> PortalixClient.input().reset.openness() == 0));
  }

  private void moveMouse(int horizontal) {
    c.check(c.readClient(mc -> {
      float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
      var mouse = (MouseAccess) mc.mouseHandler;
      try {
        mouse.portalix$horizontal(horizontal);
        mouse.portalix$vertical(20);
        mouse.portalix$turn(1.0 / 60);
      } finally {
        mouse.portalix$horizontal(0);
        mouse.portalix$vertical(0);
      }
      return mc.player.getYRot() == yaw && mc.player.getXRot() == pitch;
    }), "Selecting with the mouse leaves both camera axes fixed");
  }

  private PortalEndpoint shiftedShot(PortalEndpoint blue, Vec3 target, String name) {
    c.aim(target, 7);
    c.ticks(2);
    c.photo(name + "-before");
    var previous = link();
    c.command(GunCommand.FIRE_ORANGE);
    c.await("Second portal placed at " + name, 60, () -> {
      var next = link();
      return next != null && (previous == null || next.generation() > previous.generation());
    });
    var link = link();
    arena.awaitPair(link);
    c.ticks(12);
    c.photo(name + "-after");
    var other = link.exit().endpoint();
    double offset = other.center().distanceTo(target);
    c.metric(name + "OffsetBlocks", offset);
    c.check(link.entrance().endpoint().equals(blue), "Original portal stays fixed at " + name);
    c.check(PortalSurface.coplanar(blue, other) && !PortalSurface.overlapsPortal(blue, other),
        "Portal openings share a wall without overlap at " + name);
    c.check(offset > .05 && offset * offset <= PortalSurface.MAX_BUMP_DISTANCE_SQUARED + 1e-6,
        "Shot relocated within the bump radius at " + name);
    var footprint = PortalSurface.placementFootprint(other);
    c.check(c.readServer(p -> footprint.blocks().stream().allMatch(pos ->
        p.level().getBlockState(pos).is(Blocks.IRON_BLOCK)
            && p.level().getBlockState(pos.relative(footprint.face())).isAir())),
        "Each support is solid with clearance at " + name);
    return other;
  }

  private PortalLink link() {
    return c.readServer(p -> PortalTopology.links(p.level()).stream()
        .filter(link -> link.gun().equals(arena.gun)
            && link.entrance().identity() < link.exit().identity())
        .findFirst().orElse(null));
  }

  private void fireBlue(Vec3 aim) {
    c.aim(aim, 6);
    c.ticks(2);
    c.command(GunCommand.FIRE_BLUE);
    arena.mask(1);
    c.ticks(10);
  }

  void support() {
    var support = new BlockPos(24, 81, 5);
    c.server(p -> {
      Arena.fill(p.level(), 23, 80, 5, 25, 81, 5, Blocks.IRON_BLOCK);
      Arena.fill(p.level(), 29, 80, -5, 31, 81, -5, Blocks.GOLD_BLOCK);
      // A static backdrop keeps the reference independent of cloud motion through the hole.
      Arena.fill(p.level(), 23, 80, 9, 25, 82, 9, Blocks.GOLD_BLOCK);
      p.level().setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
    });
    c.label("Removing a support block");
    c.teleport(Arena.IN, 80, 2, 0, 10);
    c.await("Reference wall loaded", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(support).isAir() && mc.level.getBlockState(support.below()).is(Blocks.IRON_BLOCK)
            && mc.level.getBlockState(new BlockPos(24, 81, 9)).is(Blocks.GOLD_BLOCK)));
    c.startTiming("support");
    var background = supportPhoto("support-background");
    c.server(p -> p.level().setBlockAndUpdate(support, Blocks.IRON_BLOCK.defaultBlockState()));
    c.await("Upper support installed", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(support).is(Blocks.IRON_BLOCK)));
    var linked = arena.pair();
    arena.mask(3);
    c.server(PortalCommandChecks::inspectPair);
    var opened = supportPhoto("support-open");
    c.check(PortalSurface.placementFootprint(linked.entrance().endpoint()).blocks().contains(support),
        "Selected block supports the blue portal");
    c.server(p -> p.level().destroyBlock(support, false));
    arena.mask(2);
    c.await("Client removed the support and retired the link", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(support).isAir() && !PortalixClient.portals().hidesBlockOutline(new BlockHitResult(
            Arena.FRONT, net.minecraft.core.Direction.NORTH, support.below(), false))
            && PortalTopology.links(mc.level).stream().noneMatch(l -> l.gun().equals(arena.gun))));
    var closed = supportPhoto("after-closure");
    verifyClosure(background, opened, closed);
    var sequence = c.readServer(p -> EntityPortalState.of(p).crossingSequence());
    c.label("Closed opening blocks movement");
    c.keys("forward");
    c.ticks(22);
    c.keys();
    c.check(c.readServer(p -> p.getZ() > 4.4 && p.getZ() < 5 && Math.abs(p.getX() - Arena.IN) < .1
        && sequence == EntityPortalState.of(p).crossingSequence()),
        "Player reaches the support and cannot cross a retired portal");
    c.stopTiming();
    PortalCommandChecks.checkOwners(arena, linked, support);
  }

  private BufferedImage supportPhoto(String name) {
    c.ticks(12);
    var image = c.frame();
    c.save(name, image);
    return image;
  }

  private void verifyClosure(BufferedImage background, BufferedImage opened, BufferedImage closed) {
    int lower = 0, openLower = 0, total = 0, remaining = 0;
    // Fixed 1824x1026 view from three blocks away. Include the rim, excluding the crosshair.
    for (int y = 290; y < 760; y++) {
      for (int x = 778; x < 1046; x++) {
        if (Math.abs(x - 912) < 38 && Math.abs(y - 513) < 38) continue;
        int reference = background.getRGB(x, y);
        total++;
        if (different(reference, closed.getRGB(x, y))) remaining++;
        // Only the lower block was present in all three shots. It isolates the visible
        // portal from the simple addition and subsequent destruction of the upper block.
        if (y > 555) {
          lower++;
          if (different(reference, opened.getRGB(x, y))) openLower++;
        }
      }
    }
    double visible = (double) openLower / lower;
    double residual = (double) remaining / total;
    c.metric("visiblePortalFraction", visible);
    c.metric("residualPortalFraction", residual);
    c.check(visible > .10, "The open portal visibly covered the intact lower block");
    c.check(residual < .06 && residual < visible * .25,
        "The former opening matches the reference wall after support removal");
  }

  private static boolean different(int a, int b) {
    // Ignore subpixel edge shifts and small lighting changes between frames.
    return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) > 48
        || Math.abs((a >> 8 & 255) - (b >> 8 & 255)) > 48
        || Math.abs((a & 255) - (b & 255)) > 48;
  }
}

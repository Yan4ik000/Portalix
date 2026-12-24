package dev.portalix.gametest.world;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import java.awt.image.BufferedImage;
import net.minecraft.core.BlockPos;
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

package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.portal.render.PortalSurfaceMesh;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.item.PortalixVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.server.portal.GunPortalRegistry;
import dev.portalix.test.TestContent;
import dev.portalix.test.mixin.PortalServerEventsAccessor;
import dev.portalix.test.mixin.PortalServerSessionAccessor;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Native through-wall marker with a visible portal as an occlusion control. */
final class PortalMarkerCase implements AutoCloseable {
  private enum Step { COVERED, HELD, OCCLUDER, EMPTY, RESTORE }
  private enum ImageState {
    WALL(rgb -> (rgb & 0xe0e0e0) == 0),
    OCCLUDER(rgb -> (rgb & 255) >= 175 && (rgb & 255) - (rgb >> 16 & 255) > 45),
    RESTORED(rgb -> (rgb >> 16 & 255) >= 96 && (rgb >> 16 & 255) >= (rgb & 255));

    final IntPredicate material;

    ImageState(IntPredicate material) { this.material = material; }
  }

  private final Minecraft client;
  private final ScenarioFrames frames;
  private final PortalSystemFixture fixture;
  private final PortalEndpoint portal;
  private final PortalEndpoint occluder;
  private final IntegratedServer server;
  private final UUID playerId;
  private final UUID occluderGun = UUID.randomUUID();
  private final BooleanSupplier portalReady;
  private final ScenarioInput input;
  private final boolean hudHidden;
  private final BlockState wall = TestContent.concrete(DyeColor.BLACK).defaultBlockState();
  private final CompletableFuture<Map<BlockPos, BlockState>> placed;
  private CompletableFuture<Void> opened;
  private CompletableFuture<Void> removed;
  private CompletableFuture<FrameCapture.Frame> capture;
  private FrameCapture.Frame coveredWithoutGun;
  private FrameCapture.Frame openWithGun;
  private PortalLink occluderLink;
  private Step step = Step.COVERED;
  private volatile double materialFraction;

  PortalMarkerCase(Minecraft client, ScenarioFrames frames, PortalSystemFixture fixture,
      PortalEndpoint portal, BooleanSupplier portalReady) {
    this.client = client;
    this.frames = frames;
    this.fixture = fixture;
    this.portal = portal;
    this.portalReady = portalReady;
    server = client.getSingleplayerServer();
    playerId = client.player.getUUID();
    input = new ScenarioInput(client);
    hudHidden = GuiAccess.hidden(client);
    if (hudHidden) RegressionGraphics.toggleHud(client);
    var center = BlockPos.containing(portal.center().add(portal.normal().scale(1.25)));
    occluder = new PortalEndpoint(portal.dimension(), portal.center().add(portal.normal().scale(2)),
        portal.normal(), portal.up(), portal.width(), portal.height());
    placed = server.submit(() -> {
      var replaced = new LinkedHashMap<BlockPos, BlockState>();
      for (var pos : BlockPos.betweenClosed(center.offset(-1, -1, 0), center.offset(1, 1, 0))) {
        replaced.put(pos.immutable(), server.overworld().getBlockState(pos));
        fixture.block(pos, wall);
      }
      return replaced;
    });
  }

  boolean tick() {
    switch (step) {
      case COVERED -> {
        if (!placed.isDone()) return false;
        coveredWithoutGun = image("world-marker-wall-empty-slot", () ->
            !RegressionGraphics.renderedHudHidden(client) && wallReady(true)
                && emptyHand(), ImageState.WALL);
        if (coveredWithoutGun == null) return false;
        input.slot(0);
        step = Step.HELD;
      }
      case HELD -> {
        var held = image("world-marker-wall-held", () -> wallReady(true) && gunReady(), ImageState.WALL);
        if (held == null) return false;
        sameCamera(coveredWithoutGun, held);
        var patch = markerPatch(held);
        int addedBlue = 0;
        for (int y = patch.y(); y < patch.y() + patch.height(); y++) {
          for (int x = patch.x(); x < patch.x() + patch.width(); x++) {
            int pixel = held.pixel(x, y), before = coveredWithoutGun.pixel(x, y);
            int blueDelta = (pixel & 255) - (before & 255);
            int redDelta = (pixel >> 16 & 255) - (before >> 16 & 255);
            int greenDelta = (pixel >> 8 & 255) - (before >> 8 & 255);
            if (blueDelta >= 30 && blueDelta > redDelta + 20 && blueDelta > greenDelta + 12)
              addedBlue++;
          }
        }
        check(addedBlue >= 8 && addedBlue * 5 >= patch.area(),
            "The held gun did not show its real marker through the opaque wall: "
                + addedBlue + "/" + patch.area());
        opened = server.submit(this::openOccluder);
        step = Step.OCCLUDER;
      }
      case OCCLUDER -> {
        if (!opened.isDone()) return false;
        opened.join();
        openWithGun = image("world-marker-nearer-portal-held", () -> occluderReady() && gunReady(), ImageState.OCCLUDER);
        if (openWithGun == null) return false;
        input.slot(1);
        step = Step.EMPTY;
      }
      case EMPTY -> {
        var empty = image("world-marker-nearer-portal-empty-slot", () ->
            emptyHand() && occluderReady(), ImageState.OCCLUDER);
        if (empty == null) return false;
        sameCamera(openWithGun, empty);
        var leak = empty.difference(openWithGun, markerPatch(empty), 24);
        check(leak.changedFraction() <= .15,
            "The distant marker showed through the nearer visible portal surface: " + leak);
        restoreWorld();
        close();
        step = Step.RESTORE;
      }
      case RESTORE -> {
        if (!removed.isDone()) return false;
        removed.join();
        return image("world-marker-restored", () -> wallReady(false) && portalReady.getAsBoolean()
            && PortalOpeningReadiness.fullyClosed(occluderLink) && emptyHand(), ImageState.RESTORED) != null;
      }
    }
    return false;
  }

  String diagnostics() {
    return "marker " + step + ", gun=" + gunReady() + ", slot="
        + client.player.getInventory().getSelectedSlot() + ", HUD hidden=" + GuiAccess.hidden(client)
        + ", wall=" + (placed.isDone() && wallReady(true))
        + ", restored=" + (removed != null && removed.isDone() && wallReady(false))
        + ", material fraction=" + materialFraction;
  }

  private boolean wallReady(boolean covered) {
    return client.levelRenderer.hasRenderedAllSections() && placed.join().entrySet().stream()
        .allMatch(entry -> client.level.getBlockState(entry.getKey()).equals(covered ? wall : entry.getValue()));
  }

  private boolean gunReady() {
    return GunEquipReadiness.ready(client, fixture.gunId(), PortalixVariant.STANDARD);
  }

  private boolean emptyHand() {
    return client.player.getMainHandItem().isEmpty() && PortalixClient.displayedGun().isEmpty();
  }

  private boolean occluderReady() {
    occluderLink = PortalTopology.links(client.level).stream()
        .filter(link -> link.gun().equals(occluderGun) && link.entrance().endpoint().equals(occluder))
        .findFirst().orElse(null);
    return occluderLink != null && PortalSceneManager.hasRenderedView(occluderLink)
        && PortalOpeningReadiness.fullyOpen(occluderLink) && PortalViewTerrainReadiness.complete(occluderLink);
  }

  private void openOccluder() {
    var exit = new PortalEndpoint(portal.dimension(), portal.center().add(portal.right().scale(8)),
        portal.normal(), portal.up(), portal.width(), portal.height());
    var support = BlockPos.containing(exit.center().subtract(exit.normal().scale(.5)).add(0, -.5, 0));
    fixture.fill(support, support.above(), wall);
    fixture.fill(support.south(), support.south().above(), Blocks.AIR.defaultBlockState());
    var registry = registry();
    var player = server.getPlayerList().getPlayer(playerId);
    check(registry.apply(player, occluderGun, PortalColor.BLUE, occluder, PortalixVariant.STANDARD, () -> true)
        && registry.apply(player, occluderGun, PortalColor.ORANGE, exit, PortalixVariant.STANDARD, () -> true),
        "The closer portal fixture failed native placement validation");
  }

  private void restoreWorld() {
    var before = placed.join();
    removed = server.submit(() -> {
      registry().clear(occluderGun);
      before.forEach(fixture::block);
    });
  }

  private static GunPortalRegistry registry() {
    var session = PortalServerEventsAccessor.portalix$session();
    return ((PortalServerSessionAccessor) (Object) session).portalix$registry();
  }

  private FrameCapture.Frame image(String name, BooleanSupplier ready, ImageState expected) {
    if (capture == null) {
      capture = frames.reservedCheckpoint(name, ready, frame -> {
        // This patch alternates between black concrete, nearer sky and the original warm-lit room.
        materialFraction = frame.statistics(patch(frame, .20f, .24f, .25f, .28f), expected.material).fraction();
        return materialFraction >= .75;
      });
    }
    if (!capture.isDone()) return null;
    var frame = capture.join();
    capture = null;
    return frame;
  }

  private FrameCapture.Region markerPatch(FrameCapture.Frame frame) {
    // The side of the marker ring lies inside the nearer aperture and away from the HUD reticle.
    return patch(frame, .88f, .34f, .94f, .44f);
  }

  private FrameCapture.Region patch(FrameCapture.Frame frame, float u0, float v0, float u1, float v1) {
    var left = PortalSurfaceMesh.point(portal, u0, v0);
    var right = PortalSurfaceMesh.point(portal, u1, v1);
    return frame.project(new AABB(left, right).inflate(.001)).orElseThrow(
        () -> new AssertionError("Marker fixture sample lies outside the actual frame"));
  }

  private static void sameCamera(FrameCapture.Frame first, FrameCapture.Frame second) {
    check(first.cameraPosition().distanceTo(second.cameraPosition()) < .002
        && Math.abs(first.cameraYaw() - second.cameraYaw()) < .05
        && Math.abs(first.cameraPitch() - second.cameraPitch()) < .05,
        "The camera moved during the marker comparison");
  }

  @Override
  public void close() {
    if (GuiAccess.hidden(client) != hudHidden) RegressionGraphics.toggleHud(client);
    if (opened != null && removed == null && !server.isShutdown()) restoreWorld();
  }
}

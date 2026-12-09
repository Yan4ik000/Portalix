package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.resource.ModAssetLoader;
import dev.portalix.test.TestContent;
import dev.portalix.test.client.mixin.PortalRenderSceneAccessor;
import dev.portalix.test.client.mixin.PortalSceneManagerAccessor;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.HitResult;

final class ResourcesSystemScene extends PortalPreparedScene {
  private enum Step { PREPARE, BEFORE, WITHOUT_CLOUDS, DRAIN, RELOAD, WITHOUT_SHADERS, REBUILT, MUTATE, AFTER, DONE }
  private Step step = Step.PREPARE;
  private CompletableFuture<FrameCapture.Frame> screenshot;
  private CompletableFuture<Void> reload;
  private CompletableFuture<Void> mutation;
  private FrameCapture.Frame before;
  private FrameCapture.Frame reloaded;
  private CloudRenderer.TextureData originalClouds;
  private long cloudRemovalFrame;
  private Path resourcePack;
  private ClientRegressionRunner.ShaderEnvironment shaders;
  private PortalTerrainUploadProbe uploads;
  private int age;

  ResourcesSystemScene(Minecraft client, ScenarioFrames frames) {
    super(client, frames);
  }

  @Override public boolean tick() {
    check(++age < 600, "Resource reload timed out at " + step);
    switch (step) {
      case PREPARE -> {
        if (prepare(224, 512, 2)) {
          if (IrisShaders.active()) {
            shaders = java.util.ServiceLoader.load(ClientRegressionRunner.ShaderEnvironment.class)
                .findFirst().orElseThrow();
            // Iris resolves the selected block material when the crosshair points at the support wall.
            client.player.setXRot(-15);
          }
          next(Step.BEFORE);
        }
      }
      case BEFORE -> {
        if (screenshot == null) screenshot = frames.reservedCheckpoint("resources-before", this::bothViewsRendered);
        if (!screenshot.isDone()) return false;
        before = screenshot.join();
        var marker = arrangement.markers().getFirst();
        before.assertMaterial(before.project(arrangement.imageBounds(marker.bounds())).orElseThrow(),
            FrameCapture.Material.RED, .05, 1);
        check(ModResourceReload.bundledPortalShaders(), "Bundled portal shaders must enable bounded rendering");
        var clouds = MinecraftRenderAccess.clouds(client.levelRenderer);
        originalClouds = clouds.texture;
        check(originalClouds != null, "The resource scene needs a loaded cloud texture");
        assertPortalClouds(originalClouds);
        clouds.texture = null;
        clouds.markForRebuild();
        cloudRemovalFrame = frames.submittedFrames();
        screenshot = null;
        next(Step.WITHOUT_CLOUDS);
      }
      case WITHOUT_CLOUDS -> {
        if (frames.submittedFrames() == cloudRemovalFrame || !bothViewsRendered()) return false;
        assertPortalClouds(null);
        next(Step.DRAIN);
      }
      case DRAIN -> {
        if (!frames.pause()) return false;
        selectResourcePack();
        observeMarkerUploads();
        reload = client.reloadResourcePacks();
        next(Step.RELOAD);
      }
      case RELOAD -> {
        if (!reload.isDone() || RegressionGraphics.hasOverlay(client)) return false;
        reload.join();
        check(!ModResourceReload.bundledPortalShaders(),
            "Overriding the shared portal shader include did not disable bounded rendering");
        if (shaders != null) {
          shaders.prepareFirstShaderEnable();
          next(Step.WITHOUT_SHADERS);
        } else next(Step.REBUILT);
      }
      case WITHOUT_SHADERS -> {
        if (screenshot == null) screenshot = frames.reservedCheckpoint("resources-shaders-off", this::bothViewsRendered);
        if (!screenshot.isDone()) return false;
        screenshot.join();
        screenshot = null;
        check(!IrisShaders.active(), "Iris kept the shader pipeline active after disabling shaders");
        check(client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK,
            "The shader toggle needs a selected block in view");
        observeMarkerUploads();
        shaders.enableShaders();
        shaders.verify();
        next(Step.REBUILT);
      }
      case REBUILT -> {
        if (screenshot == null) {
          var marker = arrangement.imageBounds(arrangement.markers().getFirst().bounds());
          screenshot = frames.reservedCheckpoint("resources-reloaded", () -> terrainReady(DyeColor.RED),
              frame -> frame.statistics(frame.project(marker).orElseThrow(), FrameCapture.Material.RED).fraction() >= .05);
        }
        if (!screenshot.isDone()) return false;
        reloaded = screenshot.join();
        screenshot = null;
        observeMarkerUploads();
        mutation = originalServer.submit(() -> {
          var box = arrangement.markers().getFirst().bounds();
          fixture.fill(BlockPos.containing(box.minX, box.minY, box.minZ),
              BlockPos.containing(box.maxX - .01, box.maxY - .01, box.maxZ - .01),
              TestContent.concrete(DyeColor.MAGENTA).defaultBlockState());
        });
        next(Step.MUTATE);
      }
      case MUTATE -> {
        if (!mutation.isDone()) return false;
        mutation.join();
        if (!terrainReady(DyeColor.MAGENTA)) return false;
        frames.monitor(true);
        next(Step.AFTER);
      }
      case AFTER -> {
        if (screenshot == null) screenshot = frames.reservedCheckpoint("resources-after", () -> terrainReady(DyeColor.MAGENTA));
        if (!screenshot.isDone()) return false;
        var image = screenshot.join();
        var box = arrangement.imageBounds(arrangement.markers().getFirst().bounds());
        var region = image.project(box).orElseThrow();
        image.assertMaterial(region, FrameCapture.Material.MAGENTA, .05, 1);
        var sinceBefore = image.difference(before, region, 24);
        var sinceReload = image.difference(reloaded, region, 24);
        check(sinceBefore.changedFraction() > .1, "Reloaded portal retained its old image: " + sinceBefore);
        check(sinceReload.changedFraction() > .1, "Remote block update did not change the rebuilt image: " + sinceReload);
        var clouds = MinecraftRenderAccess.clouds(client.levelRenderer).texture;
        check(clouds != null && clouds.width() == 4 && clouds.height() == 2
                && Arrays.stream(clouds.cells()).allMatch(cell -> cell == 0),
            "The transparent resource-pack PNG was not decoded as an empty cloud layer");
        assertPortalClouds(clouds);
        uploads.close();
        uploads = null;
        next(Step.DONE);
      }
      case DONE -> { return true; }
    }
    return step == Step.DONE;
  }

  private void assertPortalClouds(CloudRenderer.TextureData expected) {
    var clouds = portalClouds();
    check(clouds.size() == 2, "Expected two rendered portal views");
    for (var view : clouds) {
      var texture = view.texture;
      check(expected == null ? texture == null : texture != null
              && texture.width() == expected.width() && texture.height() == expected.height()
              && Arrays.equals(texture.cells(), expected.cells()),
          "Portal renderer did not adopt the current cloud texture data");
    }
  }

  private List<CloudRenderer> portalClouds() {
    return PortalSceneManagerAccessor.portalix$scenes().entrySet().stream()
        .filter(entry -> entry.getKey().size() == 1 && entry.getKey().getFirst().gun().equals(fixture.gunId()))
        .map(entry -> (PortalRenderSceneAccessor) entry.getValue()).filter(PortalRenderSceneAccessor::portalix$rendered)
        .map(scene -> MinecraftRenderAccess.clouds(scene.portalix$renderer())).toList();
  }

  private boolean bothViewsRendered() {
    return portalClouds().size() == 2;
  }

  private void selectResourcePack() {
    try {
      var directory = Files.createDirectories(client.getResourcePackDirectory());
      resourcePack = Files.createTempFile(directory, "portalix-test-resources-", ".zip");
      try (var zip = new ZipOutputStream(Files.newOutputStream(resourcePack))) {
        var version = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
        var metadata = """
            {"pack":{"description":"Portalix resource reload regression","min_format":[%1$d,%2$d],"max_format":[%1$d,%2$d]}}
            """.formatted(version.major(), version.minor());
        zip.putNextEntry(new ZipEntry("pack.mcmeta"));
        zip.write(metadata.getBytes(StandardCharsets.UTF_8));
        zip.putNextEntry(new ZipEntry("assets/minecraft/textures/environment/clouds.png"));
        ImageIO.write(new BufferedImage(4, 2, BufferedImage.TYPE_INT_ARGB), "png", zip);
        var shader = "assets/portalix/shaders/include/portal_vertex.glsl";
        zip.putNextEntry(new ZipEntry(shader));
        try (var bundled = ModAssetLoader.open("/" + shader)) {
          bundled.transferTo(zip);
        }
        zip.write("\n// Override the shared portal shader include.\n".getBytes(StandardCharsets.UTF_8));
      }
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
    var packs = client.getResourcePackRepository();
    packs.reload();
    check(packs.addPack("file/" + resourcePack.getFileName()), "Minecraft did not select the regression resource pack");
  }

  private void observeMarkerUploads() {
    if (uploads != null) uploads.close();
    uploads = new PortalTerrainUploadProbe(arrangement.markers().getFirst().bounds());
  }

  private boolean terrainReady(DyeColor expected) {
    var marker = BlockPos.containing(arrangement.markers().getFirst().bounds().getCenter());
    return client.level.getBlockState(marker).equals(TestContent.concrete(expected).defaultBlockState())
        && client.levelRenderer.hasRenderedAllSections()
        && bothViewsRendered()
        && openEntrances().anyMatch(link -> PortalViewTerrainReadiness.complete(link) && uploads.complete(link));
  }

  @Override public CompletableFuture<Void> cleanup() {
    var clouds = MinecraftRenderAccess.clouds(client.levelRenderer);
    if (originalClouds != null && clouds.texture == null) {
      clouds.texture = originalClouds;
      clouds.markForRebuild();
    }
    if (uploads != null) uploads.close();
    if (shaders != null && !IrisShaders.active()) shaders.enableShaders();
    var world = super.cleanup();
    if (resourcePack == null) return world;
    var packs = client.getResourcePackRepository();
    boolean selected = packs.removePack("file/" + resourcePack.getFileName());
    var restored = selected ? client.reloadResourcePacks() : CompletableFuture.completedFuture(null);
    return CompletableFuture.allOf(world, restored).whenComplete((unused, failure) -> {
      try {
        Files.deleteIfExists(resourcePack);
      } catch (IOException error) {
        throw new UncheckedIOException(error);
      }
    });
  }

  @Override public List<String> passed() {
    if (step != Step.DONE) return List.of();
    var checks = new ArrayList<>(List.of(
        "resources/native resource reload displays fresh remote world changes",
        "resources/two portal views follow cloud texture removal and a transparent resource pack",
        "resources/shared portal shader override disables bounded rendering"));
    if (shaders != null) checks.add("resources/live portals reopen when shaders are enabled with a block selected");
    return checks;
  }

  private void next(Step next) { step = next; age = 0; }
}

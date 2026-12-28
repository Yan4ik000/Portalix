package dev.portalix.client;

import dev.portalix.PortalixMod;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.particle.ParticleMaterialLibrary;
import dev.portalix.client.particle.PortalParticleSystem;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.scene.PortalSceneWarmup;
import dev.portalix.client.portal.terrain.PortalDistanceSort;
import dev.portalix.client.render.ParticleRenderTypes;
import dev.portalix.client.render.PortalShader;
import dev.portalix.resource.ModAssetLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public final class ModResourceReload extends SimplePreparableReloadListener<ModResourceReload.Prepared> {
  private static boolean vanillaParticleTransform;

  private ModResourceReload() {}

  static void register() {
    ClientPlatform.INSTANCE.registerReloadListener(PortalixMod.id("resources"), new ModResourceReload());
  }

  static void load() {
    ParticleRenderTypes.clear();
    GunModels.load();
    ParticleMaterialLibrary.reloadRenderers();
  }

  public static boolean vanillaParticleTransform() {
    return vanillaParticleTransform;
  }

  public static boolean bundledPortalShaders() {
    return PortalShader.sources().portals();
  }

  public static boolean bundledParticleShaders() {
    return PortalShader.sources().particles();
  }

  public static boolean bundledPortalParticleTransform() {
    return PortalShader.sources().portalParticles();
  }

  public static boolean bundledPortalRefraction() {
    return false;
  }

  record Prepared(PortalShader.Sources programs, boolean vanillaParticles) {}

  private static boolean vanilla(ResourceManager resources, String path) {
    return resources.getResource(ResourceLocation.withDefaultNamespace(path))
        .map(shader -> shader.sourcePackId().equals("vanilla")).orElse(false);
  }

  private static byte[] read(ResourceManager resources, ResourceLocation id) {
    try (var stream = resources.open(id)) {
      return stream.readAllBytes();
    } catch (IOException failure) {
      throw new UncheckedIOException("Cannot read " + id, failure);
    }
  }

  private static boolean bundled(Map<ResourceLocation, byte[]> files, String... paths) {
    for (String path : paths) {
      var active = files.get(PortalixMod.id(path));
      if (active == null) return false;
      try (var original = ModAssetLoader.open("/assets/portalix/" + path)) {
        if (!Arrays.equals(active, original.readAllBytes())) return false;
      } catch (IOException ignored) {
        return false;
      }
    }
    return true;
  }

  @Override
  protected Prepared prepare(ResourceManager resources, ProfilerFiller profiler) {
    PortalParticleSystem.loadResources();
    PortalSceneWarmup.prepare();
    PortalDistanceSort.warmup();
    // Includes are shared by multiple stages. Compare those same bytes to the
    // bundled transforms before deciding whether bounded passes are safe.
    var files = new HashMap<ResourceLocation, byte[]>();
    var programs = PortalShader.prepare(id -> files.computeIfAbsent(id, key -> read(resources, key)),
        IrisShaders.available());
    // A resource pack can redirect the vertex stage without replacing particle.vsh.
    boolean vanillaParticles = vanilla(resources, "shaders/core/particle.json")
        && vanilla(resources, "shaders/core/particle.vsh");
    boolean shared = bundled(files, "shaders/include/color_space.glsl");
    var sources = new PortalShader.Sources(programs,
        shared && bundled(files, "shaders/core/shot_light_composite.vsh", "shaders/core/effect_particle.vsh",
            "shaders/core/effect_particle.fsh", "shaders/core/shot_light_composite.fsh",
            "shaders/include/particle_light.glsl"),
        shared && bundled(files, "shaders/core/portal_particle.vsh"),
        shared && bundled(files, "shaders/core/portal.fsh", "shaders/core/portal.vsh",
            "shaders/include/portal_vertex.glsl", "shaders/include/portal_surface.glsl",
            "shaders/include/portal_transforms.glsl"));
    return new Prepared(sources, vanillaParticles);
  }

  @Override
  protected void apply(Prepared prepared, ResourceManager resources, ProfilerFiller profiler) {
    // The first linked view resolves held-item overrides for entity clipping.
    // Initialize the legacy property registry on the client thread during reload.
    try {
      MethodHandles.lookup().ensureInitialized(ItemProperties.class);
    } catch (IllegalAccessException error) {
      throw new IllegalStateException(error);
    }
    PortalShader.load(prepared.programs);
    vanillaParticleTransform = prepared.vanillaParticles;
    PortalSceneManager.clear();
    load();
    var textures = Minecraft.getInstance().getTextureManager();
    var portalixTextures = resources.listResources("textures", id ->
        id.getNamespace().equals(PortalixMod.MOD_ID)
            && !id.getPath().startsWith("textures/model/")
            && id.getPath().endsWith(".png"));
    for (var id : portalixTextures.keySet()) textures.getTexture(id);
    GunModels.view().warmup();
    GunModels.world().warmup();
  }
}

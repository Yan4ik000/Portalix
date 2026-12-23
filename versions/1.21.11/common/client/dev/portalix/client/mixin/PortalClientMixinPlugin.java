package dev.portalix.client.mixin;

import dev.portalix.client.compat.asyncparticles.AsyncParticlesCompatibility;
import dev.portalix.client.compat.iris.IrisRenderVersions;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumRenderVersions;
import dev.portalix.platform.ModPresence;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.launch.MixinInitialisationError;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class PortalClientMixinPlugin implements IMixinConfigPlugin {
  private static final Set<String> SHARED_IRIS_MIXINS = Set.of(
      "IrisBiomeUniformsMixin",
      "IrisCameraDistanceMixin",
      "IrisDepthTargetMixin",
      "IrisEffectDrawMixin",
      "IrisEyeBrightnessMixin",
      "IrisFailedPipelineMixin",
      "IrisPortalHandMixin",
      "IrisPortalPipelineMixin",
      "IrisPreviousCameraMixin",
      "IrisPreviousMatrixMixin",
      "IrisPrewarmTargetMixin",
      "IrisSceneFormatMixin",
      "IrisShadowClipMixin",
      "IrisShadowEntitiesMixin",
      "IrisShadowPassContextMixin",
      "IrisShadowReceiversMixin",
      "IrisSodiumRegionViewsMixin",
      "IrisTextureScaleMixin",
      "IrisVanillaSceneMixin",
      "PipelineManagerAccessor");

  private static final Set<String> SHARED_COLLECTOR_MIXINS = Set.of(
      "LevelRendererAccessor",
      "NormalPlanesAccessor",
      "SodiumBspReuseMixin",
      "SodiumFallbackTraversalMixin",
      "SodiumFogMixin",
      "SodiumFrustumMixin",
      "SodiumPaletteReadViewMixin",
      "SodiumPaletteSnapshotMixin",
      "SodiumProjectionMixin",
      "SodiumSnapshotCacheMixin",
      "ViewportAccessor");

  private static final Set<String> ASYNC_MAP_REPLACEMENTS = Set.of(
      "SodiumCullSchedulingMixin",
      "SodiumFallbackCollectorMixin",
      "SodiumInitialSorterMixin",
      "SodiumMeshSortReuseMixin",
      "SodiumQueuedSectionsMixin",
      "SodiumSectionCacheInvalidationMixin",
      "SodiumSectionStorageMixin",
      "SodiumViewSortingMixin",
      "SodiumSorterPlanesMixin",
      "SodiumViewTriggersMixin");

  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.entityculling."))
      return ModPresence.INSTANCE.isLoaded("entityculling");
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.asyncparticles.")) {
      return AsyncParticlesCompatibility.isSupported()
          && AsyncParticlesCompatibility.supportsTarget(targetClassName);
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.iris.")) {
      if (!IrisShaders.available()) return false;
      if (mixinClassName.contains(".iris.nativebackend.")) return IrisRenderVersions.NATIVE_BACKEND;
      if (IrisRenderVersions.NATIVE_BACKEND)
        return SHARED_IRIS_MIXINS.contains(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
      if (mixinClassName.endsWith(".IrisSectionCollectorShadersMixin")
          || mixinClassName.endsWith(".IrisSectionCollectorBatchMixin"))
        return SodiumRenderVersions.SECTION_COLLECTORS;
      if (mixinClassName.endsWith(".IrisSodiumShadersMixin") && SodiumRenderVersions.SECTION_COLLECTORS
          && classPresent("dev.portalix.client.mixin.compat.iris.IrisSectionCollectorShadersMixin")) return false;
      return !mixinClassName.endsWith(".IrisSodiumBatchScopeMixin") || ModPresence.INSTANCE.isLoaded("sodium");
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.terrain.vanilla.")) {
      return !ModPresence.INSTANCE.isLoaded("sodium");
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.sodium.")
        || mixinClassName.startsWith("dev.portalix.neoforge.mixin.compat.sodium.")) {
      if (!ModPresence.INSTANCE.isLoaded("sodium")) return false;
      if (mixinClassName.contains(".sodium.v08."))
        return SodiumRenderVersions.SECTION_COLLECTORS || SodiumRenderVersions.ASYNC_SECTION_MAP;
      if (SodiumRenderVersions.SECTION_COLLECTORS)
        return SHARED_COLLECTOR_MIXINS.contains(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
      if (mixinClassName.contains(".sodium.v090.")) return SodiumRenderVersions.ASYNC_SECTION_MAP;
      if (SodiumRenderVersions.ASYNC_SECTION_MAP) {
        String name = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        if (ASYNC_MAP_REPLACEMENTS.contains(name)) return false;
      }
      if (targetClassName.contains(".arena.") && !classPresent(targetClassName)) return false;
      if (mixinClassName.endsWith("SodiumRegionBuffersMixin")) {
        boolean legacy = classPresent("net.caffeinemc.mods.sodium.client.gpu.arena.GlBufferArena")
            || classPresent("net.caffeinemc.mods.sodium.client.gl.arena.GlBufferArena");
        return legacy == mixinClassName.endsWith(".LegacySodiumRegionBuffersMixin");
      }
      if (mixinClassName.endsWith(".SodiumTerrainProgramInvoker") || mixinClassName.endsWith(".SodiumFogProgramMixin")) {
        boolean fogParameters = classPresent(targetClassName + "$ShaderCompilationParameters");
        return mixinClassName.endsWith(".SodiumFogProgramMixin") == fogParameters;
      }
      if (mixinClassName.endsWith(".SodiumSharedArenaMixin") && targetClassName.contains(".gpu.arena.")) {
        return targetClassName.endsWith(".BufferArena") == bufferArenaClosesStorage();
      }
      return true;
    }
    return true;
  }

  private static boolean classPresent(String name) {
    return PortalClientMixinPlugin.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null;
  }

  private static boolean bufferArenaClosesStorage() {
    String path = "net/caffeinemc/mods/sodium/client/gpu/arena/BufferArena.class";
    try (var bytes = ModPresence.INSTANCE.openResource("sodium", path)) {
      if (bytes == null) throw new IllegalStateException("Missing Sodium class " + path);
      var arena = new ClassNode();
      new ClassReader(bytes).accept(arena, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
      return arena.methods.stream().anyMatch(method -> method.name.equals("close") && method.desc.equals("()V"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void onLoad(String mixinPackage) {
    String sodium = ModPresence.INSTANCE.version("sodium");
    if (sodium != null && !SodiumRenderVersions.isStable(sodium)) {
      String message = "Portalix requires a stable Sodium release. Found Sodium " + sodium
          + ". Install a stable release for your Minecraft version or remove Sodium.";
      LoggerFactory.getLogger("Portalix").error(message);
      throw new MixinInitialisationError(message);
    }
  }

  @Override
  public String getRefMapperConfig() {
    return null;
  }

  @Override
  public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

  @Override
  public List<String> getMixins() {
    return null;
  }

  @Override
  public void preApply(
      String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

  @Override
  public void postApply(
      String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}

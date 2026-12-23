package dev.portalix.client.mixin;

import dev.portalix.client.compat.asyncparticles.AsyncParticlesCompatibility;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumRenderVersions;
import dev.portalix.platform.ModPresence;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.launch.MixinInitialisationError;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class PortalClientMixinPlugin implements IMixinConfigPlugin {
  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    if (mixinClassName.endsWith(".PortalParticleOrientationMixin"))
      return !ModPresence.INSTANCE.isLoaded("asyncparticles");
    if (mixinClassName.endsWith(".PortalParticleEngineMixin")
        || mixinClassName.endsWith(".PortalParticleQuadMixin")) {
      // NeoForge and replacement particle engines have their own culling paths.
      return ModPresence.INSTANCE.loaderId().equals("fabric")
          && !ModPresence.INSTANCE.isLoaded("sodium") && !ModPresence.INSTANCE.isLoaded("asyncparticles");
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.entityculling."))
      return ModPresence.INSTANCE.isLoaded("entityculling");
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.asyncparticles.")) {
      return AsyncParticlesCompatibility.isSupported()
          && AsyncParticlesCompatibility.supportsTarget(targetClassName);
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.iris.")) {
      return IrisShaders.available();
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.terrain.vanilla.")) {
      return !ModPresence.INSTANCE.isLoaded("sodium");
    }
    if (mixinClassName.startsWith("dev.portalix.client.mixin.compat.sodium.")) {
      if (!ModPresence.INSTANCE.isLoaded("sodium")) return false;
      if (mixinClassName.endsWith(".SodiumLegacyListsMixin") || mixinClassName.endsWith(".SodiumLegacyIndicesMixin"))
        return !SodiumRenderVersions.SECTION_COLLECTORS;
      if (mixinClassName.endsWith(".SodiumTreeCollectorMixin")) return SodiumRenderVersions.SECTION_COLLECTORS;
      if (mixinClassName.endsWith(".SodiumSectionCollectorMixin"))
        return targetClassName.endsWith(".SectionCollector") == SodiumRenderVersions.SECTION_COLLECTORS;
      return true;
    }
    return true;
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

package dev.portalix.test.mixin;

import dev.portalix.platform.ModPresence;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class RegressionMixinPlugin implements IMixinConfigPlugin {
  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    if (mixinClassName.endsWith("RegressionWorldBorderMixin"))
      return !ModPresence.INSTANCE.isLoaded("sodium");
    if (mixinClassName.endsWith("RegressionSodiumTerrainBudgetMixin"))
      return ModPresence.INSTANCE.isLoaded("sodium") && getClass().getClassLoader().getResource(
          "net/caffeinemc/mods/sodium/client/render/chunk/lists/SectionCollector.class") == null;
    return !mixinClassName.endsWith("RegressionSodiumTerrainUploadMixin")
        || ModPresence.INSTANCE.isLoaded("sodium");
  }

  @Override public void onLoad(String mixinPackage) {}
  @Override public String getRefMapperConfig() { return null; }
  @Override public void acceptTargets(Set<String> targets, Set<String> otherTargets) {}
  @Override public List<String> getMixins() { return null; }
  @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
  @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}

package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.TreeSectionCollector;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = SectionCollector.class, remap = false)
abstract class SodiumSectionCollectorMixin {
  @Shadow @Final private int frame;

  @Inject(method = "visit(Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;I)V", at = @At("HEAD"))
  private void portalix$recordVisibility(RenderSection section, int flags, CallbackInfo callback) {
    var view = SodiumSceneView.culling();
    boolean tree = (Object) this instanceof TreeSectionCollector;
    if (view != null) {
      if (tree) view.markTraversed(section);
      view.addVisible(section, flags);
    } else if (tree && !IrisShaders.shadowPass()) {
      // Tree traversal bypasses the occlusion graph's per-section visibility stamps.
      section.setLastVisibleFrame(frame);
    }
  }
}

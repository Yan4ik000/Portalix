package dev.portalix.client.mixin.terrain.vanilla;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.SectionOcclusionGraph$SectionToNodeMap")
abstract class TerrainGraphStorageMixin {
  @Shadow @Final private SectionOcclusionGraph.Node[] nodes;

  // Portal views share stable indices. Only indices beyond the dense vanilla array need pages.
  @Unique private static final int PORTALIX_PAGE_BITS = 10;
  @Unique private static final int PORTALIX_PAGE_SIZE = 1 << PORTALIX_PAGE_BITS;

  @Unique
  private final Int2ObjectOpenHashMap<SectionOcclusionGraph.Node[]> portalix$pages =
      new Int2ObjectOpenHashMap<>();

  @Inject(method = "put", at = @At("HEAD"), cancellable = true)
  private void portalix$put(
      SectionRenderDispatcher.RenderSection section,
      SectionOcclusionGraph.Node node,
      CallbackInfo ci) {
    if (section.index < nodes.length) return;
    int page = section.index >>> PORTALIX_PAGE_BITS;
    var entries = portalix$pages.get(page);
    if (entries == null) {
      entries = new SectionOcclusionGraph.Node[PORTALIX_PAGE_SIZE];
      portalix$pages.put(page, entries);
    }
    entries[section.index & (PORTALIX_PAGE_SIZE - 1)] = node;
    ci.cancel();
  }

  @Inject(method = "get", at = @At("HEAD"), cancellable = true)
  private void portalix$get(
      SectionRenderDispatcher.RenderSection section,
      CallbackInfoReturnable<SectionOcclusionGraph.Node> cir) {
    if (section.index < nodes.length) return;
    var entries = portalix$pages.get(section.index >>> PORTALIX_PAGE_BITS);
    var node = entries == null ? null : entries[section.index & (PORTALIX_PAGE_SIZE - 1)];
    cir.setReturnValue(node != null && node.section == section ? node : null);
  }
}

package dev.portalix.client.mixin.compat.sodium;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.client.compat.sodium.SodiumTerrainPipelines;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumWorldPipelinesMixin implements SodiumTerrainPipelines {
  @Shadow private RenderSectionManager renderSectionManager;

  @Override
  public void portalix$visitTerrainPipelines(Consumer<RenderPipeline> visitor) {
    if (renderSectionManager != null)
      ((SodiumTerrainPipelines) renderSectionManager.getChunkRenderer()).portalix$visitTerrainPipelines(visitor);
  }
}

package dev.portalix.client.mixin.compat.sodium;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.client.compat.sodium.SodiumTerrainProgram;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.oit.OitStage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class SodiumFogProgramMixin implements SodiumTerrainProgram {
  @Shadow protected RenderPipeline activeProgram;
  @Shadow protected abstract void begin(TerrainRenderPass pass, @Nullable OitStage stage);

  @Override
  public RenderPipeline portalix$program(TerrainRenderPass pass, @Nullable OitStage stage) {
    var previous = activeProgram;
    try {
      begin(pass, stage);
      return activeProgram;
    } finally {
      activeProgram = previous;
    }
  }
}

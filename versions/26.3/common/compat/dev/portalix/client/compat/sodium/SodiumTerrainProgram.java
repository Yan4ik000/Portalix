package dev.portalix.client.compat.sodium;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.oit.OitStage;
import org.jspecify.annotations.Nullable;

public interface SodiumTerrainProgram {
  RenderPipeline portalix$program(TerrainRenderPass pass, @Nullable OitStage stage);
}

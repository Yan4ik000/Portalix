package dev.portalix.client.mixin.terrain.vanilla;

import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CompiledSection.class)
public interface TerrainCompiledMeshMixin {
  @Accessor("transparencyState")
  MeshData.SortState portalix$sortState();
}

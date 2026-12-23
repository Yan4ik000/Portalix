package dev.portalix.client.mixin.terrain.vanilla;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.portal.terrain.PortalSortSpace;
import dev.portalix.client.portal.terrain.PortalTerrainBufferAccess;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VertexBuffer.class)
abstract class TerrainVertexBufferMixin implements PortalTerrainBufferAccess {
  @Shadow private int indexBufferId;
  @Shadow private RenderSystem.@Nullable AutoStorageIndexBuffer sequentialIndices;
  @Shadow private VertexFormat.IndexType indexType;
  @Shadow private VertexFormat.Mode mode;
  @Shadow private int indexCount;
  @Unique private @Nullable PortalSortSpace portalix$sortSpace;

  @Override
  public @Nullable PortalSortSpace portalix$sortSpace() {
    return portalix$sortSpace;
  }

  @Override
  public void portalix$sortSpace(PortalSortSpace space) {
    portalix$sortSpace = space;
  }

  @Override
  public int portalix$indexBuffer() {
    return sequentialIndices == null && indexCount > 0 ? indexBufferId : -1;
  }

  @Override
  public void portalix$indexBuffer(int id) {
    indexBufferId = id;
  }

  @Override
  public boolean portalix$matches(MeshData.SortState state) {
    // A replacement upload can precede publication of the new CompiledSection.
    // Never draw indices from a different mesh or replace shared sequential indices.
    return portalix$indexBuffer() > 0 && mode == VertexFormat.Mode.QUADS
        && indexType == state.indexType() && indexCount == state.centroids().length * 6;
  }
}

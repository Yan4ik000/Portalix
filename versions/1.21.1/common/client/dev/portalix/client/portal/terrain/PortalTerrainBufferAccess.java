package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.vertex.MeshData;
import org.jspecify.annotations.Nullable;

/** Access to the translucent layer's element buffer when switching cameras. */
public interface PortalTerrainBufferAccess {
  @Nullable PortalSortSpace portalix$sortSpace();

  void portalix$sortSpace(PortalSortSpace space);

  int portalix$indexBuffer();

  void portalix$indexBuffer(int id);

  boolean portalix$matches(MeshData.SortState state);

  default boolean portalix$needsPrimaryOrder() {
    var space = portalix$sortSpace();
    return space != null && space != PortalSortSpace.current() && portalix$indexBuffer() > 0;
  }
}

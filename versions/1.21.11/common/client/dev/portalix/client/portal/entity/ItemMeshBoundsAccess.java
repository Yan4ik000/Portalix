package dev.portalix.client.portal.entity;

import java.util.function.Supplier;
import org.joml.Vector3fc;

public interface ItemMeshBoundsAccess {
  void portalix$meshExtents(Supplier<Vector3fc[]> extents);
}

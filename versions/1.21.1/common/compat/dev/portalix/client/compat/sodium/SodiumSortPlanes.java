package dev.portalix.client.compat.sodium;

import org.joml.Vector3dc;

public interface SodiumSortPlanes {
  float[][] portalix$sortPlanes();
  Vector3dc portalix$nativeEye();
  void portalix$nativeEye(Vector3dc eye);
}

package dev.portalix.client.portal;

import java.util.UUID;

// The first equality check happens when the second portal arrives. Avoid
// bootstrapping the record's comparison on the frame that links the pair.
record PortalVisualKey(UUID gun, boolean orange) {
  @Override public boolean equals(Object other) {
    return other instanceof PortalVisualKey key && orange == key.orange && gun.equals(key.gun);
  }

  @Override public int hashCode() {
    return 31 * gun.hashCode() + Boolean.hashCode(orange);
  }
}

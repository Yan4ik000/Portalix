package dev.portalix.network.gun;

public enum GunEventKind {
  FIRE_BLUE,
  FIRE_ORANGE,
  GRABBED,
  RELEASED,
  RESET,
  GRAB_FAILED,
  THROWN,
  WATER_RESET,
  WATER_RESET_WITH_RELEASE,
  PORTAL_CLOSED;

  public static GunEventKind fire(boolean orange) {
    return orange ? FIRE_ORANGE : FIRE_BLUE;
  }

  public boolean waterReset() {
    return this == WATER_RESET || this == WATER_RESET_WITH_RELEASE;
  }
}

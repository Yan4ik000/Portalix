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
  WATER_RESET_WITH_RELEASE;

  public static GunEventKind fire(boolean orange) {
    return orange ? FIRE_ORANGE : FIRE_BLUE;
  }

  public boolean endsHold() {
    return this == RELEASED || this == RESET || waterReset() || this == THROWN;
  }

  public boolean waterReset() {
    return this == WATER_RESET || this == WATER_RESET_WITH_RELEASE;
  }
}

package dev.portalix.network.gun;

public enum GunCommand {
  FIRE_BLUE,
  FIRE_ORANGE,
  TOGGLE_GRAB,
  RELEASE,
  RESET,
  SYNC_STATE,
  RESET_BLUE,
  RESET_ORANGE;

  public boolean firing() {
    return this == FIRE_BLUE || this == FIRE_ORANGE;
  }

  public boolean resetting() {
    return this == RESET || this == RESET_BLUE || this == RESET_ORANGE;
  }
}

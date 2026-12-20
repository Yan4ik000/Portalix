package dev.portalix.client.gun.model;

public enum GunAttachment {
  MUZZLE("muzzle"),
  ARM_1("arm_1"),
  ARM_2("arm_2"),
  ARM_3("arm_3"),
  BEAM_POINT_1("beam_origin"),
  BODY_LIGHT("body_light");
  private final String key;

  GunAttachment(String key) {
    this.key = key;
  }

  public String key() {
    return key;
  }
}

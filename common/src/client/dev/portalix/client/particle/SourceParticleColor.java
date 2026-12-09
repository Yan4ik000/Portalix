package dev.portalix.client.particle;

import dev.portalix.item.PortalixVariant;
import org.joml.Vector3f;

final class SourceParticleColor {
  private static final double GAMMA = 2.200000047683716;
  private static final float[] LINEAR_BYTE = linearBytes();

  private SourceParticleColor() {}

  static Vector3f gunPalette(PortalixVariant variant, boolean secondary) {
    return channels(variant.particleColor(secondary));
  }

  static Vector3f channels(int rgb) {
    return new Vector3f(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
  }

  static Vector3f portalPalette(PortalixVariant variant, boolean secondary) {
    if (!variant.usesTintedRim()) return gunPalette(variant, secondary);
    // Portal rim tints are linear; Source particle colors are gamma-encoded.
    var color = channels(variant.rimColor(secondary));
    for (int channel = 0; channel < 3; channel++)
      color.setComponent(channel, (float) Math.pow(color.get(channel) / 255.0, 1.0 / GAMMA) * 255);
    return color;
  }

  static float linearColor(float channel) {
    return LINEAR_BYTE[packedByte(channel)];
  }

  static Vector3f linearColor(Vector3f rgb) {
    return new Vector3f(linearColor(rgb.x), linearColor(rgb.y), linearColor(rgb.z));
  }

  static float packedAlpha(float alpha) {
    return packedColor(Math.clamp(alpha, 0, 1));
  }

  static float packedColor(float channel) {
    return packedByte(channel) / 255.0F;
  }

  private static int packedByte(float channel) {
    return Float.floatToRawIntBits(channel * 255.0F + 8388608.0F) & 255;
  }

  private static float[] linearBytes() {
    var values = new float[256];
    for (int i = 0; i < values.length; i++) values[i] = (float) Math.pow(i / 255.0F, GAMMA);
    return values;
  }
}

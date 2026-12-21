package dev.portalix.client.particle;

import dev.portalix.item.PortalGunVariant;
import org.joml.Vector3f;

/**
 * Color-space conversion and byte quantization helpers for portal particles.
 *
 * <p>Palette helpers return gamma-encoded RGB values in {@code [0, 255]}, whereas
 * {@link #linearColor(float)} converts a gamma-encoded channel in {@code [0, 1]} to linear space.
 */
final class ParticleColor {
  // Stored as float(2.2) widened to double to match existing serialized palette curves.
  private static final double GAMMA = 2.200000047683716;
  // Bias of 2^23 aligns IEEE-754 mantissa LSB with integer 1 for fast round-to-byte.
  private static final float FLOAT_ROUND_BIAS = 8388608.0F;
  private static final float[] LINEAR_BYTE = linearBytes();

  private ParticleColor() {}

  static Vector3f gunPalette(PortalGunVariant variant, boolean secondary) {
    return channels(variant.particleColor(secondary));
  }

  static Vector3f channels(int rgb) {
    return new Vector3f(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
  }

  static Vector3f portalPalette(PortalGunVariant variant, boolean secondary) {
    if (!variant.usesTintedRim()) return gunPalette(variant, secondary);
    // Portal rim tints are linear; particle colors are gamma-encoded.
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
    float clamped = Math.clamp(channel, 0.0F, 1.0F);
    return Float.floatToRawIntBits(clamped * 255.0F + FLOAT_ROUND_BIAS) & 255;
  }

  private static float[] linearBytes() {
    var values = new float[256];
    for (int i = 0; i < values.length; i++) values[i] = (float) Math.pow(i / 255.0F, GAMMA);
    return values;
  }
}

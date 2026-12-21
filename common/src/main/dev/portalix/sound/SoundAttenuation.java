package dev.portalix.sound;


/**
 * Distance attenuation and occlusion curve parameterized in decibel sound levels.
 *
 * <p>Internally distances are converted to scaled audio units ({@code 1 block = 40 units},
 * i.e. {@link #DISTANCE_SCALE} blocks per unit) so the falloff thresholds match standard
 * acoustic tables. Power helpers use compact IEEE-754 approximations to match the reference
 * curve behavior without per-sample {@code Math.pow} overhead.
 */
public final class SoundAttenuation {
  // 1 / 40 blocks per internal distance unit.
  private static final double DISTANCE_SCALE = 0.025;
  private static final float MAX_DISTANCE_UNITS = 32768.0F;
  // Additional exponential decay per 1200 internal distance units (~30 blocks).
  private static final float INV_FALLOFF_SPAN = 1.0F / 1200.0F;
  private static final float LOG2_10 = 3.321928024291992F;
  private static final float FLOAT_MANTISSA_LSB = 1.1920928955078125e-7F; // 2^-23
  private static final float FLOAT_MANTISSA_SCALE = 8388608.0F; // 2^23
  private static final int FLOAT_EXPONENT_BIAS = 127;

  private SoundAttenuation() {}

  /**
   * Computes linear attenuation gain for a sound emitted at {@code soundLevel} (dB SPL)
   * heard from {@code blocks} away. A {@code soundLevel} of {@code 0} disables attenuation.
   */
  public static float gain(int soundLevel, double blocks) {
    if (soundLevel == 0) return 1;
    float distance = (float) (blocks / DISTANCE_SCALE);

    if (distance >= MAX_DISTANCE_UNITS) return .001F;
    float distanceMultiplier = (float) ((1000.0 / power10(soundLevel * .05F)) / 36.0);
    float scaledDistance =
        (float)
            ((double) distance
                * distanceMultiplier
                * power10(distance * INV_FALLOFF_SPAN * 4 * .05F));
    float gain = scaledDistance > .1 ? 1 / scaledDistance : 10;
    // Soft-knee compression above 0.5 avoids abrupt clipping close to loud emitters;
    // levels above 90 dB flatten the knee exponent so they remain louder up close.
    if (gain > .5F) {
      int effectiveLevel = (int) (float) (20 * Math.log10(1000.0 / ((double) distanceMultiplier * 36)));
      float exponent = 2.5F;
      if (effectiveLevel > 90) exponent -= (effectiveLevel - 90) * 1.7F * .02F;
      float knee = (float) (-1.0 / (power(.5F, exponent) * -.5));
      gain = (float) (1 - 1.0 / ((double) power(gain, exponent) * knee));
    }
    // Linearly taper the far tail below 0.01 down to the audible floor of 0.001.
    if (gain < .01F) {
      gain = (2 - .01F * scaledDistance) * .01F;
      if (gain <= 0) gain = .001F;
    }
    return gain;
  }

  public static double occlusionRadius(int soundLevel) {
    return Math.max(0, (soundLevel - 60) * 2.7 + 24) * DISTANCE_SCALE;
  }

  /** Attenuates by -2.7 dB for each blocked ray sample beyond the first. */
  public static double occlusionGain(int obscuredSamples) {
    return Math.pow(10, -2.7 * Math.max(0, obscuredSamples - 1) / 20);
  }

  private static float power10(float value) {
    return power2(value * LOG2_10);
  }

  private static float power(float value, float exponent) {
    if (value <= FLOAT_MANTISSA_LSB) return 0;
    // Extract approximate log2(value) from its IEEE-754 exponent and mantissa,
    // refined with a quadratic correction over the fractional part.
    float logarithm = (float) Float.floatToRawIntBits(value) * FLOAT_MANTISSA_LSB - FLOAT_EXPONENT_BIAS;
    float fraction = logarithm - (float) Math.floor(logarithm);
    return power2((logarithm + (fraction - fraction * fraction) * .346607F) * exponent);
  }

  private static float power2(float exponent) {
    float fraction = exponent - (float) Math.floor(exponent);
    // Reconstruct 2^exponent via IEEE-754 layout with a quadratic mantissa correction.
    return Float.intBitsToFloat(
        (int) ((exponent + FLOAT_EXPONENT_BIAS - (fraction - fraction * fraction) * .33971F) * FLOAT_MANTISSA_SCALE));
  }
}

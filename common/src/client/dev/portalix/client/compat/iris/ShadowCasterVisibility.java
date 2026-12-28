package dev.portalix.client.compat.iris;

/** Camera-relative section boxes tested against Iris's extruded shadow planes. */
public final class ShadowCasterVisibility {
  @FunctionalInterface
  public interface Test {
    int classify(float x0, float y0, float z0, float x1, float y1, float z1);
  }

  private static final int RANGE = 512;
  private static final int MARGIN = 3;
  private static final int NEW_BOX = 6;
  private static final int UNCERTAIN = 7;
  private static final long KEY_MASK = (1L << 60) - 1;
  private final float[][] planes;
  private final int count;
  private long[] boxes;
  private int index;

  private ShadowCasterVisibility(float[][] planes, int count) {
    this.planes = planes;
    this.count = count;
  }

  public static ShadowCasterVisibility prepare(ShadowCasterVisibility previous, float[][] planes, int count) {
    if (previous == null || previous.count != count || !previous.covers(planes))
      return new ShadowCasterVisibility(planes, count);
    // Avoid populating a cache during a pan. Start once the next frustum fits the same envelope.
    if (previous.boxes == null) previous.boxes = new long[4096];
    previous.index = 0;
    return previous;
  }

  private boolean covers(float[][] current) {
    for (int i = 0; i < count; i++) {
      var a = planes[i];
      var b = current[i];
      double normal = Math.abs(a[0]) + Math.abs(a[1]) + Math.abs(a[2]);
      double change = Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]);
      // Bound the change in signed distance over the entire cache domain. Both the writing
      // and reading frusta are compared with the same baseline, never with a rolling average.
      if (!(normal >= .5 && normal <= 2 && Math.abs(a[3]) <= 2 * RANGE
          && change * (RANGE + MARGIN) + Math.abs(a[3] - b[3]) <= .75 * normal)) return false;
    }
    return true;
  }

  public int classify(Test test, float x0, float y0, float z0, float x1, float y1, float z1) {
    if (boxes == null || index == boxes.length || !(x0 >= -RANGE && y0 >= -RANGE && z0 >= -RANGE
        && x1 <= RANGE - 1 && y1 <= RANGE - 1 && z1 <= RANGE - 1
        && x1 - x0 > 2 * MARGIN && y1 - y0 > 2 * MARGIN && z1 - z0 > 2 * MARGIN))
      return test.classify(x0, y0, z0, x1, y1, z1);

    long key = ((long) (x0 + RANGE) << 50) | ((long) (y0 + RANGE) << 40)
        | ((long) (z0 + RANGE) << 30) | ((long) (x1 + RANGE) << 20)
        | ((long) (y1 + RANGE) << 10) | (long) (z1 + RANGE);
    // Iris traverses the shadow tree synchronously. Using traversal order for locality avoids
    // hash collisions on a regular grid. Only matching bounds authorize reuse after a reorder.
    int slot = index++;
    long entry = boxes[slot];
    int result = (int) (entry >> 60);
    if ((entry & KEY_MASK) != key) {
      boxes[slot] = key | ((long) NEW_BOX << 60);
      return test.classify(x0, y0, z0, x1, y1, z1);
    }
    if (result == NEW_BOX) {
      // One block for the key's rounding cell plus .75 per frustum leaves half a block
      // for float error. Equal classifications bound every box between these extremes.
      int outer = test.classify(x0 - MARGIN, y0 - MARGIN, z0 - MARGIN, x1 + MARGIN, y1 + MARGIN, z1 + MARGIN);
      int inner = test.classify(x0 + MARGIN, y0 + MARGIN, z0 + MARGIN, x1 - MARGIN, y1 - MARGIN, z1 - MARGIN);
      result = outer == inner ? outer : UNCERTAIN;
      boxes[slot] = key | ((long) result << 60);
    }
    // Iris 1.8 uses 0/1/2, newer versions return JOML's negative classification codes.
    return result == UNCERTAIN ? test.classify(x0, y0, z0, x1, y1, z1) : result;
  }
}

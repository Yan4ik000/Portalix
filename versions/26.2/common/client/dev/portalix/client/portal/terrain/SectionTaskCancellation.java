package dev.portalix.client.portal.terrain;

import dev.portalix.client.mixin.terrain.vanilla.SectionTaskAccessor;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SectionTaskCancellation {
  private SectionTaskCancellation() {}

  public static boolean cancelled(Object task) {
    return mesh(task).get();
  }

  public static AtomicBoolean mesh(Object task) {
    return ((SectionTaskAccessor) task).portalix$cancelled();
  }
}

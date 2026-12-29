package dev.portalix.client.portal.terrain;

import java.util.concurrent.atomic.AtomicBoolean;

public interface SectionTaskCancellation {
  boolean portalix$cancelled();
  AtomicBoolean portalix$meshCancellation();

  static boolean cancelled(Object task) {
    return ((SectionTaskCancellation) task).portalix$cancelled();
  }

  static AtomicBoolean mesh(Object task) {
    return ((SectionTaskCancellation) task).portalix$meshCancellation();
  }
}

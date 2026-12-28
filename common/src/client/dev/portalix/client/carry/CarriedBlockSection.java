package dev.portalix.client.carry;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;

/** A build already in flight when the packet arrives still contains the old cell. */
public final class CarriedBlockSection {
  public interface Access {
    CarriedBlockSection portalix$nextBuild();
  }

  private Object before;

  public void captured(RenderSection section) {
    before = CarriedBlockMesh.mesh(section);
  }

  boolean pending(RenderSection section) {
    return before == null || before == CarriedBlockMesh.mesh(section);
  }
}

package dev.portalix.client.carry;

import dev.portalix.client.mixin.terrain.ViewAreaAccessor;
import dev.portalix.client.portal.terrain.PortalRenderSections;
import java.util.function.BooleanSupplier;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

final class CarriedBlockMesh {
  private CarriedBlockMesh() {}

  static Object mesh(RenderSection section) {
    return section.getSectionMesh();
  }

  static BooleanSupplier current(LevelRenderer renderer, BlockPos pos, boolean placing) {
    var area = renderer.viewArea();
    if (area == null) return () -> false;
    var section = area.getRenderSectionAt(pos);
    if (section == null) return () -> false;
    var mesh = section.getSectionMesh();
    if (!placing && !(mesh instanceof CompiledSectionMesh)) return () -> false;
    var build = ((CarriedBlockSection.Access) section).portalix$nextBuild();
    if (((ViewAreaAccessor) area).portalix$sections() instanceof PortalRenderSections<?> storage) {
      long node = SectionPos.asLong(pos);
      return () -> renderer.viewArea() != null
          && ((ViewAreaAccessor) renderer.viewArea()).portalix$sections() == storage
          && storage.getExisting(node) == section && build.pending(section);
    }
    return () -> renderer.viewArea() == area && area.getRenderSectionAt(pos) == section && build.pending(section);
  }
}

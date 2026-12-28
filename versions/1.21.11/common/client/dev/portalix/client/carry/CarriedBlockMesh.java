package dev.portalix.client.carry;

import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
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
    var area = ((LevelRendererAccessor) renderer).portalix$viewArea();
    if (area == null) return () -> false;
    var section = area instanceof PortalTerrainViewArea view
        ? view.storage().getValue(SectionPos.asLong(pos)) : area.getRenderSectionAt(pos);
    if (section == null) return () -> false;
    var mesh = section.getSectionMesh();
    if (!placing && !(mesh instanceof CompiledSectionMesh)) return () -> false;
    var build = ((CarriedBlockSection.Access) section).portalix$nextBuild();
    if (area instanceof PortalTerrainViewArea view) {
      var storage = view.storage();
      long node = SectionPos.asLong(pos);
      return () -> storage.getExisting(node) == section && build.pending(section);
    }
    return () -> ((LevelRendererAccessor) renderer).portalix$viewArea() == area
        && area.getRenderSectionAt(pos) == section && build.pending(section);
  }
}

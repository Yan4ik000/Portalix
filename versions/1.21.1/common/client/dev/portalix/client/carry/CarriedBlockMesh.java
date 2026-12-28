package dev.portalix.client.carry;

import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.portal.terrain.PortalTerrainColumns;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
import java.util.function.BooleanSupplier;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

final class CarriedBlockMesh {
  private CarriedBlockMesh() {}

  static Object mesh(RenderSection section) {
    return section.getCompiled();
  }

  static BooleanSupplier current(LevelRenderer renderer, BlockPos pos, boolean placing) {
    if (!(((LevelRendererAccessor) renderer).portalix$viewArea() instanceof PortalTerrainViewArea area))
      return () -> false;
    var storage = area.storage();
    long node = SectionPos.asLong(pos);
    var section = storage.getExisting(node);
    if (section == null) {
      if (!placing) return () -> false;
      // Placing the first block creates the render section on the next terrain traversal.
      return () -> {
        if (!(((LevelRendererAccessor) renderer).portalix$viewArea() instanceof PortalTerrainViewArea view)
            || view.storage() != storage) return false;
        var created = storage.getExisting(node);
        return created == null || created.getCompiled() == CompiledSection.UNCOMPILED;
      };
    }
    var mesh = section.getCompiled();
    if (!placing && (mesh == CompiledSection.UNCOMPILED || mesh == CompiledSection.EMPTY))
      return () -> false;
    var build = ((CarriedBlockSection.Access) section).portalix$nextBuild();
    return () -> ((LevelRendererAccessor) renderer).portalix$viewArea() instanceof PortalTerrainViewArea view
        && view.storage() == storage && storage.getExisting(node) == section
        && (placing || PortalTerrainColumns.current().occupied(node)) && build.pending(section);
  }
}

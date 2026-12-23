package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(value = RenderSection.class, remap = false)
abstract class SodiumSectionTraversalMixin {
  @Shadow private int lastVisibleFrame;
  @Shadow private int incomingDirections;
  @Unique private long portalix$traversal;
  @Unique private int portalix$incomingDirections;

  @Redirect(method = "getLastVisibleFrame", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
      target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;lastVisibleFrame:I"))
  private int portalix$visibilityFrame(RenderSection section) {
    var view = SodiumSceneView.culling();
    if (view == null) return lastVisibleFrame;
    return portalix$traversal == view.traversal() ? view.frame() : -1;
  }

  @Redirect(method = "setLastVisibleFrame", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
      target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;lastVisibleFrame:I"))
  private void portalix$markVisible(RenderSection section, int frame) {
    var view = SodiumSceneView.culling();
    if (view == null) {
      lastVisibleFrame = frame;
    } else {
      view.markTraversed(section);
      portalix$traversal = view.traversal();
      portalix$incomingDirections = 0;
    }
  }

  @Redirect(method = {"getIncomingDirections", "addIncomingDirections"},
      at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
          target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;incomingDirections:I"),
      require = 2, allow = 2)
  private int portalix$directions(RenderSection section) {
    var view = SodiumSceneView.culling();
    if (view == null) return incomingDirections;
    return portalix$traversal == view.traversal() ? portalix$incomingDirections : 0;
  }

  @Redirect(method = {"setIncomingDirections", "addIncomingDirections"},
      at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
          target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;incomingDirections:I"),
      require = 2, allow = 2)
  private void portalix$setDirections(RenderSection section, int directions) {
    var view = SodiumSceneView.culling();
    if (view == null) {
      incomingDirections = directions;
    } else {
      portalix$traversal = view.traversal();
      portalix$incomingDirections = directions;
    }
  }
}

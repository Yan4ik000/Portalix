package dev.portalix.client.mixin.compat.sodium.v08;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = RenderSection.class, remap = false)
abstract class SodiumSectionTraversalMixin {
  @Unique private long portalix$traversal;
  @Unique private int portalix$incomingDirections;

  @ModifyExpressionValue(method = "getLastVisibleFrame", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
      target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;lastVisibleFrame:I"))
  private int portalix$visibilityFrame(int original) {
    var view = SodiumSceneView.culling();
    if (view == null) return original;
    return portalix$traversal == view.traversal() ? view.frame() : -1;
  }

  @WrapWithCondition(method = "setLastVisibleFrame", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
      target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;lastVisibleFrame:I"))
  private boolean portalix$markVisible(RenderSection section, int frame) {
    var view = SodiumSceneView.culling();
    if (view == null) return true;
    view.markTraversed(section);
    portalix$traversal = view.traversal();
    portalix$incomingDirections = 0;
    return false;
  }

  @ModifyExpressionValue(method = {"getIncomingDirections", "addIncomingDirections"},
      at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
          target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;incomingDirections:I"),
      require = 2, allow = 2)
  private int portalix$directions(int original) {
    var view = SodiumSceneView.culling();
    if (view == null) return original;
    return portalix$traversal == view.traversal() ? portalix$incomingDirections : 0;
  }

  @WrapWithCondition(method = {"setIncomingDirections", "addIncomingDirections"},
      at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
          target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;incomingDirections:I"),
      require = 2, allow = 2)
  private boolean portalix$setDirections(RenderSection section, int directions) {
    var view = SodiumSceneView.culling();
    if (view == null) return true;
    portalix$traversal = view.traversal();
    portalix$incomingDirections = directions;
    return false;
  }
}

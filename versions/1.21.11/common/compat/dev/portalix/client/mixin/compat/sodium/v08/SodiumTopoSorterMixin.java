package dev.portalix.client.mixin.compat.sodium.v08;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.compat.sodium.SodiumTopoSorterAccess;
import dev.portalix.client.compat.sodium.v08.SodiumTopoSnapshot;
import it.unimi.dsi.fastutil.objects.Object2ReferenceMap;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicTopoData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.quad.TQuad;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(
    targets =
        "net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicTopoData$DynamicTopoSorter",
    remap = false)
abstract class SodiumTopoSorterMixin implements SodiumTopoSorterAccess {
  @Shadow @Final private DynamicTopoData parent;
  @Shadow private boolean directTrigger;
  @Shadow private boolean GFNITrigger;
  @Shadow private int consecutiveTopoSortFailuresNew;
  @Shadow @Final @Mutable private int consecutiveTopoSortFailures;
  @Shadow @Final @Mutable private boolean isDirectTrigger;

  @Unique private SodiumTopoSnapshot portalix$snapshot;

  @Override
  public State portalix$state() {
    return new State(GFNITrigger, directTrigger, consecutiveTopoSortFailuresNew);
  }

  @Override
  public void portalix$state(State state, boolean crossedPlane) {
    var data = (DynamicTopoDataAccessor) parent;
    portalix$snapshot = new SodiumTopoSnapshot(data.portalix$quads(), data.portalix$centroids(), data.portalix$normals());
    GFNITrigger = state.planes() && portalix$snapshot.quads() != null;
    directTrigger = state.distance() || !GFNITrigger;
    consecutiveTopoSortFailures = state.failures();
    consecutiveTopoSortFailuresNew = state.failures();
    isDirectTrigger = directTrigger && !crossedPlane;
  }

  @ModifyExpressionValue(method = "writeSort", at = @At(value = "FIELD", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/DynamicTopoData;quads:[Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/quad/TQuad;"))
  private TQuad[] portalix$quads(TQuad[] original) {
    return portalix$snapshot == null ? original : portalix$snapshot.quads();
  }

  @ModifyExpressionValue(method = "writeSort", at = @At(value = "FIELD", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/DynamicTopoData;centroids:[Lorg/joml/Vector3fc;"))
  private Vector3fc[] portalix$centroids(Vector3fc[] original) {
    return portalix$snapshot == null ? original : portalix$snapshot.centroids();
  }

  @ModifyExpressionValue(method = "writeSort", at = @At(value = "FIELD", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/DynamicTopoData;distancesByNormal:Lit/unimi/dsi/fastutil/objects/Object2ReferenceMap;"))
  private Object2ReferenceMap<Vector3fc, float[]> portalix$normals(Object2ReferenceMap<Vector3fc, float[]> original) {
    return portalix$snapshot == null ? original : portalix$snapshot.normals();
  }
}

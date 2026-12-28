package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.sodium.SodiumTerrainMeshes;
import java.util.function.BooleanSupplier;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumMeshPublicationMixin implements SodiumTerrainMeshes.Access {
  @Unique private final SodiumTerrainMeshes.Changes portalix$meshChanges = new SodiumTerrainMeshes.Changes();

  @Shadow
  private RenderSection getRenderSection(int x, int y, int z) {
    throw new AssertionError();
  }

  @Override
  public BooleanSupplier portalix$meshCurrent(int x, int y, int z, boolean placing) {
    var section = getRenderSection(x, y, z);
    if (section != null) return portalix$meshChanges.current(section, placing);
    if (!placing) return () -> false;
    return () -> {
      var created = getRenderSection(x, y, z);
      return created == null || !created.isBuilt();
    };
  }

  @Override
  public int portalix$meshRevision() {
    return portalix$meshChanges.revision();
  }

  @Inject(method = "createRebuildTask", at = @At("HEAD"))
  private void portalix$captureMesh(CallbackInfoReturnable<?> cir,
      @Local(argsOnly = true) RenderSection section, @Local(argsOnly = true) int frame) {
    portalix$meshChanges.captured(section, frame);
  }

  // Sodium 0.9 split the build path out of processChunkBuildResults. Only a
  // build publishes section info; an index-only sort can also advance upload time.
  @ModifyArg(method = {"processChunkBuildResults", "updateWithResult"}, index = 0,
      at = @At(value = "INVOKE", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;updateSectionInfo"))
  private RenderSection portalix$publishMesh(RenderSection section, @Local ChunkBuildOutput result) {
    portalix$meshChanges.published(section, result.submitTime);
    return section;
  }
}

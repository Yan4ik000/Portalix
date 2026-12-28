package dev.portalix.client.mixin.terrain.vanilla;

import dev.portalix.client.portal.terrain.TerrainStagingCapacityAccess;
import java.util.function.Function;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(SectionRenderDispatcher.class)
abstract class TerrainStagingAllocationMixin {
  @ModifyArg(method = "<init>", index = 1, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/util/Util;makeEnumMap(Ljava/lang/Class;Ljava/util/function/Function;)Ljava/util/Map;"))
  private Function<ChunkSectionLayer, ?> portalix$terrainBuffers(Function<ChunkSectionLayer, ?> factory) {
    return layer -> TerrainStagingCapacityAccess.allocate(() -> factory.apply(layer));
  }
}

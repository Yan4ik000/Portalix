package dev.portalix.client.mixin.terrain.vanilla;

import com.mojang.blaze3d.vertex.MeshData;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.SectionMeshLayersAccess;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CompiledSectionMesh.class)
abstract class TerrainCompiledMeshMixin implements SectionMeshLayersAccess {
  @Unique private static final ChunkSectionLayer[] PORTALIX_LAYERS = ChunkSectionLayer.values();
  @Unique private static final int PORTALIX_MASK_BITS = Math.min(Byte.SIZE, PORTALIX_LAYERS.length);
  @Unique private static final ChunkSectionLayer[][] PORTALIX_LAYER_SETS = portalix$layerSets();
  @Unique private int portalix$layerMask;

  @Unique
  private static ChunkSectionLayer[][] portalix$layerSets() {
    var sets = new ChunkSectionLayer[1 << PORTALIX_MASK_BITS][];
    int extra = PORTALIX_LAYERS.length - PORTALIX_MASK_BITS;
    for (int mask = 0; mask < sets.length; mask++) {
      var layers = new ChunkSectionLayer[Integer.bitCount(mask) + extra];
      int index = 0;
      for (int i = 0; i < PORTALIX_MASK_BITS; i++)
        if ((mask & (1 << i)) != 0) layers[index++] = PORTALIX_LAYERS[i];
      System.arraycopy(PORTALIX_LAYERS, PORTALIX_MASK_BITS, layers, index, extra);
      sets[mask] = layers;
    }
    return sets;
  }

  @Inject(method = "uploadMeshLayer", at = @At("RETURN"))
  private void portalix$uploaded(ChunkSectionLayer layer, MeshData data, long section, CallbackInfo ci) {
    int ordinal = layer.ordinal();
    if (ordinal < PORTALIX_MASK_BITS) portalix$layerMask |= 1 << ordinal;
  }

  @Override
  public ChunkSectionLayer[] portalix$allocatedLayers() {
    return PORTALIX_LAYER_SETS[portalix$layerMask];
  }

  @Inject(method = "close", at = @At("HEAD"))
  private void portalix$releaseBuffers(CallbackInfo ci) {
    PortalSceneManager.terrainMeshReleased((CompiledSectionMesh) (Object) this);
  }
}

package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.SodiumTopoQuadsAccess;
import it.unimi.dsi.fastutil.objects.Object2ReferenceMap;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicTopoData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.quad.TQuad;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(value = DynamicTopoData.class, remap = false)
public interface DynamicTopoDataAccessor extends SodiumTopoQuadsAccess {
  @Override
  @Accessor("quads")
  TQuad[] portalix$quads();

  @Accessor("centroids")
  Vector3fc[] portalix$centroids();

  @Accessor("distancesByNormal")
  Object2ReferenceMap<Vector3fc, float[]> portalix$normals();
}
